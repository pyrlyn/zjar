package com.example;

public final class Main {
    public static void main(String[] args) {
        System.out.println(Main.class.getResource("text.txt") == null);
    }
}
