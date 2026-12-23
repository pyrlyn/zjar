package com.example;

import java.io.Reader;

public final class Main extends Reader {
    @Override
    public int read(char[] c, int off, int len) {
        synchronized (lock) {
            return -1;
        }
    }

    @Override
    public void close() {
    }

    public static void main(String[] args) {
        System.out.println(new Main().read(new char[1], 0, 1));
    }
}
