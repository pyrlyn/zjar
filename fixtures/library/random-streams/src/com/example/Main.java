package com.example;

import java.util.Arrays;
import java.util.Random;
import java.util.Spliterator;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;
import java.util.stream.Stream;

/** The streams of numbers of a `Random`, and of a generator of the program. */
public final class Main {
    private static final class Counter implements RandomGenerator {
        private long state = 7;

        public long nextLong() {
            state = state * 0x5851F42D4C957F2DL + 0x14057B7EF767814FL;
            return state;
        }
    }

    /** Shows which methods the streams call. */
    private static final class Loud extends Random {
        private static final long serialVersionUID = 1;

        Loud() {
            super(3);
        }

        protected int next(int bits) {
            System.out.print("<" + bits + ">");
            return super.next(bits);
        }

        public int nextInt(int bound) {
            System.out.print("<bound>");
            return super.nextInt(bound);
        }

        public int nextInt(int origin, int bound) {
            System.out.print("<range>");
            return super.nextInt(origin, bound);
        }

        public double nextDouble() {
            System.out.print("<double>");
            return super.nextDouble();
        }
    }

    private static void show(String name, Supplier<Object> value) {
        try {
            System.out.println(name + " " + value.get());
        } catch (RuntimeException e) {
            System.out.println(name + " ! " + e);
        }
    }

    private static void all(String name, RandomGenerator r) {
        show(name, () -> Arrays.toString(r.ints(5).toArray()));
        show(name, () -> Arrays.toString(r.ints().limit(3).toArray()));
        show(name, () -> Arrays.toString(r.ints(0).toArray()));
        int[][] ranges = {{0, 10}, {-5, 5}, {0, 16}, {Integer.MIN_VALUE, Integer.MAX_VALUE}, {-2000000000, 2000000000}, {3, 4}, {4, 4}, {5, 4}};
        for (int[] range : ranges) {
            show(name + Arrays.toString(range), () -> Arrays.toString(r.ints(6, range[0], range[1]).toArray()));
            show(name + Arrays.toString(range), () -> Arrays.toString(r.ints(range[0], range[1]).limit(6).toArray()));
            show(name + Arrays.toString(range), () -> Arrays.toString(r.longs(6, range[0], range[1]).toArray()));
            show(name + Arrays.toString(range), () -> Arrays.toString(r.longs(range[0] * 4000000000L, range[1] * 4000000000L).limit(6).toArray()));
            show(name + Arrays.toString(range), () -> Arrays.toString(r.doubles(6, range[0], range[1]).toArray()));
            show(name + Arrays.toString(range), () -> Arrays.toString(r.doubles(range[0], range[1]).limit(6).toArray()));
        }
        show(name, () -> Arrays.toString(r.longs(4).toArray()));
        show(name, () -> Arrays.toString(r.longs().limit(4).toArray()));
        show(name, () -> Arrays.toString(r.doubles(4).toArray()));
        show(name, () -> Arrays.toString(r.doubles().limit(4).toArray()));
        show(name, () -> r.ints(-1));
        show(name, () -> r.longs(-1));
        show(name, () -> r.doubles(-1));
        show(name, () -> r.ints(-1, 5, 4));
        show(name, () -> r.longs(-1, 5, 4));
        show(name, () -> r.doubles(-1, 5, 4));
        show(name, () -> r.doubles(0, Double.POSITIVE_INFINITY));
        show(name, () -> r.doubles(Double.NaN, 1));
        show(name, () -> r.ints(1000, 0, 7).filter(i -> i == 3).count());
        show(name, () -> r.ints(10).count() + " " + r.nextInt());
    }

    private static void parts(String name, Spliterator<?> of) {
        System.out.println(name + " " + of.characteristics() + " " + of.estimateSize() + " " + of.getExactSizeIfKnown());
        Spliterator<?> before = of.trySplit();
        if (before != null) {
            System.out.println(before.estimateSize() + " " + of.estimateSize());
            Spliterator<?> other = before.trySplit();
            System.out.println(other == null ? "whole" : other.estimateSize() + " " + before.estimateSize());
        }
        int[] count = {0};
        while (count[0] < 3 && of.tryAdvance(x -> System.out.print(x + " "))) count[0]++;
        System.out.println(of.estimateSize());
    }

    public static void main(String[] args) {
        all("random", new Random(42));
        all("loud", new Loud());
        all("own", new Counter());
        parts("ints", new Random(1).ints(5).spliterator());
        parts("ints", new Random(1).ints().spliterator());
        parts("ints", new Random(1).ints(1, 0, 9).spliterator());
        parts("longs", new Random(1).longs(2).spliterator());
        parts("longs", new Random(1).longs(0, 9).spliterator());
        parts("doubles", new Random(1).doubles(9, 0, 9).spliterator());
        parts("doubles", new Random(1).doubles().spliterator());
        parts("own", new Counter().ints(5).spliterator());
        parts("own", new Counter().longs(0, 9).spliterator());
        parts("own", new Counter().doubles().spliterator());
        parts("same", Stream.generate(() -> "x").spliterator());
        Spliterator.OfInt rest = new Random(1).ints(5, 0, 100).spliterator();
        rest.tryAdvance((int i) -> System.out.println(i));
        rest.forEachRemaining((int i) -> System.out.println(i));
        System.out.println(rest.tryAdvance((int i) -> System.out.println(i)) + " " + rest.estimateSize());
        show("null", () -> new Random(1).ints(5).spliterator().tryAdvance((java.util.function.IntConsumer) null));
        System.out.println(new Random(9).ints(100000, 0, 6).summaryStatistics());
    }
}
