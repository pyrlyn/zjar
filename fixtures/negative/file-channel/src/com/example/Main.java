package com.example;

import java.io.FileInputStream;
import java.io.IOException;

/** A file has a stream, but no channel. */
public class Main {
    public static void main(String[] args) throws IOException {
        System.out.println(new FileInputStream("file").getChannel().size());
    }
}
