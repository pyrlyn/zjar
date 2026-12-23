package com.example;

import java.util.Arrays;

/** There are no streams. */
public final class Main {
    public static void main(String[] args) {
        System.out.println(Arrays.stream(new int[] {1, 2}).sum());
    }
}
