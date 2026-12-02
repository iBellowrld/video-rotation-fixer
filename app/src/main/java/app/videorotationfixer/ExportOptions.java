package app.videorotationfixer;

final class ExportOptions {
    final int shortSide;
    final int frameRate;
    final int bitrateKbps;
    final boolean mute;

    ExportOptions(int shortSide, int frameRate, int bitrateKbps, boolean mute) {
        this.shortSide = shortSide;
        this.frameRate = frameRate;
        this.bitrateKbps = bitrateKbps;
        this.mute = mute;
    }

    boolean changesPicture() {
        return shortSide != 0 || frameRate != 0 || bitrateKbps != 0;
    }

    long estimatedBytes(long durationMs, long sourceBytes, boolean turning) {
        if (bitrateKbps > 0 && durationMs > 0) {
            int audioAllowanceKbps = mute ? 0 : 512;
            return (long) Math.ceil(durationMs * (double) (bitrateKbps + audioAllowanceKbps)
                    / 8 * 1.15);
        }
        return !turning && !changesPicture() && mute ? sourceBytes : 0;
    }
}
