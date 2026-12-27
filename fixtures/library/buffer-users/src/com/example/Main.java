package com.example;

import java.io.*;
import java.nio.*;
import java.nio.channels.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** What takes a buffer or a channel outside of java.nio. */
public class Main {
    /** Gives a few characters at a time, and sometimes none. */
    static final class Parts implements Readable, Closeable {
        private final String text;
        private int at;

        Parts(String text) {
            this.text = text;
        }

        @Override
        public int read(CharBuffer cb) throws IOException {
            if (at == text.length()) return -1;
            int count = Math.min(Math.min(at % 4, cb.remaining()), text.length() - at);
            if (count == 0) {
                cb.append(text.charAt(at++));
                return at % 8 == 1 ? 1 : 1;
            }
            cb.put(text, at, at + count);
            at += count;
            return count;
        }

        @Override
        public void close() throws IOException {
            System.out.println("closed at " + at);
            throw new IOException("close");
        }
    }

    static final class Upper extends Reader {
        private final Reader in;

        Upper(Reader in) {
            this.in = in;
        }

        @Override
        public int read(char[] c, int off, int len) throws IOException {
            System.out.println("read " + off + " " + len + " of " + c.length);
            int count = in.read(c, off, len);
            for (int i = off; i < off + count; i++) c[i] = Character.toUpperCase(c[i]);
            return count;
        }

        @Override
        public void close() throws IOException {
            in.close();
        }
    }

    static void attempt(Runnable r) {
        try {
            r.run();
            System.out.println("nothing");
        } catch (RuntimeException e) {
            System.out.println(e);
        }
    }

    public static void main(String[] args) throws IOException {
        Scanner parts = new Scanner(new Parts("12 words and 3.5 numbers\nin some lines\n"));
        System.out.println(parts.nextInt() + parts.next() + parts.next() + parts.nextDouble() + parts.nextLine());
        System.out.println(parts.nextLine() + parts.hasNext());
        parts.close();
        System.out.println(parts.ioException());

        byte[] bytes = "7 \u20AC 8\n".getBytes(StandardCharsets.UTF_8);
        Scanner channel = new Scanner(Channels.newChannel(new ByteArrayInputStream(bytes)), "UTF-8");
        System.out.println(channel.nextInt() + channel.next() + channel.nextInt());
        Scanner wrong = new Scanner(Channels.newChannel(new ByteArrayInputStream(new byte[] {'a', ' ', -1, ' ', 'b'})), StandardCharsets.UTF_8);
        while (wrong.hasNext()) System.out.println(wrong.next());
        System.out.println(wrong.ioException());
        attempt(() -> new Scanner((ReadableByteChannel) null));
        attempt(() -> new Scanner(Channels.newChannel(new ByteArrayInputStream(bytes)), "none such"));
        attempt(() -> new Scanner(Channels.newChannel(new ByteArrayInputStream(bytes)), (String) null));

        CharBuffer room = CharBuffer.wrap(new char[10], 2, 6).slice();
        Reader upper = new Upper(new StringReader("some letters"));
        System.out.println(upper.read(room) + " " + room + " " + Arrays.toString(room.array()));
        System.out.println(upper.read(room) + " " + upper.read(room));
        CharBuffer other = ByteBuffer.allocate(20).asCharBuffer();
        System.out.println(upper.read(other) + " " + other.flip());
        attempt(() -> {
            try {
                upper.read(CharBuffer.wrap("text"));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
        attempt(() -> {
            try {
                upper.read((CharBuffer) null);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });

        LongBuffer longs = LongBuffer.wrap(new long[] {1, 5, 0, 0}, 1, 3);
        System.out.println(BitSet.valueOf(longs) + " " + longs.position());
        ByteBuffer some = ByteBuffer.wrap(new byte[] {9, 1, 0, 0, 0, 0, 0, 0, 0, 0, -128, 0}, 1, 11);
        System.out.println(BitSet.valueOf(some) + " " + some.position() + " " + some.order());
        System.out.println(new StringBuilder("a").append(CharBuffer.wrap("bcd"), 1, 2).insert(0, CharBuffer.wrap("xy")) + String.join("-", CharBuffer.wrap("l"), "m"));
        System.out.println("bcd".contentEquals(CharBuffer.wrap("bcd")) + " " + "abcde".contains(CharBuffer.wrap("bcd")) + " " + CharSequence.compare(CharBuffer.wrap("a"), "b"));
        System.out.printf("%s %10s%n", CharBuffer.wrap("text"), ByteBuffer.allocate(1).order());
        Appendable to = CharBuffer.allocate(20);
        new Formatter(to).format("%d-%s", 5, "x");
        System.out.println(((CharBuffer) to).flip());
        TreeSet<ByteBuffer> sorted = new TreeSet<>(List.of(ByteBuffer.wrap(new byte[] {1, 2}), ByteBuffer.wrap(new byte[] {-1}), ByteBuffer.wrap(new byte[] {1})));
        for (ByteBuffer b : sorted) System.out.println(Arrays.toString(b.array()));
    }
}
