package com.example;

import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

final class PrintStreams {
    private static final byte[] ABC = {'a', 'b', 'c'};
    private static final Object NAMELESS = new Object() {
        @Override
        public String toString() {
            return null;
        }
    };

    private PrintStreams() {
    }

    /** Tells which of its methods call others. */
    private static final class Loud extends PrintStream {
        Loud(OutputStream out, boolean flushes) {
            super(out, flushes);
        }

        @Override
        public void write(int b) {
            System.out.print("write(" + b + ") ");
            super.write(b);
        }

        @Override
        public void write(byte[] b, int off, int len) {
            System.out.print("write[" + (b == null ? -1 : b.length) + "," + off + "," + len + "] ");
            super.write(b, off, len);
        }

        @Override
        public void print(String s) {
            System.out.print("print(" + s + ") ");
            super.print(s);
        }

        @Override
        public void print(char c) {
            System.out.print("print'" + (int) c + "' ");
            super.print(c);
        }

        @Override
        public void print(int i) {
            System.out.print("print#" + i + " ");
            super.print(i);
        }

        @Override
        public void print(char[] c) {
            System.out.print("print[] ");
            super.print(c);
        }

        @Override
        public void println() {
            System.out.print("println ");
            super.println();
        }

        @Override
        public void flush() {
            System.out.print("flush ");
            super.flush();
        }

        @Override
        public void close() {
            System.out.print("close ");
            super.close();
        }

        boolean marked() {
            setError();
            boolean result = checkError();
            clearError();
            return result;
        }

        boolean hasOut() {
            return out != null;
        }
    }

    private static void all(String title, PrintStream out) {
        Main.title(title);
        Main.call("string", () -> out.print("héllo"));
        Main.call("lines", () -> out.print("a\nb"));
        Main.call("ends of lines", () -> out.print("\n\n"));
        Main.call("empty", () -> out.print(""));
        Main.call("char", () -> out.print('x'));
        Main.call("end of a line", () -> out.print('\n'));
        Main.call("array", () -> out.print(new char[] {'\n', 'a', '\n'}));
        Main.call("empty array", () -> out.print(new char[0]));
        Main.call("int", () -> out.print(42));
        Main.call("long", () -> out.print(-1L << 40));
        Main.call("float", () -> out.print(1.5f));
        Main.call("double", () -> out.print(1e-100));
        Main.call("boolean", () -> out.print(true));
        Main.call("object", () -> out.print((Object) "o"));
        Main.call("null", () -> out.print((String) null));
        Main.call("null", () -> out.print((Object) null));
        Main.call("null array", () -> out.print((char[]) null));
        Main.call("nameless", () -> out.print(NAMELESS));
        Main.call("first half", () -> out.print('\ud83d'));
        Main.call("second half", () -> out.print('\ude00'));
        Main.call("line", () -> out.println());
        Main.call("empty line", () -> out.println(""));
        Main.call("string line", () -> out.println("line"));
        Main.call("char line", () -> out.println('c'));
        Main.call("int line", () -> out.println(5));
        Main.call("long line", () -> out.println(5L));
        Main.call("float line", () -> out.println(1.5f));
        Main.call("double line", () -> out.println(1.5));
        Main.call("boolean line", () -> out.println(false));
        Main.call("array line", () -> out.println(new char[] {'a', '\n', 'b'}));
        Main.call("object line", () -> out.println((Object) "o"));
        Main.call("null line", () -> out.println((String) null));
        Main.call("null line", () -> out.println((Object) null));
        Main.call("null array line", () -> out.println((char[]) null));
        Main.call("nameless line", () -> out.println(NAMELESS));
        for (int size : new int[] {8191, 8192, 20000}) {
            Main.call("string of " + size, () -> out.print("x".repeat(size)));
            Main.call("array of " + size, () -> out.println("y".repeat(size).toCharArray()));
        }
        Main.call("byte", () -> out.write('a'));
        Main.call("end of a line", () -> out.write('\n'));
        Main.call("300", () -> out.write(300));
        Main.call("266", () -> out.write(266));
        Main.call("bytes", () -> out.write(ABC));
        Main.call("writeBytes", () -> out.writeBytes(ABC));
        Main.call("part", () -> out.write(ABC, 1, 2));
        Main.call("nothing", () -> out.write(ABC, 1, 0));
        Main.call("too long", () -> out.write(ABC, 1, 3));
        Main.call("null part", () -> out.write(null, 1, 3));
        Main.call("null", () -> out.write((byte[]) null));
        Main.call("null", () -> out.writeBytes(null));
        Main.see("append", () -> out.append("abc", 1, 2).append('c').append("d").append(null).append(null, 1, 2) == out);
        Main.call("flush", out::flush);
        Main.see("check", out::checkError);
        Main.call("half at the end", () -> out.print("e\ud83d"));
        Main.call("close", out::close);
        Main.see("check", out::checkError);
        Main.call("again", out::close);
        Main.call("after", () -> out.print("z"));
        Main.see("check", out::checkError);
        Main.call("after", () -> out.print((char[]) null));
        Main.call("after", () -> out.print(NAMELESS));
        Main.call("after", () -> out.write(1));
        Main.call("after", () -> out.write(null, 1, 1));
        Main.call("after", out::flush);
    }

