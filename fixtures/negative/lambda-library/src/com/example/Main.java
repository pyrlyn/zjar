package com.example;

import java.util.function.Function;

public final class Main {
    public static void main(String[] args) {
        Function<Integer, String> name = Character::getName;
        System.out.println(name.apply(65));
    }
}
