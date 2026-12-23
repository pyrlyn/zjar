package com.example;

import java.util.function.IntBinaryOperator;
import java.util.function.Supplier;

/** Java 8: lambdas and interface methods with code. */
public class Main {
    interface Named {
        String name();

        default String greeting() {
            return "hello " + name();
        }

        static Named of(String name) {
            return () -> name;
        }
    }

    static class Loud implements Named {
        private String name = "loud";

        @Override
        public String name() {
            return name;
        }

        @Override
        public String greeting() {
            return Named.super.greeting() + "!";
        }
    }

    private static int apply(IntBinaryOperator operator) {
        return operator.applyAsInt(6, 7);
    }

    public static void main(String[] args) {
        System.out.println(Named.of("zjar").greeting());
        Loud loud = new Loud();
        System.out.println(loud.greeting());
        loud.name = "quiet";
        Supplier<String> later = loud::greeting;
        System.out.println(later.get());
        System.out.println(apply((a, b) -> a * b) + " " + apply(Math::max) + " " + apply(Integer::sum));
        char c = 'x';
        System.out.println("" + c + 1 + 2L + 3.5f + 4.25 + true + null + new int[0].length);
        try {
            System.out.println(((Named) null).greeting());
        } catch (NullPointerException e) {
            System.out.println(e.getMessage());
        }
    }
}
