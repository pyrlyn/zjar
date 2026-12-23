package com.example;

/** `$` stands for a group in a replacement. */
public final class Main {
    public static void main(String[] args) {
        System.out.println("a,b".replaceAll(",", "$0$0"));
    }
}
