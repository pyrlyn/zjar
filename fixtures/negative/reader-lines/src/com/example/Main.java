package com.example;

import java.io.BufferedReader;
import java.io.StringReader;

public final class Main {
    public static void main(String[] args) {
        System.out.println(new BufferedReader(new StringReader("a\nb")).lines().count());
    }
}
