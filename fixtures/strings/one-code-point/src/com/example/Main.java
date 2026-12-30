package com.example;

/** The only call that checks the index of a character. */
public class Main {
    public static void main(String[] args) {
        String text = "a\uD83D\uDE00";
        System.out.println(text.codePointAt(1));
        try {
            text.codePointAt(3);
        } catch (IndexOutOfBoundsException e) {
            System.out.println(e);
        }
    }
}
