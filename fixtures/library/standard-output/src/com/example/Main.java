package com.example;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.PrintStream;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;

/** Other streams in place of the standard ones, writers on them, and what is left after they are closed. */
public final class Main {
    private static final PrintStream FIRST = System.out;

    private Main() {
    }

    /** Writes everything in brackets. */
    private static final class Brackets extends FilterOutputStream {
        Brackets(OutputStream out) {
            super(out);
        }

        @Override
        public void write(byte[] b, int off, int len) throws IOException {
            out.write('[');
            out.write(b, off, len);
            out.write(']');
        }
    }

    /** Counts what is printed with it. */
    private static final class Counting extends PrintStream {
        private int count;

        Counting(PrintStream out) {
            super(out);
        }

        @Override
        public void println(String text) {
            count++;
            super.println(text);
        }
    }

    private static String capture(Runnable action) {
        PrintStream before = System.out;
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        System.setOut(new PrintStream(bytes, false, StandardCharsets.UTF_8));
        try {
            action.run();
            return bytes.toString(StandardCharsets.UTF_8);
        } finally {
            System.setOut(before);
        }
    }

    private static int recursive(int depth) {
        String inner = depth == 0 ? "" : capture(() -> recursive(depth - 1));
        System.out.print(depth + "<" + inner + ">");
        return inner.length();
    }

    public static void main(String[] args) throws IOException {
        System.out.println(capture(() -> {
            System.out.println("captured é");
            System.out.print('x');
        }).replace("\n", "$"));
        System.out.println(capture(() -> recursive(4)));
        try {
            capture(() -> {
                throw new IllegalStateException("inside");
            });
        } catch (IllegalStateException e) {
            System.out.println(e.getMessage() + " " + (System.out == FIRST));
        }

        Counting counting = new Counting(System.out);
        System.setOut(counting);
        System.out.println("one");
        System.out.println("two");
        System.out.println(3);
        System.setOut(FIRST);
        System.out.println(counting.count);

        PrintStream brackets = new PrintStream(new Brackets(System.out), true);
        System.setOut(brackets);
        System.out.println("in brackets");
        System.out.print("no end");
        System.out.println();
        System.out.write(65);
        System.out.flush();
        System.setOut(FIRST);
        System.out.println();

        System.setOut(null);
        boolean gone = System.out == null;
        try {
            System.out.println("nowhere");
        } catch (NullPointerException e) {
            gone &= e.getMessage() != null;
        }
        System.setOut(FIRST);
        System.out.println(gone);

        InputStream input = System.in;
        System.setIn(new ByteArrayInputStream("first\nsecond".getBytes(StandardCharsets.UTF_8)));
        BufferedReader reader = new BufferedReader(new InputStreamReader(System.in));
        System.out.println(reader.readLine() + "," + reader.readLine() + "," + reader.readLine());
        System.setIn(new BufferedInputStream(input, 3));
        System.out.println(System.in.read() + " " + (System.in == input));
        System.setIn(input);
        System.out.println(System.in == input);
        System.setIn(null);
        System.out.println(System.in == null);

        System.out.println(System.out.getClass() + " " + System.err.getClass().getSuperclass());
        System.out.println(System.out.checkError() + " " + System.err.checkError());
        FilterOutputStream plain = System.out;
        plain.write(new byte[] {'p', 'l', 'a', 'i', 'n', '\n'});
        OutputStream plainer = System.out;
        plainer.write('\n');

        // All of these end in the same stream, so the order is that of the flushes.
        PrintWriter late = new PrintWriter(System.out);
        late.println("printed first");
        PrintWriter soon = new PrintWriter(System.out, true);
        soon.println("printed second");
        BufferedWriter buffered = new BufferedWriter(new OutputStreamWriter(System.out, StandardCharsets.UTF_8));
        buffered.write("printed third é");
        buffered.newLine();
        System.out.println("printed last");
        buffered.flush();
        late.flush();
        PrintWriter errors = new PrintWriter(System.err, true);
        errors.println("on standard error");
        System.err.append("appended").append('\n');

        late.println("closes standard output");
        late.close();
        System.out.println("not printed");
        System.err.println(System.out.checkError() + " " + late.checkError());
        soon.println("not printed");
        System.err.println(soon.checkError());
        System.out.close();
        System.setOut(System.err);
        System.out.println("printed again");
        System.err.close();
        System.err.println("not printed");
        // Nobody flushes this.
        new PrintWriter(FIRST).print("lost");
        if (System.err.checkError()) System.exit(3);
    }
}
