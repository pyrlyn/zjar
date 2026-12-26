package com.example;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.StringReader;
import java.math.BigInteger;
import java.nio.CharBuffer;
import java.nio.charset.Charset;
import java.util.Scanner;
import java.util.regex.Pattern;

/** What works in Java, and what zjar refuses only when the program runs. */
public final class Main {
    private interface Call {
        Object get() throws Exception;
    }

    private static void show(String name, Call call) throws Exception {
        try {
            call.get();
            System.out.println(name + " works");
        } catch (UnsupportedOperationException e) {
            System.out.println(name + ": " + e.getMessage());
        }
    }

    public static void main(String[] args) throws Exception {
        show("forName", () -> Charset.forName("KOI8-R"));
        show("isSupported", () -> Charset.isSupported("Big5"));
        show("String", () -> new String(new byte[] {'a'}, "windows-1252"));
        show("getBytes", () -> "a".getBytes("Cp1251"));
        show("InputStreamReader", () -> new InputStreamReader(new ByteArrayInputStream(new byte[0]), "GBK"));
        show("OutputStreamWriter", () -> new OutputStreamWriter(new ByteArrayOutputStream(), "UTF-32"));
        show("grapheme", () -> Pattern.compile("\\X"));
        show("grapheme boundary", () -> Pattern.compile("\\b{g}"));
        show("name of a character", () -> Pattern.compile("\\N{DIGIT ONE}"));
        show("canonical equivalence", () -> Pattern.compile("a", Pattern.CANON_EQ));
    }
}
