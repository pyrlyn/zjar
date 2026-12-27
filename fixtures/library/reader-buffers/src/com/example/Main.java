package com.example;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.StringReader;
import java.io.Writer;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

/** Readers with more than fits into their buffers, at the end and after it. */
public final class Main {
    interface Step {
        Object run() throws IOException;
    }

    static void step(String name, Step step) {
        try {
            System.out.println(name + ": " + step.run());
        } catch (IOException | RuntimeException e) {
            System.out.println(name + " ! " + e);
        }
    }

    /** Says what it is asked for, and gives nothing now and then. */
    static final class Wide extends Reader {
        private int left;
        private int zeros;
        private char[] last;

        Wide(int left, int zeros) {
            this.left = left;
            this.zeros = zeros;
        }

        @Override
        public int read(char[] to, int from, int count) {
            System.out.print("[" + from + "," + count + (to == last ? " again] " : "] "));
            last = to;
            if (left == 0) return -1;
            if (zeros > 0 && (left & 1) == 0) {
                zeros--;
                left--;
                return 0;
            }
            int now = Math.min(left, count);
            for (int i = 0; i < now; i++) to[from + i] = (char) ('a' + left-- % 26);
            return now;
        }

        @Override
        public void close() {
        }
    }

    /** Gives these parts in turn. An empty one is the end, and more can follow. */
    static final class Parts extends InputStream {
        private final byte[][] parts;
        private int at;

        Parts(byte[]... parts) {
            this.parts = parts;
        }

        @Override
        public int read() {
            throw new AssertionError();
        }

        @Override
        public int read(byte[] to, int from, int count) {
            System.out.print("(" + from + "," + count + ") ");
            if (at == parts.length) return -1;
            byte[] part = parts[at++];
            if (part.length == 0) return -1;
            // One that is too long is a lie, as only what fits is there.
            System.arraycopy(part, 0, to, from, Math.min(count, part.length));
            return part.length;
        }
    }

    static final class Lengths extends Writer {
        @Override
        public void write(char[] from, int start, int count) {
            System.out.print("<" + from.length + "," + start + "," + count + "> ");
        }

        @Override
        public void flush() {
        }

        @Override
        public void close() {
        }
    }

    /** Gives as many characters as the next number says. */
    static final class Counts extends Reader {
        private final int[] counts;
        private int at;

        Counts(int... counts) {
            this.counts = counts;
        }

        @Override
        public int read(char[] to, int from, int count) {
            System.out.print("[" + from + "," + count + "] ");
            if (at == counts.length) return -1;
            for (int i = 0; i < counts[at]; i++) to[from + i] = (char) ('a' + at);
            return counts[at++];
        }

        @Override
        public boolean ready() {
            System.out.print("ready ");
            return true;
        }

        @Override
        public void close() {
        }
    }

    static byte[] bytes(int... values) {
        byte[] bytes = new byte[values.length];
        for (int i = 0; i < values.length; i++) bytes[i] = (byte) values[i];
        return bytes;
    }

    static byte[] joined(byte[] first, byte[] second) {
        byte[] both = new byte[first.length + second.length];
        System.arraycopy(first, 0, both, 0, first.length);
        System.arraycopy(second, 0, both, first.length, second.length);
        return both;
    }

    static String some(Reader in) throws IOException {
        char[] c = new char[9];
        int count = in.read(c);
        StringBuilder text = new StringBuilder().append(count);
        for (int i = 0; i < count; i++) text.append(' ').append((int) c[i]);
        return text.toString();
    }

    static String all(Reader in, int size) throws IOException {
        char[] c = new char[size];
        long sum = 0;
        int count = 0;
        for (int now; (now = in.read(c)) >= 0; count += now) {
            for (int i = 0; i < now; i++) sum = sum * 31 + c[i];
        }
        return count + " " + sum;
    }

    static void anyReader() {
        for (int zeros = 0; zeros < 2; zeros++) {
            Reader in = new Wide(40_000, zeros);
            step("skip", () -> in.skip(100));
            step("skip", () -> in.skip(100));
            step("skip", () -> in.skip(50));
            step("skip", () -> in.skip(5000));
            step("skip", () -> in.skip(20_000));
            step("skip", () -> in.skip(1L << 33));
            int nothing = zeros;
            step("transfer", () -> new Wide(20_000, nothing).transferTo(new Lengths()));
        }
        Reader buffered = new BufferedReader(new Wide(30_000, 2));
        step("read", buffered::read);
        step("read", () -> buffered.read(new char[9000]));
        step("read", () -> buffered.read(new char[9000]));
        step("skip", () -> buffered.skip(9000));
        step("transfer", () -> buffered.transferTo(new Lengths()));
        // As many as the buffer has, so they do not go through it.
        BufferedReader counts = new BufferedReader(new Counts(0, 2, 0, 1, 0, 0, 3, 4, 1), 4);
        for (int i = 0; i < 8; i++) step("counts", () -> some(counts));
        Writer writer = new Lengths();
        for (int size : new int[] {1023, 1024, 1025, 1500, 2048, 1, 3000, 0}) {
            step("write", () -> {
                writer.write("w".repeat(size));
                return size;
            });
            step("new", () -> {
                new Lengths().write("w".repeat(size));
                return size;
            });
        }
        step("write", () -> writer.append('c') == writer);
        step("new", () -> new Lengths().append('c') != writer);
    }

