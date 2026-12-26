package com.example;

/** There are no objects of java.lang.Class. */
public final class Main {
    public static void main(String[] args) {
        System.out.println(new Main().getClass() == null);
    }
}
