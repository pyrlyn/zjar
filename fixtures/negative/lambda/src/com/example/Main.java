package com.example;

public final class Main {
    interface Action {
        void run();
    }

    public static void main(String[] args) {
        Action action = () -> System.out.println(1);
        action.run();
    }
}
