package com.example;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** Streams of bytes. Those of this program print each call that the methods of Java make. */
public final class Main {
    static final class Slow extends InputStream {
        final int end;
        final int bad;
        int at;

        Slow(int end, int bad) {
            this.end = end;
            this.bad = bad;
        }

        @Override
        public int read() throws IOException {
            System.out.print("r");
            if (at == bad) {
                at++;
                throw new IOException("at " + bad);
            }
            return at < end ? (at++ * 7) & 255 : -1;
        }

        @Override
        public int available() {
            return end - at > 5 ? 5 : 0;
        }

        @Override
        public void close() {
            System.out.print("c");
        }
    }

    static final class Loud extends FilterInputStream {
        Loud(InputStream in) {
            super(in);
        }

        @Override
        public int read(byte[] to, int from, int count) throws IOException {
            System.out.print("R" + from + "," + count + " ");
            return in.read(to, from, count);
        }

        @Override
        public void close() throws IOException {
            System.out.print("C");
            super.close();
        }
    }

    static final class Log extends OutputStream {
        @Override
        public void write(int b) {
            System.out.print(" " + b);
        }

        @Override
        public void flush() {
            System.out.print("F");
        }
    }

    /** The fields that a subclass sees. */
    static final class Room extends ByteArrayOutputStream {
        Room(int size) {
            super(size);
        }

        String room() {
            return count + " of " + buf.length;
        }
    }

    static final class Marks extends BufferedInputStream {
        Marks(InputStream in, int size) {
            super(in, size);
        }

        String marks() {
            return pos + " of " + count + " of " + buf.length + ", mark " + markpos + " for " + marklimit;
        }
    }

    interface Step {
        Object run() throws IOException;
    }

    static void step(Step step) {
        try {
            Object result = step.run();
            System.out.println(result instanceof byte[] ? Arrays.toString((byte[]) result) : result);
        } catch (IOException | RuntimeException e) {
            System.out.println(e);
        }
    }

    static void read(String name, InputStream in) {
        System.out.println("-- " + name);
        byte[] bytes = new byte[10];
        step(in::read);
        step(() -> in.read(bytes));
        step(() -> in.available() + " " + in.markSupported());
        step(() -> in.skip(3));
        in.mark(4);
        step(() -> in.read(bytes, 2, 5));
        step(() -> bytes);
        step(() -> {
            in.reset();
            return in.read();
        });
        step(() -> in.readNBytes(bytes, 1, 6));
        step(() -> in.readNBytes(4));
        step(() -> in.read(bytes, 0, 0));
        step(() -> in.transferTo(new Log()));
        step(in::read);
        step(() -> {
            in.skipNBytes(0);
            in.skipNBytes(2);
            return "skipped";
        });
        step(in::readAllBytes);
        step(() -> {
            in.close();
            return in.read();
        });
    }

    static void output(byte[] bytes) throws IOException {
        System.out.println("-- output");
        ByteArrayOutputStream out = new ByteArrayOutputStream(2);
        out.write(65);
        out.write(bytes, 13, 3);
        out.writeBytes("h\u00e9llo".getBytes(StandardCharsets.UTF_8));
        System.out.println(out.size() + " " + Arrays.toString(out.toByteArray()));
        out.reset();
        out.write("h\u00e9y".getBytes(StandardCharsets.UTF_8));
        System.out.println(out + " " + out.toString(StandardCharsets.UTF_8) + " " + out.toString(StandardCharsets.UTF_16BE).length());
        out.writeTo(System.out);
        System.out.println();
        out.writeTo(new Log());
        out.close();
        out.flush();
        try (OutputStream log = new Log()) {
            log.write(new byte[] {1, 2, 3});
            log.write(new byte[] {1, 2, 3}, 1, 1);
            log.flush();
        }
        System.out.println();
    }

