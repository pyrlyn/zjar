package com.example;

import java.io.ByteArrayInputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;

/** A stream that reads itself. */
public class Main extends FilterInputStream {
    Main(InputStream in) {
        super(in);
    }

    void replace(InputStream other) {
        in = other;
    }

    public static void main(String[] args) throws IOException {
        Main main = new Main(new ByteArrayInputStream(new byte[1]));
        System.out.println(main.read());
        main.replace(main);
    }
}
