package com.example;

import java.util.function.Function;

/** What the library makes from two functions holds both of them. The second one holds nothing. */
public final class Main implements Function<Integer, Integer> {
    private Function<Integer, Integer> next;

    @Override
    public Integer apply(Integer value) {
        return value + 1;
    }

    public static void main(String[] args) {
        Main main = new Main();
        main.next = main.andThen(Function.identity());
        System.out.println(main.next.apply(1));
    }
}
