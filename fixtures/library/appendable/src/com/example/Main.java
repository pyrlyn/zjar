package com.example;

import java.io.IOException;
import java.io.StringReader;
import java.io.Writer;

/** `Writer`, which a class of the program extends, and `Appendable`. */
public final class Main {
    static final class Parts extends Writer {
        final StringBuilder text = new StringBuilder();
        char[] last;

        @Override
        public void write(char[] c, int off, int len) {
            text.append(c == last ? "=" : "+").append(c.length).append(',').append(off).append(':').append(c, off, len).append('\n');
            last = c;
        }

        @Override
        public void flush() {
            text.append("flush\n");
        }

        @Override
        public void close() {
            text.append("close\n");
        }
    }

    interface Action {
        void run() throws IOException;
    }

    static void step(Action action) {
        try {
            action.run();
            System.out.println("nothing thrown");
        } catch (IOException | RuntimeException e) {
            System.out.println(e);
        }
    }

    static void fill(Appendable to) throws IOException {
        to.append("text").append('c').append("0123", 1, 3).append(null).append(null, 1, 3).append(new StringBuilder("built"));
    }

    public static void main(String[] args) throws IOException {
        Parts parts = new Parts();
        parts.write('a');
        parts.write(0x12345);
        parts.write("a string");
        parts.write("a string", 2, 3);
        parts.write(new char[] {'c', 'd'});
        parts.write("");
        parts.write("x".repeat(1024));
        parts.write("y".repeat(1030), 3, 1025);
        fill(parts);
        System.out.println(new StringReader("from a reader").transferTo(parts));
        parts.flush();
        parts.close();
        System.out.print(parts.text);

        String none = null;
        char[] nothing = null;
        step(() -> parts.write(none));
        step(() -> parts.write(nothing));
        step(() -> parts.write("abc", 2, 2));
        step(() -> parts.write("abc", 0, -1));
        step(() -> parts.append("abc", 2, 1));
        step(() -> new StringReader("text").transferTo(null));

        StringBuilder builder = new StringBuilder("builder ");
        fill(builder);
        System.out.println(builder);
        StringBuffer buffer = new StringBuffer("buffer ");
        fill(buffer);
        System.out.println(buffer);
        fill(System.out);
        System.out.append(" and ").append('c').append("0123", 1, 3).append(null).println();
        step(() -> System.out.append("abc", 2, 1));
        Object[] all = {parts, builder, buffer, System.out, "string"};
        for (Object one : all) System.out.print((one instanceof Appendable) + " ");
        System.out.println();
    }
}
