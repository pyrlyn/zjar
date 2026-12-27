package com.example;

public final class Main {
    public static void main(String[] args) {
        Main[] objects = new Main[1];
        System.out.println(objects.equals(objects));
        Object first = objects[0];
        System.out.println(first.equals(objects));
    }
}
