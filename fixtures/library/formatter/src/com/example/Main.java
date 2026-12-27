package com.example;

import java.io.Closeable;
import java.io.Flushable;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.io.PrintWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.Formattable;
import java.util.FormattableFlags;
import java.util.Formatter;
import java.util.FormatterClosedException;
import java.util.IllegalFormatException;
import java.util.Locale;

/** What a formatter calls on what it writes to and on the values, and what is left after an exception. */
public final class Main {
    private Main() {
    }

    /** Prints each call, and fails at one of them. */
    private static class Log implements Appendable {
        private final int fails;
        private int calls;

        Log(int fails) {
            this.fails = fails;
        }

        final void called(String what) throws IOException {
            System.out.print("{" + what + "}");
            if (++calls == fails) {
                throw new IOException("call " + calls);
            }
        }

        @Override
        public Appendable append(CharSequence text) throws IOException {
            called(text == null ? "null!" : text.getClass().getSimpleName() + " " + text);
            return null;
        }

        @Override
        public Appendable append(CharSequence text, int start, int end) throws IOException {
            called(text.getClass().getSimpleName() + " " + text + "," + start + "," + end);
            return this;
        }

        @Override
        public Appendable append(char character) throws IOException {
            called("'" + character + "'");
            return this;
        }
    }

    private static final class Closing extends Log implements Closeable, Flushable {
        Closing(int fails) {
            super(fails);
        }

        @Override
        public void flush() throws IOException {
            called("flush");
        }

        @Override
        public void close() throws IOException {
            called("close");
        }
    }

    /** With a text that can be null. */
    private static final class Named {
        private final String name;

        Named(String name) {
            this.name = name;
        }

        @Override
        public String toString() {
            return name;
        }

        @Override
        public int hashCode() {
            return 255;
        }
    }

    /** Writes itself. */
    private static final class Own implements Formattable {
        @Override
        public void formatTo(Formatter formatter, int flags, int width, int precision) {
            formatter.format("<%s %d %d %s %s%s%s>", formatter.locale(), width, precision, formatter.ioException() != null,
                (flags & FormattableFlags.LEFT_JUSTIFY) != 0, (flags & FormattableFlags.UPPERCASE) != 0, (flags & FormattableFlags.ALTERNATE) != 0);
        }

        @Override
        public String toString() {
            return "own";
        }
    }

    private static final class Failing extends RuntimeException {
        private static final long serialVersionUID = 1;
    }

    private static final class Thrower {
        @Override
        public String toString() {
            throw new Failing();
        }
    }

    private static void show(int fails, String format, Object... values) {
        System.out.print(fails + " " + format + " ");
        Formatter formatter = new Formatter(new Log(fails), Locale.ENGLISH);
        try {
            System.out.print(formatter.format(format, values) == formatter);
            System.out.print(" " + formatter.ioException() + " ");
            formatter.format("more");
            System.out.println(formatter.ioException());
        } catch (IllegalFormatException | NullPointerException | Failing e) {
            System.out.println(e + " " + formatter.ioException());
        }
    }

    private static void calls() {
        Named none = new Named(null);
        Named named = new Named("name");
        show(0, "");
        show(0, "abc");
        show(0, "abc %d def%d", 1, -2);
        show(0, "%5d|%-5d|%05d", 1, 2, 3);
        show(0, "%8.3f|%-9.3f|%09.3f|%3.1e|%a|%9g", 1.5, 1.5, -1.5, 1.5, 1.5, 1.5);
        show(0, "%5s|%-5s|%.1s|%S|%-5S|%2s", "ab", "ab", "ab", "ab", "ab", "abc");
        show(0, "%5c|%-3C|%c|%5b|%-6B|%h|%-6H|", 'a', 'b', 65, true, null, named, named);
        show(0, "%n%%%4%|%-4%|");
        show(0, "%5x|%-6X|%#x|%08x|%#010x|%3o", 1, 2, 3, 4, 5, 6);
        show(0, "%s|%6s|%-6S|%.2s", named, named, named, named);
        show(0, "%s|%5s|%-6d|%.2s|%S|%h|%x", null, null, null, null, null, null, null);
        show(0, "a%s%d", none, "x");
        show(0, "%5s", none);
        show(0, "%-5s|", none);
        show(0, "%S", none);
        show(0, "%.2s", none);
        show(0, "%5.1S", none);
        show(0, "a%5d%s%d", 1, new Thrower(), 2);
        show(0, "%#s", (Object) null);
        show(0, "a%#s", "x");
        show(0, "%s|%S|%#s|%-9s|%12.3s|%#-9.1S", new Own(), new Own(), new Own(), new Own(), new Own(), new Own());
        show(1, "a%s%S", new Own(), 1);
        show(1, "abc%dxyz", 1);
        show(2, "abc%dxyz", 1);
        show(1, "%5d|%s", 1, 2);
        show(3, "%5d|%s", 1, 2);
        show(2, "%d%q", 1);
        show(1, "%d%s", 1);
        show(1, "%d%d", 1, "x");
    }

    private static void states(Formatter formatter) {
        for (int i = 0; i < 7; i++) {
            try {
                switch (i) {
                    case 0 -> System.out.print(formatter.toString().length());
                    case 1 -> System.out.print(formatter.out() == null);
                    case 2 -> formatter.flush();
                    case 3 -> formatter.format("x");
                    case 4 -> System.out.print(formatter.ioException());
                    case 5 -> System.out.print(formatter.locale());
                    default -> formatter.close();
                }
                System.out.print(" ");
            } catch (FormatterClosedException e) {
                System.out.print(i + " " + e + " ");
            }
        }
        System.out.println();
    }

