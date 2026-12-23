package com.example;

import java.util.Locale;

/** The locale of the user, where letters can have other cases. */
public final class Main {
    public static void main(String[] args) {
        System.out.println("i".toUpperCase(Locale.getDefault()));
    }
}
