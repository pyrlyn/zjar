package com.other;

public interface Meter {
    int ZERO = tell(500);

    int read();

    static int start() {
        return ZERO + 1;
    }

    private static int tell(int n) {
        System.out.println(n);
        return n;
    }
}
