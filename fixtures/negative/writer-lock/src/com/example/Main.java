package com.example;

import java.io.StringWriter;

public final class Main extends StringWriter {
    Object find() {
        return lock;
    }

    public static void main(String[] args) {
        System.out.println(new Main().find() != null);
    }
}
