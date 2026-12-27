package com.example;

import java.util.Objects;

/** The Object[] with the arguments could hold itself, and no ownership file says that it does not. */
public final class Main {
    public static void main(String[] args) {
        System.out.println(Objects.hash("a", "b"));
    }
}
