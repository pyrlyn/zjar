package com.example;

/** One instruction makes an array of arrays of a class that is not in the JAR. */
public final class Main {
    private Main() {
    }

    static int size(int n) {
        ModuleLayer[][] a = new ModuleLayer[n][2];
        return a.length;
    }

    public static void main(String[] args) {
        System.out.println(size(3));
    }
}
