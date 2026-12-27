package com.example;

import java.io.IOException;
import java.util.Formatter;

/** A formatter that writes to a file. */
public class Main {
    public static void main(String[] args) throws IOException {
        new Formatter("out.txt").format("%d", 1).close();
    }
}
