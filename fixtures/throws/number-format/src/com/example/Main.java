package com.example;

/** A string that is not a number. */
public final class Main {
    public static void main(String[] args) {
        System.out.println(Integer.parseInt("12"));
        System.out.println(Integer.parseInt("1two"));
    }
}
