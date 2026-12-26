package com.example;

/** What println writes for each kind of character. */
public final class Main {
    public static void main(String[] args) {
        System.out.println("");
        System.out.println("plain \"quoted\" \\ back");
        System.out.println("tab\there\r\nand a line");
        System.out.println("a\0b\u0001\u007f");
        // The first and the last character of each length in UTF-8.
        System.out.println("\u0080\u07ff\u0800\ud7ff\ue000\ufffd\uffff");
        System.out.println("\ud800\udc00 \udbff\udfff \ud83d\ude00");
        System.out.println("h\u00e9llo \u4e16\u754c");
        // Surrogates without the other half.
        System.out.println("\ud800");
        System.out.println("\udc00");
        System.out.println("\ud800\ud800\udc00\udc00");
        System.out.println("\udc00\udc00 \udc00\ud800");
        System.out.println("\ud800x\udc00\ud800");
        System.out.println((String) null);
        System.out.println(1);
    }
}
