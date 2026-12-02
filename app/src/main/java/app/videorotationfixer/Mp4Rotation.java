package app.videorotationfixer;

import java.io.EOFException;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;

final class Mp4Rotation {
    private static final int ONE = 1 << 16;
    private static final int W = 1 << 30;
    private static final int MATRIX_SIZE = 9 * Integer.BYTES;

    private Mp4Rotation() {}

    // Locate the video track's display matrix without rewriting the media container.
    static long findMatrix(FileChannel file) throws IOException {
        long size = file.size();
        Box movie = null;
        boolean hasFileType = false;
        boolean hasMediaData = false;
        for (long next = 0; next < size;) {
            Box box = readBox(file, next, size);
            next = box.end;
            if (box.type == code("moov")) {
                if (movie != null) {
                    throw invalidMp4();
                }
                movie = box;
            } else if (box.type == code("ftyp")) {
                hasFileType = box.end - box.payload >= 8;
            } else if (box.type == code("mdat")) {
                hasMediaData |= box.end > box.payload;
            }
        }
        if (movie == null || !hasFileType || !hasMediaData) {
            throw invalidMp4();
        }
        long matrix = -1;
        for (long next = movie.payload; next < movie.end;) {
            Box track = readBox(file, next, movie.end);
            next = track.end;
            if (track.type != code("trak")) {
                continue;
            }

            Box media = find(file, track.payload, track.end, "mdia");
            Box handler = find(file, media.payload, media.end, "hdlr");
            if (read(file, handler.payload + 8, Integer.BYTES, handler.end).getInt()
                    != code("vide")) {
                continue;
            }
            if (matrix != -1) {
                throw new IOException("Choose an MP4 with a single video track.");
            }
            Box header = find(file, track.payload, track.end, "tkhd");
            int version = read(file, header.payload, 1, header.end).get() & 0xff;
            int offset = switch (version) {
                case 0 -> 40;
                case 1 -> 52;
                default -> throw invalidMp4();
            };
            matrix = header.payload + offset;
            read(file, matrix, MATRIX_SIZE, header.end);
        }
        if (matrix == -1) {
            throw new IOException("This MP4 has no video track.");
        }
        return matrix;
    }

    static boolean needsReset(FileChannel file, long matrix) throws IOException {
        ByteBuffer values = read(file, matrix, MATRIX_SIZE, file.size());
        int a = values.getInt();
        int b = values.getInt();
        int u = values.getInt();
        int c = values.getInt();
        int d = values.getInt();
        int v = values.getInt();
        int x = values.getInt();
        int y = values.getInt();
        int w = values.getInt();

        if (u == 0 && v == 0 && w == W) {
            if (a == ONE && d == ONE && b == 0 && c == 0 && x == 0 && y == 0) {
                return false;
            }
            boolean halfTurn = a == -ONE && d == -ONE && b == 0 && c == 0;
            boolean quarterTurn = a == 0 && d == 0
                    && ((b == ONE && c == -ONE) || (b == -ONE && c == ONE));
            if (halfTurn || quarterTurn) {
                return true;
            }
        }
        throw new IOException("This video uses a display transform other than a standard rotation.");
    }

    static void reset(FileChannel output, long matrix) throws IOException {
        ByteBuffer identity = ByteBuffer.allocate(MATRIX_SIZE);
        identity.putInt(0, ONE);
        identity.putInt(4 * Integer.BYTES, ONE);
        identity.putInt(8 * Integer.BYTES, W);
        while (identity.hasRemaining()) {
            int written = output.write(identity, matrix);
            if (written <= 0) {
                throw new IOException("Couldn't update the orientation flag.");
            }
            matrix += written;
        }
    }

    private static Box find(FileChannel file, long start, long end, String type)
            throws IOException {
        for (long next = start; next < end;) {
            Box box = readBox(file, next, end);
            if (box.type == code(type)) {
                return box;
            }
            next = box.end;
        }
        throw invalidMp4();
    }

    private static Box readBox(FileChannel file, long start, long end) throws IOException {
        ByteBuffer header = read(file, start, 8, end);
        long size = Integer.toUnsignedLong(header.getInt());
        int type = header.getInt();
        int headerSize = 8;
        if (size == 1) {
            size = read(file, start + 8, 8, end).getLong();
            headerSize = 16;
        } else if (size == 0) {
            size = end - start;
        }
        if (size < headerSize || size > end - start) {
            throw invalidMp4();
        }
        return new Box(type, start + headerSize, start + size);
    }

    private static ByteBuffer read(FileChannel file, long start, int count, long end)
            throws IOException {
        if (start < 0 || start > end || count > end - start) {
            throw invalidMp4();
        }
        ByteBuffer buffer = ByteBuffer.allocate(count);
        while (buffer.hasRemaining()) {
            if (file.read(buffer, start + buffer.position()) <= 0) {
                throw new EOFException("The MP4 ended unexpectedly.");
            }
        }
        buffer.flip();
        return buffer;
    }

    private static int code(String type) {
        return (type.charAt(0) << 24) | (type.charAt(1) << 16)
                | (type.charAt(2) << 8) | type.charAt(3);
    }

    private static IOException invalidMp4() {
        return new IOException("This MP4 is incomplete or uses an unsupported layout.");
    }

    private static final class Box {
        final int type;
        final long payload;
        final long end;

        Box(int type, long payload, long end) {
            this.type = type;
            this.payload = payload;
            this.end = end;
        }
    }
}
