package com.example;

/** The report of an exception that nothing catches would go to it. */
public class Main {
    public static void main(String[] args) {
        System.setErr(System.out);
    }
}
