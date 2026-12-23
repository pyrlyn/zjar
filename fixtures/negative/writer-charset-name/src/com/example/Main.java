package com.example;

import java.io.IOException;
import java.io.OutputStreamWriter;

public class Main {
    public static void main(String[] args) throws IOException {
        new OutputStreamWriter(System.out, "UTF-8").flush();
    }
}
