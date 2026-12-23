package com.example;

import java.io.IOException;
import java.io.InputStream;

public class Main {
    public static void main(String[] args) throws IOException {
        System.out.println(InputStream.nullInputStream().read());
    }
}