    static void decoder() {
        byte[] euros = "x€é😀z".repeat(5000).getBytes(StandardCharsets.UTF_8);
        for (int size : new int[] {1, 2, 3, 100, 8191, 8192, 8193, 50_000}) {
            step("euros by " + size, () -> all(new InputStreamReader(new java.io.ByteArrayInputStream(euros), StandardCharsets.UTF_8), size));
            step("euros, UTF-16, by " + size, () -> all(new InputStreamReader(new java.io.ByteArrayInputStream(euros), StandardCharsets.UTF_16), size));
        }
        Charset utf16 = StandardCharsets.UTF_16;
        // After an end, the mark of the next part counts again.
        InputStreamReader ends = new InputStreamReader(new Parts(bytes(0xFF, 0xFE, 'a', 0), bytes(), bytes(0xFE, 0xFF, 0, 'b'), bytes(), bytes(0, 'c'), bytes(0xFF, 0xFE), bytes(), bytes(0xFF, 0xFE, 'd', 0, 'e'), bytes(), bytes(0, 'f')), utf16);
        for (int i = 0; i < 9; i++) step("ends", () -> some(ends));
        InputStreamReader singles = new InputStreamReader(new Parts(bytes(0xFF, 0xFE, 'a', 0), bytes(), bytes(0xFE, 0xFF, 0, 'b'), bytes(), bytes(0, 'c')), utf16);
        for (int i = 0; i < 6; i++) step("ends", singles::read);
        InputStreamReader cut = new InputStreamReader(new Parts(bytes('a', 0xE2, 0x82), bytes(), bytes(0xAC, 'b'), bytes('c', 0xF0), bytes(0x9F), bytes(0x98, 0x80, 'd')), StandardCharsets.UTF_8);
        for (int i = 0; i < 6; i++) step("cut", () -> some(cut));
        // Four bytes that are no character, or not all there, also after one that takes room.
        int[][] wrongs = {{0xF0, 0x90, 0x80}, {0xF0, 0x90, 0x80, 'b'}, {0xF0, 0x90}, {0xF0, 0x90, 'b'}, {0xF0, 'b'}, {0xF4, 0x90, 0x80, 0x80}, {0xE2, 0x82}, {0xE2, 0x82, 'b'}, {0xF0, 0x90, 0x80, 0x80}};
        for (int n = 0; n < 2 * wrongs.length; n++) {
            int[] wrong = wrongs[n / 2];
            byte[] before = n % 2 == 0 ? bytes('a', 0) : new byte[0];
            for (Charset charset : new Charset[] {StandardCharsets.UTF_8, StandardCharsets.ISO_8859_1, StandardCharsets.UTF_16LE}) {
                for (int size = 1; size < 4; size++) {
                    InputStreamReader in = new InputStreamReader(new Parts(joined(before, bytes(wrong)), bytes(), bytes('x', 'y')), charset);
                    char[] room = new char[size];
                    step(charset + " wrong " + size, () -> {
                        StringBuilder counts = new StringBuilder();
                        for (int i = 0; i < 5; i++) {
                            counts.append(in.read(room)).append(':').append((int) room[0]).append(' ');
                        }
                        return counts;
                    });
                }
            }
        }
        // The character that `read` has too much is there without a wait, also
        // if it is 0.
        InputStreamReader zero = new InputStreamReader(new Parts(bytes('a', 0)), StandardCharsets.UTF_8);
        step("zero", zero::ready);
        step("zero", zero::read);
        step("zero", zero::ready);
        step("zero", zero::read);
        step("zero", zero::ready);
        step("zero", zero::read);
        for (int more : new int[] {8191, 8192, 9000}) {
            InputStreamReader wrong = new InputStreamReader(new Parts(bytes('a', 0xC3), new byte[more]), StandardCharsets.UTF_8);
            step("too much " + more, () -> some(wrong));
            step("too much " + more, () -> some(wrong));
        }
    }

    static void lines() {
        String text = ("a line\r\n" + "b".repeat(9000) + "\n\nc\r").repeat(3);
        for (int size : new int[] {1, 2, 7, 8192}) {
            BufferedReader in = new BufferedReader(new StringReader(text), size);
            step("lines by " + size, () -> {
                long sum = 0;
                int count = 0;
                for (String line; (line = in.readLine()) != null; count++) sum = sum * 31 + line.hashCode();
                return count + " " + sum;
            });
            BufferedReader marks = new BufferedReader(new StringReader(text), size);
            step("mark", () -> {
                StringBuilder seen = new StringBuilder();
                for (int limit : new int[] {0, 1, 5, 40, 9000}) {
                    marks.mark(limit);
                    int first = 0;
                    for (int i = 0; i < limit; i++) first = first * 31 + marks.read();
                    marks.reset();
                    int second = 0;
                    for (int i = 0; i < limit; i++) second = second * 31 + marks.read();
                    seen.append(first).append(first == second ? " same " : " other ");
                }
                return seen;
            });
        }
    }

    public static void main(String[] args) {
        anyReader();
        decoder();
        lines();
    }
}
