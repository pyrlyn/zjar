package com.example;

import java.io.PrintStream;

public class Main {
    static PrintStream log = System.err;

    final PrintStream to;

    Main(PrintStream to) {
        this.to = to;
    }

    void say(String text) {
        to.print("[");
        to.print(text);
        to.println(']');
    }

    static PrintStream pick(boolean error) {
        return error ? System.err : System.out;
    }

    static void all(PrintStream to) {
        to.println(1);
        to.println(2L);
        to.println(1.5f);
        to.println(-0.0);
        to.println('c');
        to.println(true);
        to.println("\u00e9\u0416\u20ac\ud83d\ude00");
        to.println((String) null);
        to.println();
        to.print(1);
        to.print(2L);
        to.print(1e10f);
        to.print(1e-5);
        to.print('d');
        to.print(false);
        to.print("text");
        to.print((String) null);
        to.println();
        to.flush();
    }

    public static void main(String[] args) {
        PrintStream out = System.out;
        out.println("a variable");
        log.println("a field");
        PrintStream[] both = {System.out, System.err, null};
        for (int i = 0; i < 2; i++) all(both[i]);
        for (int i = 0; i < 4; i++) new Main(pick(i % 2 == 1)).say("line " + i);
        out.println(out == System.out);
        out.println(System.out == System.err);
        Object object = System.err;
        out.println(object instanceof PrintStream);
        ((PrintStream) object).println("a cast");
        // Each stream waits for the other half of a character by itself.
        System.out.print('\ud83d');
        System.err.print('\ud83d');
        System.out.print('\ude00');
        System.err.println('!');
        System.out.println();
        try {
            both[2].println(5);
        } catch (NullPointerException e) {
            out.println(e.getMessage());
        }
        try {
            new Main(null).say("nothing");
        } catch (NullPointerException e) {
            out.println(e.getMessage());
        }
        if (System.out.checkError() && System.err.checkError()) System.exit(3);
    }
}
