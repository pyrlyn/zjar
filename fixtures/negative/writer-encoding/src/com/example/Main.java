package com.example;

import java.io.OutputStreamWriter;

public class Main {
    public static void main(String[] args) {
        System.out.println(new OutputStreamWriter(System.out).getEncoding());
    }
}
