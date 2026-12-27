package com.example;

/** Java's CharSequence has a method that zjar does not have. */
public final class Main {
    public static void main(String[] args) {
        CharSequence text = "zjar";
        System.out.println(CharSequence.compare(text, "zjar"));
    }
}
