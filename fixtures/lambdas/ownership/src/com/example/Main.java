package com.example;

import java.util.function.IntSupplier;

/** Lambdas that hold the object that holds them: the ownership file says which of the two is weak, or that it ends. */
public final class Main {
    static final class Button {
        private final String name;
        private Runnable onClick = () -> System.out.println("nothing");

        Button(String name) {
            this.name = name;
        }

        void click() {
            onClick.run();
        }
    }

    /** Its button calls it, but does not keep it. */
    static final class Window {
        private final Button button = new Button("ok");
        private Listener listener;
        private int clicks;

        Window() {
            listener = new Listener(this);
            button.onClick = listener::clicked;
        }
    }

    static final class Listener {
        private final Window window;

        Listener(Window window) {
            this.window = window;
        }

        void clicked() {
            window.clicks++;
            System.out.println(window.button.name + " " + window.clicks);
        }
    }

    /** Each one holds the one before. */
    static final class Chain {
        private IntSupplier last = () -> 0;

        void add(int value) {
            IntSupplier before = last;
            last = () -> before.getAsInt() + value;
        }
    }

    /** Runs the one before, and can get another one later. */
    static final class Step {
        private Runnable action = () -> System.out.println("first");

        Step after() {
            Step next = new Step();
            next.action = () -> {
                action.run();
                System.out.println("next");
            };
            return next;
        }
    }

    private Main() {
    }

    public static void main(String[] args) {
        Window window = new Window();
        window.button.click();
        window.button.click();
        Chain chain = new Chain();
        for (int i = 1; i <= 100; i++) {
            chain.add(i);
        }
        System.out.println(chain.last.getAsInt());
        new Step().after().after().action.run();
    }
}
