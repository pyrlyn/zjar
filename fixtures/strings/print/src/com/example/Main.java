package com.example;

public class Main {
    public static void main(String[] args) {
        System.out.println();
        System.out.println('x');
        System.out.println('\u0416');
        System.out.println(true);
        System.out.println(false);
        System.out.print(1);
        System.out.print('\t');
        System.out.print(-2L);
        System.out.print(' ');
        System.out.print(1.5f);
        System.out.print("");
        System.out.print(-0.0);
        System.out.print(true);
        System.out.print((String) null);
        System.out.print("text\nmore");
        System.out.println();
        // One character in two calls.
        System.out.print('\ud83d');
        System.out.print('\ude00');
        System.out.print("a\ud83d");
        System.out.print("");
        // A string that is made in between has no part of it.
        System.out.print((String.valueOf(1) + args.length).length());
        System.out.print("\ud83d");
        System.out.println("\ude00");
        // Half a character, with something else behind it.
        System.out.print('\ud83d');
        System.out.print('\ud83d');
        System.out.print('\ude00');
        System.out.print('\ude00');
        System.out.print('\ud83d');
        System.out.println();
        System.out.println('\ud83d');
        System.out.println('\ude00');
        System.out.print("the end");
        // Java never writes this one.
        System.out.print('\ud83d');
    }
}
