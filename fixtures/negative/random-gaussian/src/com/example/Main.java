package com.example;

import java.util.random.RandomGenerator;

/** `RandomGenerator` makes these in another way than `Random`. */
public final class Main {
    public static void main(String[] args) {
        RandomGenerator numbers = () -> 5;
        System.out.println(numbers.nextGaussian());
    }
}
