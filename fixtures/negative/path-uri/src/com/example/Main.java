package com.example;

import java.nio.file.Path;

public final class Main {
    public static void main(String[] args) {
        System.out.println(Path.of("x").toUri());
    }
}
