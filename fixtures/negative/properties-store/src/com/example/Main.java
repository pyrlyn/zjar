package com.example;

import java.io.IOException;
import java.util.Properties;

/** The file would begin with the date. */
public class Main {
    public static void main(String[] args) throws IOException {
        new Properties().store(System.out, null);
    }
}
