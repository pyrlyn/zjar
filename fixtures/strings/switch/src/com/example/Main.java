package com.example;

/** javac compiles a switch on a string with hashCode and equals. */
public final class Main {
    private Main() {
    }

    static int pick(String s) {
        switch (s) {
            case "a":
                return 1;
            case "":
                return 2;
            // These two have the same hash code.
            case "AaAa":
                return 3;
            case "BBBB":
                return 4;
            case "\u0416":
                return 5;
            default:
                return 6;
        }
    }

    public static void main(String[] args) {
        String[] all = {"a", "", "AaAa", "BBBB", "\u0416", "AaBB", "b", "\0", "Aa"};
        for (String s : all) {
            System.out.println(pick(s));
            System.out.println(pick(s.concat(s)));
            System.out.println(pick("".concat(s)));
        }
        try {
            System.out.println(pick(null));
        } catch (NullPointerException e) {
            System.out.println(e.getMessage());
        }
    }
}
