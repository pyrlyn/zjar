package com.example;

/** The superclass has none of its methods and constructors. */
public final class Main extends java.io.OutputStream {
    private Main() {
    }

    @Override
    public void write(int b) {
    }

    public static void main(String[] args) {
        System.out.println(new Main() == null);
    }
}
