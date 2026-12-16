package com.example.lib;

public class Open {
    public static int shared(int x) {
        return x - 1;
    }

    protected static int guarded(int x) {
        return -x;
    }
}
