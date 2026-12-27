package com.example;

import java.util.Arrays;

/** An array whose class is known only when the program runs. */
public final class Main {
    public static void main(String[] args) {
        System.out.println(Arrays.copyOf(args, 1, Object[].class).length);
    }
}
