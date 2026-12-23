package com.example;

import java.io.BufferedOutputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.io.Writer;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

final class PrintWriters {
    private PrintWriters() {
    }

    /** Tells which of its methods call others. */
    private static final class Loud extends PrintWriter {
        Loud(Writer out, boolean flushes) {
            super(out, flushes);
        }

        @Override
        public void write(int c) {
            System.out.print("write(" + c + ") ");
            super.write(c);
        }

        @Override
        public void write(char[] c) {
            System.out.print("write[] ");
            super.write(c);
        }

        @Override
        public void write(char[] c, int off, int len) {
            System.out.print("write[" + c.length + "," + off + "," + len + "] ");
            super.write(c, off, len);
        }

        @Override
        public void write(String s) {
            System.out.print("write ");
            super.write(s);
        }

        @Override
        public void write(String s, int off, int len) {
            System.out.print("write(" + s.length() + "," + off + "," + len + ") ");
            super.write(s, off, len);
        }

        @Override
        public void print(String s) {
            System.out.print("print(" + s + ") ");
            super.print(s);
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

    private static final Object NAMELESS = new Object() {
        @Override
        public String toString() {
            return null;
        }
    };

    private static void prints(String title, PrintWriter out) {
        Main.title(title);
        Main.call("string", () -> out.print("a\n"));
        Main.call("char", () -> out.print('a'));
        Main.call("int", () -> out.print(-1));
        Main.call("long", () -> out.print(1L << 40));
        Main.call("float", () -> out.print(1.5f));
        Main.call("double", () -> out.print(1e100));
        Main.call("boolean", () -> out.print(true));
        Main.call("array", () -> out.print(new char[] {'p', 'q'}));
        Main.call("object", () -> out.print((Object) "o"));
        Main.call("null", () -> out.print((String) null));
        Main.call("null", () -> out.print((Object) null));
        Main.call("null array", () -> out.print((char[]) null));
        Main.call("nameless", () -> out.print(NAMELESS));
        Main.call("line", () -> out.println());
        Main.call("string line", () -> out.println("a"));
        Main.call("char line", () -> out.println('a'));
        Main.call("int line", () -> out.println(-1));
        Main.call("long line", () -> out.println(1L << 40));
        Main.call("float line", () -> out.println(1.5f));
        Main.call("double line", () -> out.println(1e100));
        Main.call("boolean line", () -> out.println(false));
        Main.call("array line", () -> out.println(new char[] {'p', 'q'}));
        Main.call("object line", () -> out.println((Object) "o"));
        Main.call("null line", () -> out.println((String) null));
        Main.call("null line", () -> out.println((Object) null));
        Main.call("null array line", () -> out.println((char[]) null));
        Main.call("nameless line", () -> out.println(NAMELESS));
        Main.see("check", out::checkError);
        Main.call("close", out::close);
        Main.see("check", out::checkError);
        Main.call("again", out::close);
        Main.call("after", () -> out.println("z"));
        Main.see("check", out::checkError);
    }

    static void run() {
        Writers.all("PrintWriter", new PrintWriter(new WriterLog("")));
        Writers.all("PrintWriter of bytes", new PrintWriter(new Log("")));
        prints("prints", new PrintWriter(new WriterLog("")));
        prints("prints and flushes", new PrintWriter(new WriterLog(""), true));
        prints("prints to bytes", new PrintWriter(new Log("")));
        prints("prints to bytes and flushes", new PrintWriter(new Log(""), true));
        prints("prints UTF-16", new PrintWriter(new Log(""), true, StandardCharsets.UTF_16LE));
        for (String fails : new String[] {"w", "f", "c", "fc", "wfc"}) {
            Writers.all("PrintWriter without " + fails, new PrintWriter(new WriterLog(fails)));
            prints("prints without " + fails, new PrintWriter(new WriterLog(fails), true));
        }
        for (boolean flushes : new boolean[] {false, true}) {
            Loud loud = new Loud(new WriterLog(""), flushes);
            Main.see("marked", loud::marked);
            Main.see("out", loud::hasOut);
            prints("loud " + flushes, loud);
            Main.see("out", loud::hasOut);
        }
        Main.title("errors below");
        Main.see("writer", () -> {
            PrintWriter below = new PrintWriter(new WriterLog("w"));
            PrintWriter out = new PrintWriter(below);
            out.print("x");
            return out.checkError() + " " + below.checkError();
        });
        Main.see("stream", () -> {
            PrintStream below = new PrintStream(new Log("w"));
            PrintWriter out = new PrintWriter(below);
            out.print("x");
            return out.checkError() + " " + below.checkError();
        });
        Main.see("stream in another", () -> {
            PrintStream below = new PrintStream(new Log("w"));
            PrintWriter out = new PrintWriter(new BufferedOutputStream(below));
            out.print("x");
            return out.checkError() + " " + below.checkError();
        });
        Main.title("constructors");
        Main.see("null", () -> new PrintWriter((Writer) null));
        Main.see("null", () -> new PrintWriter((OutputStream) null));
        Main.see("no charset", () -> new PrintWriter(new Log(""), true, (Charset) null));
        Main.see("null", () -> new PrintWriter((OutputStream) null, true, (Charset) null));
        Main.see("result", () -> {
            StringWriter text = new StringWriter();
            PrintWriter out = new PrintWriter(text);
            out.append("a").append('b').append("cde", 1, 2).println(1);
            return text;
        });
    }
}
