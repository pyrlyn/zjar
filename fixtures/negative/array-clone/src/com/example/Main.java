package com.example;

/** Arrays have the methods of Object. None is compiled. */
public final class Main {
    private Main() {
    }

    public static void main(String[] args) {
        int[] a = {1, 2};
        System.out.println(a.clone()[1]);
    }
}
