package com.example;

import java.io.BufferedOutputStream;
import java.io.BufferedWriter;
import java.io.ByteArrayOutputStream;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.PrintStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.io.Writer;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

/**
 * Thousands of calls on writers and print streams over each other, chosen by a
 * sequence of numbers that is always the same. Each line has a number made from
 * the calls that reached the program's own classes and what they were given.
 */
public final class Main {
    private static final Charset[] CHARSETS = {
        StandardCharsets.UTF_8, StandardCharsets.US_ASCII, StandardCharsets.ISO_8859_1,
        StandardCharsets.UTF_16, StandardCharsets.UTF_16BE, StandardCharsets.UTF_16LE,
    };
    private static final String LETTERS = "ab\n\r é€\ud83d\ude00\ud83d\udfffz";
    private static long state = 20232;
    private static long seen;
    private static int calls;

    private Main() {
    }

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

    private static void fail(int one) throws IOException {
        if (one == 0) return;
        int how = next(one);
        if (how == 0) throw new IOException("failed");
        if (how == 1) throw new IllegalStateException("failed badly");
    }

    private static final class Bytes extends OutputStream {
        private final int fails;

        Bytes(int fails) {
            this.fails = fails;
        }

        @Override
        public void write(int b) throws IOException {
            see(1);
            see(b);
            fail(fails);
        }

        @Override
        public void write(byte[] b, int off, int len) throws IOException {
            see(2);
            see(len);
            for (int i = 0; i < len; i++) see(b[off + i]);
            fail(fails);
        }

        @Override
        public void flush() throws IOException {
            see(3);
            fail(fails);
        }

        @Override
        public void close() throws IOException {
            see(4);
            fail(fails);
        }
    }

    private static final class Characters extends Writer {
        private final int fails;

        Characters(int fails) {
            this.fails = fails;
        }

        @Override
        public void write(char[] c, int off, int len) throws IOException {
            see(5);
            see(len);
            for (int i = 0; i < len; i++) see(c[off + i]);
            fail(fails);
        }

        @Override
        public void flush() throws IOException {
            see(6);
            fail(fails);
        }

        @Override
        public void close() throws IOException {
            see(7);
            fail(fails);
        }
    }

    private static OutputStream stream(int depth) {
        switch (next(depth < 3 ? 7 : 2)) {
            case 0: return new Bytes(0);
            case 1: return new Bytes(9);
            case 2: return new FilterOutputStream(stream(depth + 1));
            case 3, 4: return new BufferedOutputStream(stream(depth + 1), of(1, 2, 3, 7, 40, 8192));
            default: return printStream(depth);
        }
    }

    private static PrintStream printStream(int depth) {
        OutputStream out = stream(depth + 1);
        switch (next(3)) {
            case 0: return new PrintStream(out);
            case 1: return new PrintStream(out, true);
            default: return new PrintStream(out, next(2) == 0, CHARSETS[next(CHARSETS.length)]);
        }
    }

    private static Writer writer(int depth) {
        switch (next(depth < 3 ? 9 : 2)) {
            case 0: return new Characters(0);
            case 1: return new Characters(9);
            case 2, 3: return new OutputStreamWriter(stream(depth + 1), CHARSETS[next(CHARSETS.length)]);
            case 4, 5: return new BufferedWriter(writer(depth + 1), of(1, 2, 3, 7, 40, 8192));
            case 6: return new PrintWriter(stream(depth + 1), next(2) == 0);
            default: return new PrintWriter(writer(depth + 1), next(2) == 0);
        }
    }

    private static String text() {
        int length = next(60) == 0 ? of(8190, 8192, 8193, 9000) : of(0, 1, 2, 3, 5, 8, 13, 40);
        StringBuilder text = new StringBuilder(length);
        while (text.length() < length) text.append(LETTERS.charAt(next(LETTERS.length())));
        return text.toString();
    }

    private static void print(PrintStream out) {
        switch (next(16)) {
            case 0 -> out.print(text());
            case 1 -> out.println(text());
            case 2 -> out.print(text().toCharArray());
            case 3 -> out.println(text().toCharArray());
            case 4 -> out.print(LETTERS.charAt(next(LETTERS.length())));
            case 5 -> out.println(LETTERS.charAt(next(LETTERS.length())));
            case 6 -> out.print(next(1000) - 500);
            case 7 -> out.println(next(1000) - 500);
            case 8 -> out.print(next(100) / 8.0);
            case 9 -> out.println((next(100) - 50L) << 40);
            case 10 -> out.print(next(2) == 0);
            case 11 -> out.println((Object) null);
            case 12 -> out.println();
            case 13 -> out.append(text(), 0, 0).append('x').append(null);
            case 14 -> see(out.checkError() ? 1 : 0);
            default -> out.print((char[]) null);
        }
    }

