package com.example;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.StringReader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

/** What a program normally does with readers, and the errors. */
public final class Main {
    interface Step {
        Object run() throws IOException;
    }

    interface Action {
        void run() throws IOException;
    }

    static void step(String name, Step step) {
        try {
            System.out.println(name + ": " + step.run());
        } catch (IOException | RuntimeException e) {
            System.out.println(name + " ! " + e);
        }
    }

    static void fails(String name, Action action) {
        step(name, () -> {
            action.run();
            return "nothing thrown";
        });
    }

    /** Has only what a reader must have. */
    static class Digits extends Reader {
        private int at;

        Digits() {
        }

        Digits(Object lock) {
            super(lock);
        }

        @Override
        public int read(char[] c, int off, int len) {
            if (at == 25) return -1;
            int count = Math.min(Math.min(len, 4), 25 - at);
            for (int i = 0; i < count; i++) c[off + i] = (char) ('0' + at++ % 10);
            return count;
        }

        @Override
        public void close() throws IOException {
            throw new IOException("cannot close");
        }
    }

    /** Says that it has read so many. */
    static final class Wrong extends InputStream {
        private final int count;

        Wrong(int count) {
            this.count = count;
        }

        @Override
        public int read() {
            return 'w';
        }

        @Override
        public int read(byte[] b, int off, int len) {
            return count;
        }
    }

    static String all(Reader in) throws IOException {
        StringBuilder text = new StringBuilder();
        for (int c; (c = in.read()) >= 0; ) text.append(c).append(' ');
        return text.toString();
    }

    static void lines(String name, String text, int size) throws IOException {
        System.out.println("-- " + name);
        try (BufferedReader in = new BufferedReader(new StringReader(text), size)) {
            for (String line; (line = in.readLine()) != null; ) System.out.println("[" + line + "]");
        }
    }

    static void bufferedReader() throws IOException {
        for (int size : new int[] {1, 5, 8192}) {
            lines("all ends of a line", "one\ntwo\r\nthree\r\rfive\n\n", size);
            lines("no end", "a line\nand another one", size);
            lines("nothing", "", size);
        }
        BufferedReader in = new BufferedReader(new StringReader("first\r\nsecond\r\nthird"), 4);
        step("line", in::readLine);
        in.mark(20);
        step("read", in::read);
        step("line", in::readLine);
        fails("reset", in::reset);
        step("line", in::readLine);
        fails("reset", in::reset);
        in.mark(1);
        step("skip", () -> in.skip(12));
        step("line", in::readLine);
        fails("lost mark", in::reset);
        step("end", in::readLine);
        step("ready", in::ready);
        in.close();
        in.close();
        step("closed", in::readLine);
        step("closed", in::ready);
        fails("closed", in::reset);
        BufferedReader digits = new BufferedReader(new Digits());
        fails("no mark", digits::reset);
        fails("close", digits::close);
        step("closed", digits::read);
    }

    static void decoder() {
        String text = "a\u00df\u20ac\ud83d\ude00z";
        for (Charset charset : new Charset[] {StandardCharsets.UTF_8, StandardCharsets.UTF_16, StandardCharsets.UTF_16LE}) {
            InputStreamReader in = new InputStreamReader(new ByteArrayInputStream(text.getBytes(charset)), charset);
            step(charset.name(), () -> all(in));
        }
        byte[] cut = {'a', (byte) 0xE2, (byte) 0x82};
        step("cut", () -> all(new InputStreamReader(new ByteArrayInputStream(cut))));
        InputStreamReader pair = new InputStreamReader(new ByteArrayInputStream("\ud83d\ude00".getBytes(StandardCharsets.UTF_8)));
        step("half", pair::read);
        step("ready", pair::ready);
        fails("close", pair::close);
        step("other half", pair::read);
        step("closed", pair::read);
        step("closed", pair::ready);
        step("nothing read", () -> new InputStreamReader(new Wrong(0)).read());
        step("too much read", () -> new InputStreamReader(new Wrong(8193)).read());
        step("no stream", () -> new InputStreamReader(null));
        step("no charset", () -> new InputStreamReader(new Wrong(1), (Charset) null));
        step("bounds", () -> new InputStreamReader(new Wrong(1)).read(new char[2], 1, 2));
        step("bounds", () -> new InputStreamReader(new Wrong(1)).read(null, -1, 2));
        step("no array", () -> new InputStreamReader(new Wrong(1)).read(null, 0, 2));
    }

    static void others() {
        char[] none = null;
        StringReader in = new StringReader("hello world");
        step("skip", () -> in.skip(6) + " " + in.skip(-2) + " " + in.read() + " " + in.skip(100) + " " + in.skip(-1));
        fails("back", in::reset);
        step("read", () -> {
            char[] c = new char[8];
            return in.read(c, 2, 5) + new String(c, 2, 5);
        });
        step("bounds", () -> in.read(new char[3], 2, 2));
        step("no array", () -> in.read(none, 0, 1));
        fails("mark", () -> in.mark(-1));
        in.close();
        step("closed", in::read);
        step("closed", () -> in.skip(1));
        step("no string", () -> new StringReader(null));

        Digits digits = new Digits();
        step("read", digits::read);
        step("read", () -> digits.read(new char[3]));
        step("no array", () -> digits.read(none));
        step("skip", () -> digits.skip(6));
        step("skip", () -> digits.skip(-1));
        step("ready", () -> digits.ready() + " " + digits.markSupported());
        fails("mark", () -> digits.mark(1));
        fails("reset", digits::reset);
        step("rest", () -> all(digits));
        step("skip", () -> digits.skip(6));
        step("no lock", () -> new Digits(null));

        BufferedReader buffered = new BufferedReader(new StringReader("abc"));
        step("no array", () -> buffered.read(none, 0, 1));
        step("bounds", () -> buffered.read(new char[2], -1, 1));
        step("skip", () -> buffered.skip(-1));
        fails("mark", () -> buffered.mark(-1));
        step("size", () -> new BufferedReader(new Digits(), 0));
        step("no reader", () -> new BufferedReader(null, 0));
    }

    public static void main(String[] args) throws IOException {
        bufferedReader();
        decoder();
        others();
    }
}
