package com.example;

/** A cast to an array type that the array does not have. */
public final class Main {
    static Object pick(int i) {
        return new int[i];
    }

    public static void main(String[] args) {
        System.out.println(((int[]) pick(2)).length);
        System.out.println(((long[][]) pick(3)).length);
    }
}
