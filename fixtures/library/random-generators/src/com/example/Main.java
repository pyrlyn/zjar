package com.example;

import java.util.random.RandomGenerator;

/** What `RandomGenerator` makes of the numbers of a class of the program. */
public final class Main {
    static final class Given implements RandomGenerator {
        final long[] values;
        int at;

        Given(long... values) {
            this.values = values;
        }

        @Override
        public long nextLong() {
            return values[at++ % values.length];
        }
    }

    /** Fractions of its own. */
    static final class Fraction implements RandomGenerator {
        final double value;

        Fraction(double value) {
            this.value = value;
        }

        @Override
        public long nextLong() {
            return 0;
        }

        @Override
        public float nextFloat() {
            return (float) value;
        }

        @Override
        public double nextDouble() {
            return value;
        }
    }

    static final class SplitMix implements RandomGenerator {
        long state = 77;

        @Override
        public long nextLong() {
            long z = state += 0x9E3779B97F4A7C15L;
            z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
            z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
            return z ^ (z >>> 31);
        }
    }

    static final int[] INTS = {Integer.MIN_VALUE, -8, -1, 0, 1, 2, 7, 8, 1 << 30, Integer.MAX_VALUE};
    static final long[] LONGS = {Long.MIN_VALUE, -8, -1, 0, 1, 2, 7, 1L << 33, 1L << 62, Long.MAX_VALUE};
    static final double[] DOUBLES = {
        Double.NEGATIVE_INFINITY, -Double.MAX_VALUE, -1, -0.0, 0.0, Double.MIN_VALUE, 1, 1.5, 1e30, Double.MAX_VALUE,
        Double.POSITIVE_INFINITY, Double.NaN
    };

    static void ask(int kind, RandomGenerator g, int i, int j) {
        String text;
        try {
            text = switch (kind) {
                case 0 -> "" + g.nextInt(INTS[i]);
                case 1 -> "" + g.nextInt(INTS[i], INTS[j]);
                case 2 -> "" + g.nextLong(LONGS[i]);
                case 3 -> "" + g.nextLong(LONGS[i], LONGS[j]);
                case 4 -> "" + g.nextFloat((float) DOUBLES[i]);
                case 5 -> "" + g.nextFloat((float) DOUBLES[i], (float) DOUBLES[j]);
                case 6 -> "" + g.nextDouble(DOUBLES[i]);
                default -> "" + g.nextDouble(DOUBLES[i], DOUBLES[j]);
            };
        } catch (IllegalArgumentException e) {
            text = e.getMessage();
        }
        System.out.println(kind + " " + i + " " + j + " " + text);
    }

    static void bounds(RandomGenerator g) {
        for (int kind = 0; kind < 8; kind++) {
            int count = kind < 4 ? 10 : DOUBLES.length;
            for (int i = 0; i < count; i++) {
                for (int j = 0; j < (kind % 2 == 0 ? 1 : count); j++) ask(kind, g, i, j);
            }
        }
    }

    public static void main(String[] args) {
        SplitMix mix = new SplitMix();
        for (int i = 0; i < 20; i++) {
            System.out.println(mix.nextInt() + " " + mix.nextBoolean() + " " + mix.nextFloat() + " " + mix.nextDouble());
            byte[] bytes = new byte[i];
            mix.nextBytes(bytes);
            StringBuilder out = new StringBuilder();
            for (byte b : bytes) out.append(b).append(' ');
            System.out.println(out);
        }
        for (int i = 0; i < 3; i++) bounds(mix);

        // The ends of what a generator gives, and what has to be tried again.
        bounds(new Given(0));
        bounds(new Given(-1, 0, 5L << 32 | 3));
        bounds(new Given(-1, -2, 1L << 62, 1L << 63, 1L << 31, 77));
        Given again = new Given(-1, -1, 9L << 32, 11);
        System.out.println(again.nextInt(3) + " " + again.at + " " + again.nextLong(3) + " " + again.at);

        // Too wide for the type. The bound itself is out of the range.
        Given wide = new Given(8L << 32, 3L << 32, 7, 5);
        System.out.println(wide.nextInt(Integer.MIN_VALUE, 8) + " " + wide.at + " " + wide.nextLong(Long.MIN_VALUE, 7) + " " + wide.at);
        System.out.println(new Given(0).nextBoolean() + " " + new Given(-1).nextBoolean() + " " + new Given(1).nextBoolean());

        // Those round up to the bound, are out of range or have a sign.
        for (double value : new double[] {1, Math.nextDown(1.0), 2, -1, 0.0, -0.0, Double.NaN}) bounds(new Fraction(value));

        try {
            mix.nextBytes(null);
        } catch (NullPointerException e) {
            System.out.println(e.getMessage());
        }

        RandomGenerator lambda = () -> -5L << 33;
        System.out.println(lambda.nextInt() + " " + lambda.nextInt(7) + " " + lambda.nextDouble() + " " + lambda.nextBoolean());
    }
}
