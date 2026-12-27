package com.example;

import java.util.Objects;

/** A method of Objects that is not supported. */
public final class Main {
    public static void main(String[] args) {
        System.out.println(Objects.deepEquals(args, args));
    }
}
