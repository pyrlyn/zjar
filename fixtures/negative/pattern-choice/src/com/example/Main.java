package com.example;

/** One of two constants. The one right before the call is not the only one. */
public final class Main {
    public static void main(String[] args) {
        System.out.println("a,b".split(args.length == 0 ? "(,)" : ",").length);
    }
}
