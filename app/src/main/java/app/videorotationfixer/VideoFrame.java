package app.videorotationfixer;

import android.graphics.Bitmap;
import android.media.MediaMetadataRetriever;
import android.os.Build;

final class VideoFrame {
    private VideoFrame() {}

    static Bitmap at(MediaMetadataRetriever retriever, long timeUs, int option, int edge) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            return retriever.getScaledFrameAtTime(timeUs, option, edge, edge);
        }
        Bitmap frame = retriever.getFrameAtTime(timeUs, option);
        if (frame == null || Math.max(frame.getWidth(), frame.getHeight()) <= edge) {
            return frame;
        }
        float scale = edge / (float) Math.max(frame.getWidth(), frame.getHeight());
        try {
            return Bitmap.createScaledBitmap(frame, Math.max(1, Math.round(frame.getWidth() * scale)),
                    Math.max(1, Math.round(frame.getHeight() * scale)), true);
        } finally {
            frame.recycle();
        }
    }
}
