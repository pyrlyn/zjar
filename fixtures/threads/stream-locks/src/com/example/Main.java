package com.example;

import java.io.*;

public class Main {
    interface Act { void run() throws Exception; }

    static final class In extends BufferedReader {
        In(Reader in) { super(in); }
        Object lock() { return lock; }
    }

    static final class Text extends StringReader {
        Text() { super("one\ntwo\nthree\n"); }
        Object lock() { return lock; }
    }

    static final class Decoded extends InputStreamReader {
        Decoded(InputStream in) { super(in); }
        Object lock() { return lock; }
    }

    static final class Out extends BufferedWriter {
        Out(Writer out) { super(out); }
        Object lock() { return lock; }
    }

    static final class Print extends PrintWriter {
        Print(Writer out) { super(out); }
        Object lock() { return lock; }
    }

    static final class Kept extends StringWriter {
        Object lock() { return lock; }
    }

    static class Plain extends Writer {
        final StringBuilder text = new StringBuilder();
        Plain() {}
        Plain(Object lock) { super(lock); }
        public void write(char[] b, int off, int len) { text.append(b, off, len); }
        public void flush() {}
        public void close() {}
        Object lock() { return lock; }
    }

    /** Whether the thread that runs `act` has to wait for the monitor of `lock`. */
    static void test(String name, Object lock, Act act) throws Exception {
        Thread other = new Thread(() -> {
            try {
                act.run();
            } catch (Exception e) {
                System.out.println(e);
            }
        });
        boolean waited;
        synchronized (lock) {
            other.start();
            // A thread can wait a moment for a lock of the JVM, but not so long.
            int times = 0;
            while (times < 20 && other.getState() != Thread.State.TERMINATED) {
                times = other.getState() == Thread.State.BLOCKED ? times + 1 : 0;
                Thread.sleep(1);
            }
            waited = times == 20;
        }
        other.join();
        System.out.println(name + " " + waited);
    }

    public static void main(String[] args) throws Exception {
        Text text = new Text();
        In in = new In(text);
        System.out.println((in.lock() == text) + " " + (text.lock() == text));
        test("reader, its lock", text, in::readLine);
        test("reader, itself", in, in::readLine);
        test("text", text, text::read);
        test("reader skip", text, () -> in.skip(1));
        InputStream bytes = new ByteArrayInputStream(new byte[20]);
        Decoded decoded = new Decoded(bytes);
        System.out.println(decoded.lock() == bytes);
        test("decoder", decoded, decoded::read);

        Kept kept = new Kept();
        System.out.println(kept.lock() == kept.getBuffer());
        test("kept", kept.getBuffer(), () -> kept.write("a"));
        test("kept, itself", kept, () -> kept.write("b"));
        Out out = new Out(kept);
        System.out.println(out.lock() == kept);
        test("writer, its lock", kept, () -> out.write("c"));
        test("writer, itself", out, () -> out.write("d"));
        test("writer flush", kept, out::flush);
        Print print = new Print(out);
        System.out.println(print.lock() == out);
        test("printer, its lock", out, () -> print.print("e"));
        test("printer, itself", print, () -> print.print("f"));
        print.close();
        System.out.println(kept);

        Plain plain = new Plain();
        test("plain", plain, () -> plain.write("g"));
        Plain other = new Plain("lock");
        test("other", "lock", () -> other.write(1));
        test("other, itself", other, () -> other.append('h'));
        System.out.println(plain.text.length() + " " + other.text.length() + " " + other.lock());
    }
}
