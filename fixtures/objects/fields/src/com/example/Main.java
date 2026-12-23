package com.example;

/** Instance fields of every type that zjar compiles: first values, stores, loads and layout. */
public final class Main {
    static class Base {
        boolean flag;
        byte small;
        char letter;
        short medium;
        int number;
        long large;
        float single;
        double exact;
        int[] numbers;
        long[][] table;
    }

    // Hides `number`, and starts where a byte fits between other fields.
    static class Derived extends Base {
        byte tail = -1;
        long number = 1L << 40;
        Pair pair;
    }

    static class Last extends Derived {
        boolean on = true;
        char end = '\uffff';
        final int constant;

        Last() {
            constant = 77;
        }
    }

    static class Empty {
    }

    static class Pair {
        int first = 3;
        Empty second;
    }

    static Object any;
    static Pair shared;

    private Main() {
    }

    static void p(long v) {
        System.out.println(v);
    }

    static void p(double v) {
        System.out.println(v);
    }

    static void defaults(Last b) {
        p(b.flag ? 1 : 0);
        p(b.small + b.letter + b.medium + b.large);
        p(b.single);
        p(b.exact);
        p(b.numbers == null ? 1 : 0);
        p(b.table == null ? 1 : 0);
        p(b.pair == null ? 1 : 0);
    }

    static boolean flag(Base b, boolean v) {
        b.flag = v;
        return b.flag;
    }

    static byte small(Base b, int v) {
        b.small = (byte) v;
        return b.small;
    }

    static char letter(Base b, int v) {
        b.letter = (char) v;
        return b.letter;
    }

    static short medium(Base b, int v) {
        b.medium = (short) v;
        return b.medium;
    }

    static int number(Base b, int v) {
        b.number = v;
        return b.number;
    }

    static long large(Base b, long v) {
        b.large = v;
        return b.large;
    }

    static float single(Base b, float v) {
        b.single = v;
        return b.single;
    }

    static double exact(Base b, double v) {
        b.exact = v;
        return b.exact;
    }

    static int[] numbers(Base b, int[] v) {
        b.numbers = v;
        return b.numbers;
    }

    static int pair() {
        Pair pair = new Pair();
        pair.second = new Empty();
        return pair.second == null ? 0 : pair.first;
    }

    // What was stored in one field must not reach its neighbours.
    static void neighbours(Last b) {
        b.flag = true;
        b.small = -128;
        b.letter = '\u8001';
        b.medium = -32768;
        b.number = Integer.MIN_VALUE;
        b.large = Long.MIN_VALUE;
        b.single = -0.0f;
        b.exact = Double.MIN_VALUE;
        b.table = new long[2][2];
        b.table[1][1] = 6;
        ((Derived) b).number = -2;
        ((Base) b).number--;
        b.tail += 3;
        b.on = !b.on;
        b.end++;
        p(b.flag ? 1 : 0);
        p(b.small);
        p(b.letter);
        p(b.medium);
        p(((Base) b).number);
        p(b.large);
        p(b.single);
        p(b.exact);
        p(b.table[1][1]);
        p(b.number);
        p(b.tail);
        p(b.on ? 1 : 0);
        p(b.end);
        p(b.constant);
    }

    static int updates(Pair q) {
        int before = q.first++;
        q.first *= 5;
        q.first ^= before;
        return q.first-- + --q.first;
    }

    static int identity() {
        Object a = new Object();
        any = a;
        Empty e = new Empty();
        return (any == a ? 1 : 0) + (any == new Object() ? 2 : 0) + ((Object) e == any ? 4 : 0);
    }

    public static void main(String[] args) {
        Last b = new Last();
        defaults(b);
        p(flag(b, true) ? 1 : 0);
        for (int v : new int[] {0, -1, 127, 128, 255, 32768, 65535, Integer.MIN_VALUE, Integer.MAX_VALUE}) {
            p(small(b, v));
            p(letter(b, v));
            p(medium(b, v));
            p(number(b, v));
            p(large(b, (long) v << 20));
            p(single(b, v));
            p(exact(b, v));
        }
        p(numbers(b, new int[] {4, 5})[1]);
        neighbours(b);
        p(pair());
        shared = new Pair();
        p(updates(shared));
        p(shared.first);
        p(identity());
        any = b;
        p(any == b ? 1 : 0);
    }
}
