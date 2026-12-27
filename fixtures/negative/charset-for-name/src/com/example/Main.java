package com.example;

import java.nio.charset.Charset;

/** Java knows many charsets by name, and zjar only six by their constants. */
public final class Main {
    public static void main(String[] args) {
        System.out.println(Charset.forName("KOI8-R"));
    }
}
