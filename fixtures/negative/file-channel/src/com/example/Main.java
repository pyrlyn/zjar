package com.example;

import java.io.FileInputStream;
import java.io.IOException;

/** The channel of a file has no locks. */
public class Main {
    public static void main(String[] args) throws IOException {
        System.out.println(new FileInputStream("file").getChannel().tryLock());
    }
}
