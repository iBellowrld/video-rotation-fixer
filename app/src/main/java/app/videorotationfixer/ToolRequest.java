package app.videorotationfixer;

import android.net.Uri;

final class ToolRequest {
    static final long END_OF_VIDEO = -1;

    enum Format {
        MP4("mp4", "video/mp4"), MOV("mov", "video/quicktime"),
        WEBM("webm", "video/webm"), GIF("gif", "image/gif"), M4A("m4a", "audio/mp4");

        final String extension;
        final String mime;

        Format(String extension, String mime) {
            this.extension = extension;
            this.mime = mime;
        }
    }

    final Tool tool;
    Format format = Format.MP4;
    long startMs;
    long endMs = END_OF_VIDEO;
    boolean fastTrim;
    float ratio;
    float cropPosition = .5f;
    float speed = 1;
    long targetBytes;
    boolean mute;
    Uri audio;

    ToolRequest(Tool tool) {
        this.tool = tool;
    }

    static int targetBitrate(long bytes, long durationMs, boolean hasAudio) {
        // Use decimal MB. Leave room for the container and the AAC audio track.
        return (int) Math.min(100_000, bytes * 8d * .94 / durationMs - (hasAudio ? 144 : 0));
    }
}
