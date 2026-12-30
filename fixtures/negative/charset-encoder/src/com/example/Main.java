package com.example;

import java.nio.charset.StandardCharsets;

public final class Main {
    public static void main(String[] args) {
        System.out.println(StandardCharsets.UTF_8.newEncoder().reset());
    }
}
