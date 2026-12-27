package com.example;

import java.io.UnsupportedEncodingException;

/** Java knows many charsets by name, and zjar only six by their constants. */
public final class Main {
    public static void main(String[] args) throws UnsupportedEncodingException {
        System.out.println(new String(new byte[] {'a'}, "windows-1252"));
    }
}
