package app.videorotationfixer;

import android.content.Context;
import android.graphics.Bitmap;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.squareup.gifencoder.GifEncoder;
import com.squareup.gifencoder.ImageOptions;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.concurrent.TimeUnit;
import java.util.function.IntConsumer;

final class GifExport {
    private static final int EDGE = 480;
    private static final int FRAME_DELAY_MS = 80;

    private GifExport() {}

    static void start(Context context, Uri input, String name, long durationMs,
            IntConsumer progress, VideoTranscode.Completion completion) {
        Handler main = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            File output = null;
            try {
                output = File.createTempFile("export-", ".gif", context.getCacheDir());
                encode(context, input, output, durationMs,
                        percent -> main.post(() -> progress.accept(percent)));
                ToolRequest request = new ToolRequest(Tool.CONVERT);
                request.format = ToolRequest.Format.GIF;
                main.post(() -> progress.accept(-1));
                VideoTranscode.save(context, output, name, request, completion);
            } catch (IOException | RuntimeException error) {
                if (output != null) {
                    VideoTranscode.removeTemporary(output);
                }
                Log.w("GifExport", "Could not encode GIF", error);
                completion.finish(null, "Couldn't make a GIF from this video.");
            }
        }, "encode-gif").start();
    }

    private static void encode(Context context, Uri input, File output, long durationMs,
            IntConsumer progress) throws IOException {
        if (durationMs <= 0) {
            throw new IOException("Couldn't read video duration.");
        }
        int frames = Math.max(1, (int) Math.ceil(Math.min(durationMs, 8_000) / (double) FRAME_DELAY_MS));
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try (var stream = new BufferedOutputStream(new FileOutputStream(output))) {
            retriever.setDataSource(context, input);
            Bitmap frame = frameAt(retriever, 0);
            if (frame == null) {
                throw new IOException("Couldn't read the first frame.");
            }
            int width = frame.getWidth();
            int height = frame.getHeight();
            int[] pixels = new int[width * height];
            GifEncoder encoder = new GifEncoder(stream, width, height, 0);
            ImageOptions options = new ImageOptions().setDelay(FRAME_DELAY_MS, TimeUnit.MILLISECONDS);
            for (int i = 0; i < frames; i++) {
                if (i != 0) {
                    frame = frameAt(retriever, i);
                }
                if (frame == null) {
                    throw new IOException("Couldn't read a video frame.");
                }
                Bitmap sized = Bitmap.createScaledBitmap(frame, width, height, true);
                sized.getPixels(pixels, 0, width, 0, 0, width, height);
                if (sized != frame) {
                    sized.recycle();
                }
                frame.recycle();
                encoder.addImage(pixels, width, options);
                progress.accept((i + 1) * 100 / frames);
            }
            encoder.finishEncoding();
        } finally {
            retriever.release();
        }
    }

    private static Bitmap frameAt(MediaMetadataRetriever retriever, int index) {
        return VideoFrame.at(retriever, index * FRAME_DELAY_MS * 1000L,
                MediaMetadataRetriever.OPTION_CLOSEST, EDGE);
    }
}
