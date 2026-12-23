package com.example;

import java.util.Arrays;

/** Only arrays of primitive types can be compared. */
public final class Main {
    public static void main(String[] args) {
        System.out.println(Arrays.compare(args, new String[] {"a"}));
    }
}
