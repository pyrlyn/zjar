package com.example;

import java.util.Random;

/** The numbers of `Random` for seeds, and what a subclass changes. */
public final class Main {
    static final long[] SEEDS = {0, 1, -1, 42, 0x5DEECE66DL, 1L << 47, 1L << 48, Long.MIN_VALUE, Long.MAX_VALUE, 123456789012345L};
    static final int[] BOUNDS = {1, 2, 3, 7, 10, 16, 100, 1 << 30, (1 << 30) + 1, Integer.MAX_VALUE};

    /** Says which methods the others call. */
    static class Loud extends Random {
        int calls;

        Loud(long seed) {
            super(seed);
            System.out.println("made");
        }

        @Override
        public synchronized void setSeed(long seed) {
            System.out.println("seed " + seed + " calls " + calls);
            super.setSeed(seed + 1);
        }

        @Override
        protected int next(int bits) {
            calls++;
            System.out.print("next " + bits + " ");
            return super.next(bits);
        }
    }

    /** Numbers that are given: `nextInt(bound)` has to try again. */
    static class Given extends Random {
        final int[] values;
        int at;

        Given(int... values) {
            super(0);
            this.values = values;
        }

        @Override
        protected int next(int bits) {
            return values[at++ % values.length] >>> (32 - bits);
        }
    }

    /** Points for `nextGaussian`. */
    static class Points extends Random {
        final double[] values;
        int at;

        Points(double... values) {
            this.values = values;
        }

        @Override
        public double nextDouble() {
            return values[at++ % values.length];
        }
    }

    static String hex(byte[] bytes) {
        StringBuilder out = new StringBuilder();
        for (byte b : bytes) out.append(b).append(' ');
        return out.toString();
    }

    static void all(Random r) {
        System.out.println(r.nextInt() + " " + r.nextLong() + " " + r.nextBoolean() + " " + r.nextFloat() + " " + r.nextDouble());
        for (int bound : BOUNDS) System.out.print(r.nextInt(bound) + " ");
        System.out.println();
        for (int length = 0; length < 10; length++) {
            byte[] bytes = new byte[length];
            r.nextBytes(bytes);
            System.out.println(hex(bytes));
        }
        for (int i = 0; i < 5; i++) System.out.print(r.nextGaussian() + " ");
        System.out.println();
        // Those of the interface.
        System.out.println(r.nextInt(-5, 6) + " " + r.nextInt(Integer.MIN_VALUE, Integer.MAX_VALUE) + " " + r.nextInt(8, 16));
        System.out.println(r.nextLong(10) + " " + r.nextLong(1L << 40) + " " + r.nextLong(-3, 4) + " " + r.nextLong(Long.MIN_VALUE, 5));
        System.out.println(r.nextFloat(2.5f) + " " + r.nextFloat(-1, 1) + " " + r.nextDouble(1e300) + " " + r.nextDouble(-0.5, 0.25));
    }

    static void refused(Runnable r) {
        try {
            r.run();
            System.out.println("no exception");
        } catch (RuntimeException e) {
            System.out.println(e);
        }
    }

    public static void main(String[] args) {
        for (long seed : SEEDS) all(new Random(seed));

        Random same = new Random(9);
        long sum = 0;
        double gaussians = 0;
        for (int i = 0; i < 100_000; i++) {
            sum = sum * 31 + same.nextInt(1 + (i & 1023)) + same.nextLong();
            gaussians += same.nextGaussian();
        }
        System.out.println(sum + " " + gaussians);

        // The second number of a pair is lost with a new seed.
        Random again = new Random(5);
        double first = again.nextGaussian();
        again.setSeed(5);
        System.out.println(first == again.nextGaussian());
        System.out.println(again.nextGaussian() + " " + again.nextGaussian());

        Loud loud = new Loud(3);
        all(loud);
        loud.setSeed(8);
        System.out.println(loud.calls);

        Given given = new Given(-1, -1, 0x7ffffffe, 6);
        System.out.println(given.nextInt(3) + " " + given.at + " " + given.nextInt((1 << 30) + 1) + " " + given.at);
        given = new Given(-1, 5 << 5);
        System.out.println(given.nextInt(1 << 20) + " " + given.nextDouble() + " " + given.nextFloat() + " " + given.nextLong());

        // The middle and the edge of the circle do not count, and NaN does.
        Points points = new Points(0.5, 0.5, 1, 0.5, 0.75, 0.625, Double.NaN, 0.5);
        for (int i = 0; i < 5; i++) System.out.println(points.nextGaussian() + " " + points.at);

        Random r = new Random(1);
        refused(() -> r.nextInt(0));
        refused(() -> r.nextInt(-1));
        refused(() -> r.nextInt(Integer.MIN_VALUE));
        refused(() -> r.nextBytes(null));
        System.out.println(r.nextInt());

        // Without a seed there is another one each time.
        Random one = new Random();
        Random other = new Random();
        int equal = 0;
        for (int i = 0; i < 16; i++) if (one.nextInt() == other.nextInt()) equal++;
        System.out.println(equal < 16);
        boolean within = true;
        for (int i = 0; i < 1000; i++) {
            double d = one.nextDouble();
            int n = one.nextInt(6);
            within &= d >= 0 && d < 1 && n >= 0 && n < 6;
        }
        System.out.println(within);
    }
}
