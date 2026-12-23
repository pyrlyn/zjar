package com.example;

public final class Main {
    private Runnable action;

    public static void main(String[] args) {
        Main main = new Main();
        main.action = () -> System.out.println(main);
        main.action.run();
    }
}
