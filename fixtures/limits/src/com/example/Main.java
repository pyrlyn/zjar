package com.example;

import java.util.regex.Pattern;

/** What works in Java, and what zjar refuses only when the program runs. */
public final class Main {
    private interface Call {
        Object get() throws Exception;
    }

    private static void show(String name, Call call) throws Exception {
        try {
            call.get();
            System.out.println(name + " works");
        } catch (UnsupportedOperationException e) {
            System.out.println(name + ": " + e.getMessage());
        }
    }

    public static void main(String[] args) throws Exception {
        show("grapheme boundary", () -> Pattern.compile("\\b{g}"));
        show("canonical equivalence", () -> Pattern.compile("a", Pattern.CANON_EQ));
    }
}
