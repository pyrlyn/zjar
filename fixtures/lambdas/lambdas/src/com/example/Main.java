package com.example;

import java.util.concurrent.Callable;
import java.util.function.Function;
import java.util.function.IntBinaryOperator;
import java.util.function.IntFunction;
import java.util.function.Supplier;

/** Lambdas: what they capture, when they run and what their objects are. */
public final class Main {
    interface Named {
        String name();

        default String greeting() {
            return "hello " + name();
        }
    }

    interface Many {
        double mix(byte b, short s, char c, int i, long l, float f, double d, boolean z, String t, int[] a);
    }

    interface Marker {
    }

    interface Copy<T> {
        T copy(T value);
    }

    /** Has a bridge for the method of `Copy`. */
    interface TextCopy extends Copy<String> {
        String copy(String value);
    }

    interface Thrower<E extends Exception> {
        void run() throws E;
    }

    static final class Counter {
        private int count;
        private final String name;

        Counter(String name) {
            this.name = name;
        }

        Runnable adder(int by) {
            return () -> count += by;
        }

        Supplier<String> text() {
            return () -> name + "=" + count;
        }
    }

    static class Base {
        String who() {
            return "base";
        }
    }

    static final class Derived extends Base {
        @Override
        String who() {
            return "derived";
        }

        Supplier<String> above() {
            return () -> super.who() + "<" + who();
        }
    }

    interface WithPrivate {
        int base();

        default IntFunction<Integer> plus() {
            return x -> x + twice();
        }

        private int twice() {
            return 2 * base();
        }
    }

    /** Making an object starts an interface that has default methods, and no other one. */
    interface Loud {
        int VALUE = say("Loud");

        int run(int value);

        default int twice(int value) {
            return run(run(value));
        }
    }

    interface Quiet {
        int VALUE = say("Quiet");

        int run(int value);
    }

    private static int calls;

    private Main() {
    }

    static int say(String name) {
        System.out.println(name + " starts");
        return name.length();
    }

    static int next() {
        return ++calls;
    }

    static Function<Integer, Function<Integer, Integer>> curried() {
        return a -> b -> a * 10 + b;
    }

    static Runnable same() {
        return () -> { };
    }

    static Runnable fresh(int value) {
        return () -> next();
    }

    static Runnable capturing(int value) {
        return () -> calls += value;
    }

    static <E extends Exception> void attempt(Thrower<E> thrower) {
        try {
            thrower.run();
            System.out.println("no exception");
        } catch (Exception e) {
            System.out.println(e);
        }
    }

    public static void main(String[] args) throws Exception {
        Runnable hello = () -> System.out.println("run");
        hello.run();
        Named named = () -> "zjar";
        System.out.println(named.greeting());

        // Everything that a lambda can capture, and all its types as arguments.
        byte b = -1;
        short s = -2;
        char c = 'c';
        int i = 4;
        long l = 5L << 40;
        float f = 0.5f;
        double d = 0.25;
        boolean z = true;
        String t = "text";
        int[] a = {7, 8};
        Supplier<String> all = () -> b + "," + s + "," + c + "," + i + "," + l + "," + f + "," + d + "," + z + "," + t + "," + a[1];
        a[1] = 9;
        System.out.println(all.get());
        Many many = (b1, s1, c1, i1, l1, f1, d1, z1, t1, a1) -> b1 + s1 + c1 + i1 + l1 + f1 + d1 + (z1 ? 1 : 0) + t1.length() + a1[0] + i;
        System.out.println(many.mix(b, s, c, i, l, f, d, z, t, a));

        // Fields of the object around it are read when it runs.
        Counter counter = new Counter("n");
        Supplier<String> text = counter.text();
        Runnable adder = counter.adder(3);
        adder.run();
        adder.run();
        System.out.println(text.get());
        System.out.println(new Derived().above().get());
        System.out.println(((WithPrivate) () -> 21).plus().apply(5));

        System.out.println(curried().apply(4).apply(2));
        IntBinaryOperator gcd = (x, y) -> {
            while (y != 0) {
                int rest = x % y;
                x = y;
                y = rest;
            }
            return x;
        };
        System.out.println(gcd.applyAsInt(84, 36));

        // One without values is one object, another one is new each time.
        System.out.println(same() == same());
        System.out.println(fresh(1) == fresh(1));
        System.out.println(capturing(1) == capturing(1));
        System.out.println(same().equals(same()) + " " + same().equals(null));

        for (int round = 0; round < 2; round++) {
            System.out.println("round " + round);
            Loud loud = value -> value + 1;
            Quiet quiet = value -> value - 1;
            System.out.println(loud.twice(round) + quiet.run(round));
        }
        System.out.println(Quiet.VALUE + Loud.VALUE);

        // Markers and bridges.
        Runnable marked = (Runnable & Marker) () -> System.out.println("marked");
        marked.run();
        System.out.println(marked instanceof Marker);
        System.out.println((Object) hello instanceof Marker);
        TextCopy copy = value -> value + value;
        Copy<String> wide = copy;
        System.out.println(wide.copy("ab") + copy.copy("c"));

        // Exceptions leave a lambda as they are.
        Callable<Integer> fails = () -> {
            if (calls >= 0) {
                throw new Exception("checked " + calls);
            }
            return 1;
        };
        try {
            fails.call();
        } catch (Exception e) {
            System.out.println(e.getMessage());
        }
        attempt(() -> {
            throw new java.io.IOException("io");
        });
        attempt(() -> next());
        attempt(() -> System.out.println(1 / (calls - calls)));
        System.out.println(calls);

        Class<?> type = hello.getClass();
        System.out.println(type.isSynthetic() + " " + type.isAnonymousClass() + " " + type.isInterface() + " " + type.getCanonicalName());
        System.out.println(type.getName().startsWith("com.example.Main$$Lambda") + " " + type.getPackageName() + " " + type.getSuperclass());
        System.out.println(type == named.getClass());
    }
}
