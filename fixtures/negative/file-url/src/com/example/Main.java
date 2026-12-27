package com.example;

import java.io.File;
import java.io.IOException;

public final class Main {
    @SuppressWarnings("deprecation")
    public static void main(String[] args) throws IOException {
        System.out.println(new File("x").toURL());
    }
}