    private static boolean failed(PrintStream out, Main.Statement statement) throws Exception {
        statement.run();
        return out.checkError();
    }

    static void run() {
        all("PrintStream", new PrintStream(new Log("")));
        all("PrintStream that flushes", new PrintStream(new Log(""), true));
        all("PrintStream of ISO-8859-1", new PrintStream(new Log(""), true, StandardCharsets.ISO_8859_1));
        all("PrintStream of UTF-16", new PrintStream(new Log(""), false, StandardCharsets.UTF_16));
        for (String fails : new String[] {"w", "f", "c", "fc"}) all("PrintStream without " + fails, new PrintStream(new Log(fails), true));
        for (boolean flushes : new boolean[] {false, true}) {
            Loud loud = new Loud(new Log(""), flushes);
            Main.see("marked", loud::marked);
            Main.see("out", loud::hasOut);
            all("loud " + flushes, loud);
            Main.see("out", loud::hasOut);
        }
        Main.title("errors");
        for (String fails : new String[] {"", "w", "f", "c"}) {
            PrintStream one = new PrintStream(new Log(fails));
            Main.see("print", () -> failed(one, () -> one.print("x")));
            PrintStream two = new PrintStream(new Log(fails));
            Main.see("write", () -> failed(two, () -> two.write(1)));
            PrintStream three = new PrintStream(new Log(fails));
            Main.see("bytes", () -> failed(three, () -> three.write(ABC)));
            PrintStream four = new PrintStream(new Log(fails), true);
            Main.see("line", () -> failed(four, () -> four.println()));
            PrintStream five = new PrintStream(new Log(fails));
            Main.see("close", () -> failed(five, five::close));
            Main.see("after", () -> failed(five, () -> five.write(1)));
        }
        Main.see("below", () -> {
            PrintStream below = new PrintStream(new Log("w"));
            PrintStream out = new PrintStream(below);
            out.print("x");
            return out.checkError() + " " + below.checkError();
        });
        Main.see("further below", () -> {
            PrintStream below = new PrintStream(new Log("w"));
            PrintStream out = new PrintStream(new BufferedOutputStream(below));
            out.print("x");
            return out.checkError() + " " + below.checkError();
        });
        // The characters stay in a buffer if the stream throws something else.
        for (int times = 1; times < 4; times++) {
            Main.title("fails " + times);
            PrintStream out = new PrintStream(new Log("wfc", false, times), true);
            Main.call("line", () -> out.print("héllo\n"));
            Main.call("string", () -> out.print("ab"));
            Main.call("line", () -> out.println("cdefghijklm"));
            Main.call("array", () -> out.print(new char[] {'o', 'p', '€'}));
            Main.see("close", () -> failed(out, out::close));
            Main.see("again", () -> failed(out, out::close));
        }
        PrintStream out = new PrintStream(new Log("w", false, 1));
        Main.call("long", () -> out.print("1".repeat(9000)));
        Main.call("more", () -> out.print("2"));
        Main.call("more", () -> out.print("3"));
        Main.title("constructors");
        Main.see("null", () -> new PrintStream((OutputStream) null));
        Main.see("null", () -> new PrintStream((OutputStream) null, true));
        Main.see("null", () -> new PrintStream((OutputStream) null, true, (Charset) null));
        Main.see("no charset", () -> new PrintStream(new Log(""), true, (Charset) null));
        // One that prints to itself while it writes.
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        PrintStream self = new PrintStream(bytes) {
            private int depth;

            @Override
            public void write(byte[] b, int off, int len) {
                super.write(b, off, len);
                if (depth++ < 3) print("<" + depth + ">");
            }
        };
        self.print("self");
        self.print("again");
        System.out.println(bytes + " " + self.checkError());
        try (PrintStream closed = new PrintStream(new Log("c"))) {
            closed.print("in try");
            throw new IOException("in try");
        } catch (IOException e) {
            System.out.println(e.getMessage() + e.getSuppressed().length);
        }
    }
}
