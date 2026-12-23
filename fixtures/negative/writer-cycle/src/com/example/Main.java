package com.example;

import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.OutputStream;

/** A stream that writes to itself. */
public class Main extends FilterOutputStream {
    Main(OutputStream out) {
        super(out);
    }

    void replace(OutputStream other) {
        out = other;
    }

    public static void main(String[] args) throws IOException {
        Main main = new Main(System.out);
        main.write('x');
        main.replace(main);
    }
}
