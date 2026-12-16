package com.example;

/** javac compiles a switch on a string with hashCode and equals. */
public final class Main {
    private Main() {
    }

    static int pick(String s) {
        switch (s) {
            case "a":
                return 1;
            default:
                return 2;
        }
    }

    public static void main(String[] args) {
        System.out.println(pick("a"));
    }
}
