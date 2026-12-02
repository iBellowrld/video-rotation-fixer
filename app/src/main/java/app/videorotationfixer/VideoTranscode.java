package app.videorotationfixer;

import android.content.Context;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import androidx.annotation.OptIn;
import androidx.media3.common.C;
import androidx.media3.common.Effect;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.audio.SpeedProvider;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.effect.Crop;
import androidx.media3.effect.FrameDropEffect;
import androidx.media3.effect.GlEffect;
import androidx.media3.effect.Presentation;
import androidx.media3.effect.ScaleAndRotateTransformation;
import androidx.media3.muxer.Muxer;
import androidx.media3.muxer.MuxerException;
import androidx.media3.muxer.SeekableMuxerOutput;
import androidx.media3.muxer.WebmMuxer;
import androidx.media3.transformer.AudioEncoderSettings;
import androidx.media3.transformer.Composition;
import androidx.media3.transformer.DefaultEncoderFactory;
import androidx.media3.transformer.EditedMediaItem;
import androidx.media3.transformer.EditedMediaItemSequence;
import androidx.media3.transformer.Effects;
import androidx.media3.transformer.ExportException;
import androidx.media3.transformer.ExportResult;
import androidx.media3.transformer.ProgressHolder;
import androidx.media3.transformer.Transformer;
import androidx.media3.transformer.VideoEncoderSettings;
import com.google.common.collect.ImmutableList;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.IntConsumer;

@OptIn(markerClass = UnstableApi.class)
final class VideoTranscode {
    private static final String TAG = "VideoTranscode";

    private VideoTranscode() {}

    static void start(Context context, Uri input, String name, int degrees,
            ExportOptions options, IntConsumer progress, Completion completion) {
        ToolRequest request = new ToolRequest(degrees == 0 ? Tool.EXPORT : Tool.TURN);
        request.mute = options.mute;
        launch(context, input, name, degrees, options, request, 0, 0,
                options.bitrateKbps, false, progress, completion);
    }

    static void startUtility(Context context, Uri input, String name, ToolRequest request,
            long durationMs, float aspect, IntConsumer progress, Completion completion) {
        if (request.format == ToolRequest.Format.GIF) {
            GifExport.start(context, input, name, durationMs, progress, completion);
            return;
        }
        int bitrate = request.targetBytes == 0 ? 0
                : ToolRequest.targetBitrate(request.targetBytes, durationMs, true);
        if (request.targetBytes > 0 && bitrate < 100) {
            completion.finish(null, "That size is too small for this video. Try a larger target or trim the clip.");
            return;
        }
        if (request.ratio > 0 && aspect <= 0) {
            completion.finish(null, "Couldn't read the video dimensions for cropping.");
            return;
        }
        long requestedStart = request.startMs * 1000;
        ExportOptions options = new ExportOptions(0, 0, bitrate, request.mute);
        if (request.fastTrim) {
            Handler handler = new Handler(Looper.getMainLooper());
            new Thread(() -> {
                try {
                    long sync = nextKeyframe(context, input, requestedStart);
                    if (request.endMs >= 0 && sync >= request.endMs * 1000) {
                        throw new IOException("No keyframe fits inside that range. Try Precise trim.");
                    }
                    handler.post(() -> launch(context, input, name, 0, options, request, sync,
                            aspect, bitrate, false, progress, completion));
                } catch (IOException | RuntimeException error) {
                    Log.w(TAG, "Could not find a trim keyframe", error);
                    handler.post(() -> completion.finish(null, "No usable keyframe for that cut. Try Precise trim."));
                }
            }, "find-trim-keyframe").start();
            return;
        }
        launch(context, input, name, 0, options, request, requestedStart, aspect,
                bitrate, false, progress, completion);
    }

