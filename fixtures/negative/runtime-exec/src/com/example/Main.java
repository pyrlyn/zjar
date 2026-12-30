package com.example;

/** There are no other processes. */
public final class Main {
    public static void main(String[] args) throws Exception {
        System.out.println(Runtime.getRuntime().exec("true"));
    }
}
