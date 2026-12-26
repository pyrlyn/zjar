package com.example;

/** javac joins strings that are not constants with invokedynamic. */
public final class Main {
    public static void main(String[] args) {
        System.out.println("arguments: " + args.length);
    }
}
