package com.example;

import java.io.PrintStream;

/** What the standard streams do with wrong arguments, before and after they are closed, and the order of two in one file. */
public final class Main {
    private static final PrintStream RESULTS = System.err;

    private Main() {
    }

    /** Its text is null. */
    private static final class Nothing {
        @Override
        public String toString() {
            return null;
        }
    }

    private static void attempt(String what, Runnable action) {
        try {
            action.run();
            RESULTS.println(what);
        } catch (NullPointerException e) {
            RESULTS.println(what + " NullPointerException");
        } catch (RuntimeException e) {
            RESULTS.println(what + " " + e.getClass().getName());
        }
    }

    private static void all(PrintStream to) {
        attempt("object", () -> to.print(new Nothing()));
        attempt("object and line", () -> to.println(new Nothing()));
        attempt("no object", () -> to.print((Object) null));
        attempt("no text", () -> to.print((String) null));
        attempt("no characters", () -> to.print((char[]) null));
        attempt("no characters and line", () -> to.println((char[]) null));
        byte[] bytes = new byte[300];
        for (int i = 0; i < bytes.length; i++) bytes[i] = (byte) ('a' + i % 26);
        int[][] ranges = {{0, 0}, {300, 0}, {301, 0}, {0, 127}, {0, 128}, {0, 129}, {173, 127}, {174, 127}, {172, 128}, {173, 128}, {171, 129}, {172, 129},
            {-1, 5}, {-1, 127}, {-1, 128}, {-1, 200}, {0, 300}, {0, 301}, {1, 299}, {1, 300}, {5, -1}, {-1, -1}, {0, Integer.MAX_VALUE}, {Integer.MAX_VALUE, 1}, {Integer.MAX_VALUE, 200}};
        for (int[] range : ranges) {
            attempt(range[0] + " " + range[1], () -> to.write(bytes, range[0], range[1]));
            attempt(range[0] + " " + range[1] + " no array", () -> to.write(null, range[0], range[1]));
            to.println();
        }
        // The bytes before a wrong call come before what the other stream has next.
        to.write('<');
        attempt("too far", () -> to.write(bytes, 200, 200));
        to.write('(');
        to.flush();
        RESULTS.println("flush");
        to.write(')');
        RESULTS.println(to.checkError());
    }

    public static void main(String[] args) {
        all(System.out);
        System.out.close();
        RESULTS.println(System.out.checkError());
        System.out.write('x');
        RESULTS.println(System.out.checkError());
        all(System.out);
        System.err.println("end");
    }
}
