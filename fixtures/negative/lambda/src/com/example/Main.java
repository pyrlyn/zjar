package com.example;

import java.io.Serializable;

public final class Main {
    interface Action {
        void run();
    }

    public static void main(String[] args) {
        Action action = (Action & Serializable) () -> System.out.println(1);
        action.run();
    }
}