    private static long nextKeyframe(Context context, Uri input, long startUs) throws IOException {
        MediaExtractor extractor = new MediaExtractor();
        try {
            extractor.setDataSource(context, input, null);
            for (int index = 0; index < extractor.getTrackCount(); index++) {
                String mime = extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("video/")) {
                    extractor.selectTrack(index);
                    extractor.seekTo(startUs, MediaExtractor.SEEK_TO_NEXT_SYNC);
                    long keyframe = extractor.getSampleTime();
                    if (keyframe >= startUs) {
                        return keyframe;
                    }
                    break;
                }
            }
            throw new IOException("No keyframe found.");
        } finally {
            extractor.release();
        }
    }

    private static void launch(Context context, Uri input, String name, int degrees,
            ExportOptions options, ToolRequest request, long startUs, float aspect, int bitrate,
            boolean retry, IntConsumer progress, Completion completion) {
        File temporary;
        try {
            temporary = File.createTempFile("export-", "." + request.format.extension, context.getCacheDir());
        } catch (IOException error) {
            completion.finish(null, "Couldn't create a file for the export.");
            return;
        }

        Handler handler = new Handler(Looper.getMainLooper());
        Object token = new Object();
        try {
            EditedMediaItem video = buildItem(input, degrees, options, request, startUs, aspect);
            Transformer transformer = builder(context, degrees, options, request, bitrate)
                    .addListener(new Transformer.Listener() {
                        @Override
                        public void onCompleted(Composition composition, ExportResult result) {
                            handler.removeCallbacksAndMessages(token);
                            progress.accept(-1);
                            if (request.fastTrim && (result.videoConversionProcess
                                    != ExportResult.CONVERSION_PROCESS_TRANSMUXED
                                    || (result.audioConversionProcess != ExportResult.CONVERSION_PROCESS_NA
                                    && result.audioConversionProcess != ExportResult.CONVERSION_PROCESS_TRANSMUXED))) {
                                removeTemporary(temporary);
                                completion.finish(null, "This cut needs re-encoding. Turn off Fast trim and try again.");
                                return;
                            }
                            long size = temporary.length();
                            if (request.targetBytes > 0 && size > request.targetBytes) {
                                removeTemporary(temporary);
                                int lowerBitrate = (int) (bitrate * (request.targetBytes / (double) size) * .88);
                                if (!retry && lowerBitrate >= 100 && lowerBitrate < bitrate) {
                                    launch(context, input, name, degrees, options, request, startUs,
                                            aspect, lowerBitrate, true, progress, completion);
                                } else {
                                    completion.finish(null, "The export still exceeded the size limit. Try a larger target or trim the clip.");
                                }
                                return;
                            }
                            save(context, temporary, name, request, completion);
                        }

                        @Override
                        public void onError(Composition composition, ExportResult result,
                                ExportException error) {
                            handler.removeCallbacksAndMessages(token);
                            removeTemporary(temporary);
                            reportError(request, error, completion);
                        }
                    }).build();
            if (request.audio == null) {
                transformer.start(video, temporary.getAbsolutePath());
            } else {
                EditedMediaItem audio = new EditedMediaItem.Builder(MediaItem.fromUri(request.audio))
                        .setRemoveVideo(true).build();
                EditedMediaItemSequence picture = EditedMediaItemSequence.withVideoFrom(
                        Collections.singletonList(video));
                EditedMediaItemSequence replacement = EditedMediaItemSequence.withAudioFrom(
                        Collections.singletonList(audio)).buildUpon().setIsLooping(true).build();
                Composition composition = new Composition.Builder(picture, replacement)
                        .setTransmuxVideo(true).build();
                transformer.start(composition, temporary.getAbsolutePath());
            }
            ProgressHolder holder = new ProgressHolder();
            handler.postAtTime(new Runnable() {
                @Override
                public void run() {
                    int status = transformer.getProgress(holder);
                    if (status == Transformer.PROGRESS_STATE_NOT_STARTED) {
                        return;
                    }
                    progress.accept(status == Transformer.PROGRESS_STATE_AVAILABLE ? holder.progress : -1);
                    handler.postAtTime(this, token, SystemClock.uptimeMillis() + 300);
                }
            }, token, SystemClock.uptimeMillis());
        } catch (RuntimeException error) {
            handler.removeCallbacksAndMessages(token);
            removeTemporary(temporary);
            reportError(request, error, completion);
        }
    }

    private static EditedMediaItem buildItem(Uri input, int degrees, ExportOptions options,
            ToolRequest request, long startUs, float aspect) {
        MediaItem.Builder media = new MediaItem.Builder().setUri(input);
        if (request.tool == Tool.TRIM) {
            MediaItem.ClippingConfiguration.Builder clip = new MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionUs(startUs).setStartsAtKeyFrame(request.fastTrim);
            if (request.endMs >= 0) {
                clip.setEndPositionMs(request.endMs);
            }
            media.setClippingConfiguration(clip.build());
        }
        List<Effect> effects = new ArrayList<>();
        if (degrees != 0) {
            ScaleAndRotateTransformation turn = new ScaleAndRotateTransformation.Builder()
                    .setRotationDegrees(-degrees).build();
            // A plain ScaleAndRotateTransformation can be optimized into a playback flag.
            GlEffect pixelRotation = turn::toGlShaderProgram;
            effects.add(pixelRotation);
        }
        if (request.ratio > 0) {
            effects.add(crop(aspect, request.ratio, request.cropPosition));
        }
        if (options.shortSide != 0) {
            effects.add(Presentation.createForShortSide(options.shortSide));
        }
        if (options.frameRate != 0) {
            effects.add(FrameDropEffect.createDefaultFrameDropEffect(options.frameRate));
        }
        EditedMediaItem.Builder item = new EditedMediaItem.Builder(media.build())
                .setRemoveVideo(request.format == ToolRequest.Format.M4A)
                .setRemoveAudio(request.mute || request.audio != null)
                .setEffects(new Effects(Collections.emptyList(), effects));
        if (request.speed != 1) {
            item.setSpeed(new SpeedProvider() {
                @Override
                public float getSpeed(long timeUs) {
                    return request.speed;
                }

                @Override
                public long getNextSpeedChangeTimeUs(long timeUs) {
                    return C.TIME_UNSET;
                }
            });
        }
        return item.build();
    }

    private static Crop crop(float aspect, float ratio, float position) {
        if (aspect > ratio) {
            float width = 2 * ratio / aspect;
            float left = -1 + (2 - width) * position;
            return new Crop(left, Math.min(1, left + width), -1, 1);
        }
        float height = 2 * aspect / ratio;
        float top = 1 - (2 - height) * position;
        return new Crop(-1, 1, Math.max(-1, top - height), top);
    }

    private static Transformer.Builder builder(Context context, int degrees, ExportOptions options,
            ToolRequest request, int bitrate) {
        Transformer.Builder builder = new Transformer.Builder(context);
        if (request.format == ToolRequest.Format.WEBM) {
            builder.setMuxerFactory(new WebmFactory())
                    .setVideoMimeType(MimeTypes.VIDEO_VP8)
                    .setAudioMimeType(MimeTypes.AUDIO_OPUS);
        } else if (request.format == ToolRequest.Format.M4A || request.audio != null) {
            builder.setAudioMimeType(MimeTypes.AUDIO_AAC);
        } else if (degrees != 0 || options.changesPicture() || request.ratio > 0
                || request.speed != 1 || request.tool == Tool.CONVERT) {
            builder.setVideoMimeType(MimeTypes.VIDEO_H264).setPortraitEncodingEnabled(true);
            if (!request.mute) {
                builder.setAudioMimeType(MimeTypes.AUDIO_AAC);
            }
        }
        if (request.tool == Tool.TRIM && !request.fastTrim) {
            builder.experimentalSetTrimOptimizationEnabled(true);
        }
        if (bitrate > 0) {
            DefaultEncoderFactory.Builder encoders = new DefaultEncoderFactory.Builder(context)
                    .setRequestedVideoEncoderSettings(new VideoEncoderSettings.Builder()
                            .setBitrate(bitrate * 1000).build());
            if (request.targetBytes > 0) {
                encoders.setRequestedAudioEncoderSettings(new AudioEncoderSettings.Builder()
                        .setBitrate(128_000).build());
            }
            builder.setEncoderFactory(encoders.build());
        }
        return builder;
    }

    static void save(Context context, File temporary, String name, ToolRequest request,
            Completion completion) {
        new Thread(() -> {
            Uri output;
            try {
                if (request.format == ToolRequest.Format.MOV) {
                    markQuickTime(temporary);
                }
                output = VideoExport.saveEncoded(context, temporary, name, request);
            } catch (IOException | RuntimeException error) {
                Log.w(TAG, "Could not save exported file", error);
                completion.finish(null, "Couldn't save the copy. Check your available space.");
                return;
            } finally {
                removeTemporary(temporary);
            }
            completion.finish(output, null);
        }, "publish-video-export").start();
    }

    private static void markQuickTime(File output) throws IOException {
        // H.264/AAC media uses the same sample descriptions in this QuickTime-compatible container.
        try (RandomAccessFile file = new RandomAccessFile(output, "rw")) {
            long size = Integer.toUnsignedLong(file.readInt());
            int type = file.readInt();
            if (type != 0x66747970 || size < 20 || size > file.length()) {
                throw new IOException("Unsupported QuickTime container header.");
            }
            file.writeInt(0x71742020); // qt followed by two spaces
            file.writeInt(0);
            file.writeInt(0x71742020);
        }
    }

    private static void reportError(ToolRequest request, Throwable error, Completion completion) {
        Log.w(TAG, "Media export failed", error);
        completion.finish(null, request.fastTrim
                ? "This phone couldn't make that cut without re-encoding. Try Precise trim."
                : "This phone couldn't export with these settings. Try a different clip or format.");
    }

    static void removeTemporary(File temporary) {
        if (!temporary.delete() && temporary.exists()) {
            Log.w(TAG, "Could not remove temporary export");
        }
    }

    interface Completion {
        void finish(Uri output, String error);
    }

    private static final class WebmFactory implements Muxer.Factory {
        @Override
        public Muxer create(String path) throws MuxerException {
            try {
                return new WebmMuxer.Builder(SeekableMuxerOutput.of(path)).build();
            } catch (IOException error) {
                throw new MuxerException("Couldn't create WebM output", error);
            }
        }

        @Override
        public ImmutableList<String> getSupportedSampleMimeTypes(int trackType) {
            return switch (trackType) {
                case C.TRACK_TYPE_VIDEO -> ImmutableList.of(MimeTypes.VIDEO_VP8);
                case C.TRACK_TYPE_AUDIO -> ImmutableList.of(MimeTypes.AUDIO_OPUS);
                default -> ImmutableList.of();
            };
        }
    }
}