    private static void formatters() {
        Formatter formatter = new Formatter(Locale.US);
        System.out.println(formatter.format("%d", 1).format(Locale.ROOT, "%s", 2) + " " + formatter.out().getClass());
        states(formatter);
        states(formatter);
        System.out.println(new Formatter((Appendable) null).out().getClass() + " " + new Formatter((Locale) null).locale() + " " + new Formatter(Locale.UK).locale() + " " + new Formatter(null, Locale.US).format("%s", 1) + new Formatter().format("%d", 2));
        StringBuilder text = new StringBuilder("text ");
        System.out.println((new Formatter(text).format("%s", 1).out() == text) + " " + text);
        for (int fails = 0; fails < 4; fails++) {
            Formatter closing = new Formatter(new Closing(fails));
            closing.format("a").flush();
            System.out.print(closing.ioException() + " ");
            closing.close();
            closing.close();
            System.out.println(closing.ioException());
        }
        Formatter plain = new Formatter(new Log(0));
        plain.flush();
        plain.close();
        try {
            System.out.println(new Formatter((PrintStream) null));
        } catch (NullPointerException e) {
            System.out.println(e.getMessage());
        }
        for (int i = 0; i < 3; i++) {
            try {
                System.out.println(i == 0 ? formatter.format((String) null) : i == 1 ? new Formatter().format((String) null) : new Formatter().format(Locale.US, null, 1));
            } catch (NullPointerException | FormatterClosedException e) {
                System.out.println(e);
            }
        }
        try (Formatter last = new Formatter(new Stream(), StandardCharsets.UTF_16BE, Locale.US)) {
            last.format("%s", "\u00e9");
        }
        try (Formatter last = new Formatter(new Stream())) {
            last.format("%s", "\u00e9").flush();
        }
        System.out.println();
    }

    /** Prints what it gets. */
    private static final class Stream extends OutputStream {
        @Override
        public void write(int b) {
            System.out.print("(" + b + ")");
        }

        @Override
        public void write(byte[] b, int off, int len) {
            System.out.print("(");
            for (int i = 0; i < len; i++) {
                System.out.print((i == 0 ? "" : " ") + b[off + i]);
            }
            System.out.print(")");
        }

        @Override
        public void flush() {
            System.out.print("(flush)");
        }

        @Override
        public void close() {
            System.out.print("(close)");
        }
    }

    private static final class Printing extends PrintStream {
        Printing() {
            super(new Stream());
        }

        @Override
        public void print(String text) {
            System.out.print("<" + text + ">");
            super.print(text);
        }

        @Override
        public PrintStream append(CharSequence text) {
            System.out.print("<<" + text + ">>");
            return super.append(text);
        }

        @Override
        public PrintStream format(String format, Object... values) {
            System.out.print("F");
            return super.format(format, values);
        }
    }

    /** A writer with a flush that can fail. */
    private static final class Written extends Writer {
        private final boolean fails;

        Written(boolean fails) {
            this.fails = fails;
        }

        @Override
        public void write(char[] text, int off, int len) {
            System.out.print("(" + new String(text, off, len) + ")");
        }

        @Override
        public void flush() throws IOException {
            System.out.print("(flush)");
            if (fails) {
                throw new IOException();
            }
        }

        @Override
        public void close() {
            System.out.print("(close)");
        }
    }

    private static void wrong(PrintStream stream, String format, Object... values) {
        try {
            stream.printf(format, values);
            System.out.println("done");
        } catch (IllegalFormatException e) {
            System.out.println(e);
        }
    }

    private static void streams() {
        PrintStream stream = new PrintStream(new Stream(), true);
        System.out.println(stream.printf("a%5d%s|%n", 1, "xy") == stream);
        stream.format("%c", 'c').printf(Locale.US, "z%x", 255).format((Locale) null, "%,d", 1000);
        System.out.println();
        new Printing().printf("a%5d%s|%n", 1, "xy").printf(Locale.US, "%d", 2);
        System.out.println();
        for (boolean flushes : new boolean[] {false, true}) {
            PrintWriter writer = new PrintWriter(new Written(flushes), flushes);
            System.out.println(writer.printf("a%5d%s|%n", 1, "xy") == writer);
            writer.format("b").printf(Locale.US, "%s", 1).format(Locale.US, "%s", 2);
            try {
                writer.printf("%d %d", 1, "x");
            } catch (IllegalFormatException e) {
                System.out.println(e);
            }
            System.out.println(writer.checkError());
            writer.close();
            System.out.println(writer.printf("%q") == writer);
            System.out.println(writer.checkError());
        }
        wrong(stream, "ok %d %q", 1);
        wrong(stream, "ok %d %d", 1, "x");
        wrong(stream, "next %d", 2);
        Formatter formatter = new Formatter(stream);
        formatter.format("x").close();
        System.out.println(formatter.ioException());
        wrong(stream, "lost %q", new Thrower());
        System.out.println(stream.checkError());
    }

    public static void main(String[] args) {
        calls();
        formatters();
        streams();
        Object[] values = {1, "two", 3.0};
        PrintWriter writer = new PrintWriter(System.out);
        writer.printf(Locale.US, "%d %s %.1f%n", values).flush();
        PrintStream out = System.out;
        System.out.close();
        System.out.printf("%q", values);
        System.err.printf("%s %s%n", out.checkError(), "closed");
    }
}