    static void errors(byte[] bytes) {
        System.out.println("-- errors");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] none = null;
        step(() -> new ByteArrayOutputStream(-1));
        step(() -> new BufferedInputStream(null, 0));
        step(() -> new BufferedInputStream(null).read());
        step(() -> new ByteArrayInputStream(none));
        step(() -> new ByteArrayInputStream(none, 0, 0));
        step(() -> new ByteArrayInputStream(bytes).read(none, 0, 1));
        step(() -> new ByteArrayInputStream(bytes).read(bytes, 60, 11));
        step(() -> new Slow(3, -1).read(bytes, -1, 1));
        step(() -> new Slow(3, -1).readNBytes(-1));
        step(() -> new Slow(3, -1).transferTo(null));
        step(() -> {
            new Slow(3, -1).skipNBytes(8);
            return null;
        });
        step(() -> {
            out.write(none, 0, 0);
            return null;
        });
        step(() -> {
            out.write(bytes, 1, 70);
            return null;
        });
        step(() -> {
            out.write(none);
            return null;
        });
        step(() -> {
            out.writeTo(null);
            return null;
        });
        step(() -> {
            new Log().write(none);
            return null;
        });
        // A stream that says less than it has skipped, and one that says more.
        for (long wrong : new long[] {-1, 9}) {
            step(() -> {
                new InputStream() {
                    @Override
                    public int read() {
                        return 1;
                    }

                    @Override
                    public long skip(long count) {
                        return wrong;
                    }
                }.skipNBytes(5);
                return null;
            });
        }
        step(() -> {
            throw new EOFException("mine");
        });
    }

    static void buffers(byte[] bytes) throws IOException {
        System.out.println("-- buffers");
        Room room = new Room(3);
        System.out.println(room.room());
        for (int count : new int[] {2, 2, 1, 20, 0, 5}) {
            room.write(bytes, 0, count);
            System.out.println(room.room());
        }
        Marks in = new Marks(new ByteArrayInputStream(bytes), 4);
        System.out.println(in.marks());
        in.read();
        in.read();
        in.mark(11);
        for (int i = 0; i < 14; i++) {
            in.read();
            System.out.println(in.marks());
        }
        step(() -> {
            in.reset();
            return null;
        });
        in.mark(1);
        step(() -> in.read(bytes, 0, 2) + " " + in.marks());
        in.reset();
        step(() -> in.read() + " " + in.marks() + " " + in.available());
        in.close();
        step(in::available);
    }

    static void print(byte[] bytes) throws IOException {
        System.out.println("-- print");
        byte[] none = null;
        step(() -> {
            System.out.write(bytes, 60, 20);
            return null;
        });
        step(() -> {
            System.out.write(new byte[300], 200, 129);
            return null;
        });
        step(() -> {
            System.out.write(new byte[300], 200, 120);
            return null;
        });
        step(() -> {
            System.out.write(new byte[300], -1, 200);
            return null;
        });
        step(() -> {
            System.out.write(none, 0, 1);
            return null;
        });
        step(() -> {
            System.out.write(none, 0, 200);
            return null;
        });
        step(() -> {
            System.out.write(none);
            return null;
        });
        byte[] line = new byte[200];
        Arrays.fill(line, (byte) '-');
        line[199] = '\n';
        System.out.write(line);
        System.out.write(line, 150, 50);
        new ByteArrayInputStream("to the output\n".getBytes(StandardCharsets.UTF_8)).transferTo(System.out);
        for (int i = 0; i < 200; i++) {
            System.out.write('a' + i % 26);
        }
        System.out.write(0x100 + '\n');
        System.out.write('b');
        System.out.print("c");
        System.out.write('d');
        System.out.println();
        System.out.write('e');
        System.out.print("");
        System.out.flush();
        System.out.write('f');
        System.out.write('\n');
        // Nobody sees these: nothing follows them, not even the rest of a
        // character.
        System.out.write('g');
        System.err.write('g');
        System.err.print('\ud83d');
    }

    /** Gives many bytes, says how many it was asked for, and gives none now and then. */
    static final class Wide extends InputStream {
        int left;
        int zeros;

        Wide(int left, int zeros) {
            this.left = left;
            this.zeros = zeros;
        }

        @Override
        public int read() {
            return left > 0 ? left-- & 255 : -1;
        }

        @Override
        public int read(byte[] to, int from, int count) {
            System.out.print("[" + from + "," + count + "]");
            if (left == 0) return -1;
            if (zeros > 0 && (left & 1) == 0) {
                zeros--;
                left--;
                return 0;
            }
            int now = Math.min(left, count);
            for (int i = 0; i < now; i++) to[from + i] = (byte) left--;
            return now;
        }
    }

    /** Says that it has more, and then gives nothing once. */
    static final class Promises extends FilterInputStream {
        Promises(InputStream in) {
            super(in);
        }

        @Override
        public int available() {
            return 3;
        }
    }

    static long sum(byte[] bytes) {
        long sum = bytes.length;
        for (byte b : bytes) sum = sum * 31 + b;
        return sum;
    }

    static final class Parts extends OutputStream {
        @Override
        public void write(int b) {
            System.out.print(" " + b);
        }

        @Override
        public void write(byte[] from, int start, int count) {
            System.out.print("<" + start + "," + count + ">");
        }
    }

    static void wide() throws IOException {
        System.out.println(new Wide(5, 0).available());
        step(() -> sum(new Wide(20_001, 0).readAllBytes()));
        step(() -> sum(new Wide(8192, 0).readAllBytes()));
        step(() -> sum(new Wide(20_002, 1).readAllBytes()));
        step(() -> sum(new Wide(20_000, 0).readNBytes(9000)));
        step(() -> new Wide(100, 1).readNBytes(new byte[50], 3, 40));
        step(() -> new Wide(9000, 0).skip(5000));
        step(() -> new Wide(9000, 1).skip(5000));
        step(() -> new Wide(3000, 0).skip(1L << 40));
        step(() -> new Wide(17_000, 0).transferTo(new Parts()));
        step(() -> new Wide(100, 1).transferTo(new Parts()));
        InputStream buffered = new BufferedInputStream(new Wide(20_000, 0));
        step(() -> buffered.read());
        step(() -> buffered.read(new byte[9000]));
        step(() -> buffered.skip(100));
        InputStream promises = new BufferedInputStream(new Promises(new Wide(20, 1)), 8);
        step(() -> promises.read(new byte[6]));
        step(() -> promises.read(new byte[6]));
        InputStream long_ago = new BufferedInputStream(new Promises(new Wide(20, 1)), 4);
        step(() -> long_ago.read(new byte[6]));
        step(() -> long_ago.read(new byte[16]));
        InputStream much = new ByteArrayInputStream(new byte[300_000]);
        step(() -> much.transferTo(new Parts()));
        step(() -> much.transferTo(null));
        step(() -> new ByteArrayInputStream(new byte[3]).transferTo(null));
        Room single = new Room(3);
        for (int i = 0; i < 100; i++) {
            single.write(i);
            System.out.print(single.room() + "; ");
        }
        System.out.println();
    }

    public static void main(String[] args) throws IOException {
        // The input is empty. So much does not go through the buffer.
        System.out.println(System.in.read(new byte[8192]) + " " + System.in.read(new byte[9000], 3, 8500) + " " + System.in.read());
        byte[] bytes = new byte[70];
        for (int i = 0; i < bytes.length; i++) {
            bytes[i] = (byte) (i * 5);
        }
        read("slow", new Slow(60, -1));
        read("fails in the array", new Slow(60, 5));
        read("fails at its start", new Slow(60, 11));
        read("buffered", new BufferedInputStream(new Slow(60, -1), 4));
        read("buffered, fails", new BufferedInputStream(new Slow(60, 20), 7));
        read("buffered, fails early", new BufferedInputStream(new Slow(60, 11)));
        read("bytes", new ByteArrayInputStream(bytes));
        read("part", new ByteArrayInputStream(bytes, 10, 25));
        read("buffered bytes", new BufferedInputStream(new ByteArrayInputStream(bytes, 60, 100), 3));
        read("filter", new Loud(new Slow(60, 30)));
        output(bytes);
        errors(bytes);
        buffers(bytes);
        wide();
        print(bytes);
    }
}
