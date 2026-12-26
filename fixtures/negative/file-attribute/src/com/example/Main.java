package com.example;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class Main {
    public static void main(String[] args) throws IOException {
        System.out.println(Files.getAttribute(Path.of("x"), "size"));
    }
}