    private static void print(PrintWriter out) {
        switch (next(14)) {
            case 0 -> out.print(text());
            case 1 -> out.println(text());
            case 2 -> out.print(text().toCharArray());
            case 3 -> out.println(text().toCharArray());
            case 4 -> out.print(LETTERS.charAt(next(LETTERS.length())));
            case 5 -> out.println(LETTERS.charAt(next(LETTERS.length())));
            case 6 -> out.print(next(1000) - 500);
            case 7 -> out.println(next(1000) - 500);
            case 8 -> out.println(next(100) / 8.0f);
            case 9 -> out.print((next(100) - 50L) << 40);
            case 10 -> out.println(next(2) == 0);
            case 11 -> out.print((Object) null);
            case 12 -> out.println();
            default -> see(out.checkError() ? 1 : 0);
        }
    }

    private static void write(OutputStream out) throws IOException {
        byte[] bytes = new byte[next(40) == 0 ? of(8191, 8192, 8193) : 12];
        for (int i = 0; i < 12; i++) bytes[i] = (byte) (i * 5);
        switch (next(12)) {
            case 0, 1, 2 -> out.write(next(300));
            case 3, 4 -> out.write(bytes);
            case 5, 6, 7 -> out.write(bytes, of(0, 0, 1, 5, -1), of(0, 1, 2, 3, 7, 8, -1));
            case 8, 9 -> out.flush();
            case 10 -> out.write(null, 0, next(2));
            default -> {
                if (next(4) == 0) out.close();
            }
        }
    }

    private static void write(Writer out) throws IOException {
        String text = text();
        switch (next(14)) {
            case 0, 1 -> out.write(LETTERS.charAt(next(LETTERS.length())));
            case 2, 3, 4 -> out.write(text);
            case 5 -> out.write(text.toCharArray());
            case 6 -> out.write(text, of(0, 1, 2, -1), of(0, 1, 2, 3, 7, -1));
            case 7 -> out.write(text.toCharArray(), of(0, 1, 2, -1), of(0, 1, 2, 3, 7, -1));
            case 8 -> out.append(text).append('y').append(null);
            case 9, 10 -> out.flush();
            case 11 -> out.append(text, of(0, 0, 0, 1), of(0, 1, 2));
            case 12 -> out.write((char[]) null, 0, next(2));
            default -> {
                if (next(4) == 0) out.close();
            }
        }
    }

    private static void round(int kind) throws IOException {
        OutputStream out = kind == 0 ? stream(0) : kind == 1 ? printStream(0) : null;
        Writer text = kind == 2 ? writer(0) : kind == 3 ? new PrintWriter(writer(1), next(2) == 0) : null;
        for (int i = next(25); i >= 0; i--) {
            try {
                if (out instanceof PrintStream && next(4) > 0) print((PrintStream) out);
                else if (out != null) write(out);
                else if (text instanceof PrintWriter && next(3) > 0) print((PrintWriter) text);
                else write(text);
            } catch (IOException | RuntimeException e) {
                see(e.toString().hashCode());
            }
        }
        if (next(8) > 0) {
            if (out != null) out.close();
            else text.close();
        }
    }

    public static void main(String[] args) {
        for (int i = 0; i < 2000; i++) {
            try {
                round(i % 4);
            } catch (IOException | RuntimeException e) {
                see(e.toString().hashCode());
            }
            if (i % 40 == 39) System.out.println(i + " " + calls + " " + seen);
        }
        // What went in comes out again.
        for (int i = 0; i < 300; i++) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            StringWriter copy = new StringWriter();
            PrintStream one = new PrintStream(bytes, next(2) == 0, StandardCharsets.UTF_16BE);
            PrintWriter two = new PrintWriter(copy);
            for (int parts = next(20); parts > 0; parts--) {
                String part = text().replace('\ud83d', 'h').replace('\ude00', 'l').replace('\udfff', 'l');
                one.print(part);
                two.print(part);
            }
            one.close();
            two.close();
            if (!copy.toString().equals(bytes.toString(StandardCharsets.UTF_16BE))) System.out.println("differs " + i);
        }
        System.out.println(calls + " " + seen);
    }
}
