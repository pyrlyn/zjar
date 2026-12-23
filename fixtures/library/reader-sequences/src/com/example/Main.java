package com.example;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.StringReader;
import java.io.Writer;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

/**
 * Thousands of calls on readers, chosen by a sequence of numbers that is always
 * the same. Each line has a number made from all that a reader gave and from the
 * calls that reached the program's own classes.
 */
public final class Main {
    private static final Charset[] CHARSETS = {
        StandardCharsets.UTF_8, StandardCharsets.UTF_8, StandardCharsets.UTF_16, StandardCharsets.UTF_16BE,
        StandardCharsets.UTF_16LE, StandardCharsets.US_ASCII, StandardCharsets.ISO_8859_1
    };
    private static final int[] ODD = {
        0xE2, 0x82, 0xAC, 0xF0, 0x9F, 0x98, 0x80, 0x41, 10, 13, 0xFF, 0xFE, 0xFE, 0xFF, 0xD8, 0xDC, 0, 0xC3, 0xED, 0xA0,
        0xF4, 0x90, 0xE0, 0xF5
    };
    private static long state = 2023;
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

    private static void see(String text) {
        see(text == null ? -1 : text.length());
        for (int i = 0; text != null && i < text.length(); i++) see(text.charAt(i));
    }

    /** Never gives a single byte: a reader asks for many. */
    private static final class Slow extends InputStream {
        private final byte[] bytes;
        private final int fails;
        private final int step;
        private final int how;
        private int at;
        private int times;

        Slow(byte[] bytes, int fails, int step, int how) {
            this.bytes = bytes;
            this.fails = fails;
            this.step = step;
            this.how = how;
        }

        @Override
        public int read() {
            throw new IllegalStateException();
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            see(1);
            see(off);
            see(len);
            if (times++ == fails) throw new IOException("at " + fails);
            int count = Math.min(Math.min(len, step), bytes.length - at);
            System.arraycopy(bytes, at, b, off, count);
            at += count;
            return count == 0 && how != 3 ? -1 : count;
        }

        @Override
        public int available() throws IOException {
            see(2);
            if (how == 2 && times % 3 == 1) throw new IOException("not known");
            return how == 0 ? 0 : Math.min(bytes.length - at, step);
        }

        @Override
        public void close() {
            see(3);
        }
    }

    private static final class Pass extends Reader {
        private final Reader in;
        private final int step;
        private final boolean ready;

        Pass(Reader in, int step, boolean ready) {
            super(in);
            this.in = in;
            this.step = step;
            this.ready = ready;
        }

        @Override
        public int read(char[] c, int off, int len) throws IOException {
            see(4);
            see(off);
            see(len);
            return in.read(c, off, Math.min(len, step));
        }

        @Override
        public boolean ready() throws IOException {
            see(5);
            return ready && in.ready();
        }

        @Override
        public void close() throws IOException {
            see(6);
            in.close();
            if (step == 1) throw new IOException("not closed");
        }
    }

    private static final class Log extends Writer {
        @Override
        public void write(char[] c, int off, int len) {
            see(new String(c, off, len));
        }

        @Override
        public void flush() {
        }

        @Override
        public void close() {
        }
    }

    private static String text(int length) {
        StringBuilder text = new StringBuilder();
        while (text.length() < length) {
            switch (next(16)) {
                case 0 -> text.append('\n');
                case 1 -> text.append("\r\n");
                case 2 -> text.append('\r');
                case 3 -> text.append('\u00df');
                case 4 -> text.append("\ud83d\ude00");
                case 5 -> text.append('\u20ac');
                case 6 -> text.append(next(8) == 0 ? '\ufeff' : 'x');
                default -> text.append((char) ('a' + next(26)));
            }
        }
        return text.toString();
    }

    private static Reader decoder() {
        Charset charset = CHARSETS[next(CHARSETS.length)];
        byte[] bytes;
        if (next(3) == 0) {
            bytes = new byte[next(30)];
            for (int i = 0; i < bytes.length; i++) bytes[i] = (byte) ODD[next(ODD.length)];
        } else {
            bytes = text(next(150) == 0 ? of(8190, 8191, 8192, 8193, 16400) : next(80)).getBytes(charset);
        }
        InputStream in = next(3) == 0 ? new ByteArrayInputStream(bytes)
                : new Slow(bytes, of(-1, -1, -1, 0, 2, 4), of(1, 2, 3, 5, 9, 5000), of(0, 0, 1, 1, 2, 3));
        return charset == StandardCharsets.UTF_8 && next(2) == 0 ? new InputStreamReader(in) : new InputStreamReader(in, charset);
    }

    private static Reader source(int depth) {
        switch (next(depth < 3 ? 8 : 4)) {
            case 0, 1, 2: return decoder();
            case 3: return new StringReader(text(next(60)));
            case 4: return new Pass(source(depth + 1), of(1, 2, 7, 90), next(3) != 0);
            default: return new BufferedReader(source(depth + 1), of(1, 2, 3, 4, 7, 16, 80));
        }
    }

    private static void call(Reader in) throws IOException {
        char[] chars = new char[12];
        int size = of(0, 1, 2, 3, 5, 7, 8, 13, 40, -1);
        switch (next(20)) {
            case 0, 1, 2 -> see(in.read());
            case 3, 4 -> {
                see(in.read(chars, of(0, 0, 1, 2, 5, 12, -1), size));
                see(new String(chars));
            }
            case 5 -> {
                chars = new char[next(9)];
                see(in.read(chars));
                see(new String(chars));
            }
            case 6, 7 -> see(in.skip(size));
            case 8 -> see(in.ready() ? 1 : 0);
            case 9, 10 -> in.mark(of(0, 1, 2, 5, 9, 30, -1));
            case 11, 12 -> in.reset();
            case 13 -> {
                switch (next(4)) {
                    case 0 -> in.close();
                    case 1 -> see(in.transferTo(new Log()));
                    default -> see(in.markSupported() ? 1 : 0);
                }
            }
            default -> {
                if (in instanceof BufferedReader lines) see(lines.readLine()); else see(in.read());
            }
        }
    }

    public static void main(String[] args) {
        for (int round = 0; round < 2500; round++) {
            Reader in = next(3) == 0 ? source(0) : new BufferedReader(source(1), of(1, 2, 3, 4, 7, 16, 80, 8192));
            int thrown = 0;
            for (int n = 4 + next(14); n > 0; n--) {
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
