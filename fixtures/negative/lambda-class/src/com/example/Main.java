package com.example;

public final class Main {
    abstract static class Task {
        abstract void run();
    }

    static void show() {
        System.out.println("shown");
    }

    public static void main(String[] args) {
        Cases.show().run();
    }
}
