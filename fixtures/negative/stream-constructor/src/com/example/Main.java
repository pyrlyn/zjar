package com.example;

import java.io.IOException;
import java.io.PrintStream;

/** There are no files. */
public class Main {
    public static void main(String[] args) throws IOException {
        new PrintStream("file").println(1);
    }
}
