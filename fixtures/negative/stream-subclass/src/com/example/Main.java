package com.example;

/** The superclass has none of its methods and constructors. */
public final class Main extends java.io.FilterOutputStream {
    private Main() {
        super(System.out);
    }

    @Override
    public void write(int b) {
    }

    public static void main(String[] args) {
        System.out.println(new Main() == null);
    }
}
