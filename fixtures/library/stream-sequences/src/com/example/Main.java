package com.example;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Thousands of calls on streams, chosen by a sequence of numbers that is always
 * the same. Each line has a number made from all that a stream gave and from the
 * calls that reached the program's own classes.
 */
public final class Main {
    private static long state = 20231;
    private static long seen;
    private static int calls;

    private static int next(int below) {
        state = state * 6364136223846793005L + 1442695040888963407L;
        return (int) ((state >>> 33) % below);
    }

    private static int of(int... values) {
        return values[next(values.length)];
    }

    private static void see(long value) {
        seen = seen * 1000003 + value;
        calls++;
    }

    private static void see(byte[] bytes) {
        see(bytes.length);
        for (byte b : bytes) see(b);
    }

    private static final class Slow extends InputStream {
        private final int end;
        private final int fails;
        private final int step;
        private int at;

        Slow(int end, int fails, int step) {
            this.end = end;
            this.fails = fails;
            this.step = step;
        }

        @Override
        public int read() throws IOException {
            see(1);
            if (at == fails) {
                at++;
                throw new IOException("at " + fails);
            }
            return at < end ? at++ * 7 & 255 : -1;
        }

        @Override
        public int available() {
            see(2);
            return Math.min(end - at, step);
        }

        @Override
        public long skip(long n) throws IOException {
            see(3);
            see(n);
            return super.skip(Math.min(n, step));
        }

        @Override
        public void close() {
            see(4);
        }
    }

    /** Fast, and tells what it is asked for. */
    private static final class Pass extends FilterInputStream {
        private final int step;

        Pass(InputStream in, int step) {
            super(in);
            this.step = step;
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            see(5);
            see(off);
            see(len);
            return super.read(b, off, Math.min(len, step));
        }

        /** Can go back, or further than it was asked to. */
        @Override
        public long skip(long n) throws IOException {
            see(6);
            see(n);
            int how = next(8);
            return how == 0 ? 0 : how == 1 ? n + 1 : how == 2 ? -1 : super.skip(n);
        }

        @Override
        public int available() throws IOException {
            return next(20) == 0 ? -1 : super.available();
        }
    }

    private static final class Log extends OutputStream {
        private int left;

        Log(int left) {
            this.left = left;
        }

        @Override
        public void write(int b) throws IOException {
            if (left-- == 0) throw new IOException("full");
            see(b);
        }
    }

    private static InputStream source(int depth) {
        byte[] bytes = new byte[next(60)];
        for (int i = 0; i < bytes.length; i++) bytes[i] = (byte) (i * 37);
        switch (next(depth < 3 ? 7 : 3)) {
            case 0: return new Slow(of(0, 1, 5, 20, 60, 5000), of(-1, -1, 0, 3, 9, 17), 1 + next(9));
            case 1: return new ByteArrayInputStream(bytes);
            case 2: return new ByteArrayInputStream(bytes, next(60), next(70));
            case 3: return new Pass(source(depth + 1), of(1, 2, 5, 100000));
            default: return new BufferedInputStream(source(depth + 1), of(1, 2, 3, 4, 7, 16));
        }
    }

    private static void call(InputStream in) throws IOException {
        byte[] bytes = new byte[12];
        int size = of(0, 1, 2, 3, 5, 7, 8, 13, 40, -1);
        switch (next(17)) {
            case 0, 1, 2 -> see(in.read());
            case 3, 4 -> {
                see(in.read(bytes, of(0, 0, 1, 2, 5, 12, -1), size));
                see(bytes);
            }
            case 5 -> {
                bytes = new byte[next(9)];
                see(in.read(bytes));
                see(bytes);
            }
            case 6, 7 -> see(in.skip(size));
            case 8 -> see(in.available());
            case 9, 10 -> in.mark(of(0, 1, 2, 5, 9, 30));
            case 11, 12 -> in.reset();
            case 13 -> see(in.readNBytes(size));
            case 14 -> {
                see(in.readNBytes(bytes, of(0, 0, 1, 2, 5, 12, -1), size));
                see(bytes);
            }
            case 15 -> in.skipNBytes(size);
            default -> {
                switch (next(5)) {
                    case 0 -> in.close();
                    case 1 -> see(in.readAllBytes());
                    case 2 -> see(in.transferTo(new Log(of(-1, -1, 4))));
                    case 3 -> {
                        ByteArrayOutputStream out = new ByteArrayOutputStream(of(0, 1, 32));
                        see(in.transferTo(out));
                        see(out.toByteArray());
                    }
                    default -> see(in.markSupported() ? 1 : 0);
                }
            }
        }
    }

    public static void main(String[] args) {
        for (int round = 0; round < 1500; round++) {
            InputStream in = source(0);
            int thrown = 0;
            for (int n = 4 + next(12); n > 0; n--) {
                try {
                    call(in);
                } catch (IOException | RuntimeException e) {
                    see(e.toString().hashCode());
                    thrown++;
                }
            }
            if (round % 10 == 9) System.out.println(round + " " + calls + " " + thrown + " " + seen);
        }
    }
}
