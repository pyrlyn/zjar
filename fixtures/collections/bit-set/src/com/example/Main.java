package com.example;

import java.util.Arrays;
import java.util.BitSet;
import java.util.Random;
import java.util.Spliterator;
import java.util.stream.Collectors;

public class Main {
    static void fails(Runnable action) {
        try {
            action.run();
            System.out.println("no exception");
        } catch (RuntimeException e) {
            System.out.println(e);
        }
    }

    static void show(BitSet set) {
        System.out.println(set + " " + set.cardinality() + " " + set.length() + " " + set.size() + " " + set.hashCode() + " " + set.isEmpty());
    }

    static BitSet of(int... bits) {
        BitSet set = new BitSet();
        for (int bit : bits) set.set(bit);
        return set;
    }

    static void errors() {
        BitSet set = of(1);
        fails(() -> new BitSet(-1));
        fails(() -> set.set(-1));
        fails(() -> set.clear(-2));
        fails(() -> set.get(-3));
        fails(() -> set.flip(-4));
        fails(() -> set.set(-1, 2));
        fails(() -> set.set(1, -2));
        fails(() -> set.clear(3, 2));
        fails(() -> set.flip(3, 2));
        fails(() -> set.get(3, 2));
        fails(() -> set.nextSetBit(-1));
        fails(() -> set.nextClearBit(-1));
        fails(() -> set.previousSetBit(-2));
        fails(() -> set.previousClearBit(-2));
        System.out.println(set.previousSetBit(-1) + " " + set.previousClearBit(-1));
    }

    static void random() {
        Random random = new Random(5);
        BitSet set = new BitSet();
        int hash = 0;
        for (int i = 0; i < 3000; i++) {
            int from = random.nextInt(300);
            int to = from + random.nextInt(150);
            BitSet other = of(from, to, to / 2);
            switch (random.nextInt(14)) {
                case 0 -> set.set(from);
                case 1 -> set.clear(to);
                case 2 -> set.flip(from);
                case 3 -> set.set(from, to);
                case 4 -> set.clear(from, to);
                case 5 -> set.flip(from, to);
                case 6 -> set.set(from, to, random.nextBoolean());
                case 7 -> set.or(other);
                case 8 -> set.xor(other);
                case 9 -> set.andNot(other);
                case 10 -> set.and(set.get(from / 2, 400));
                case 11 -> set.set(from, random.nextBoolean());
                case 12 -> hash += set.intersects(other) ? 1 : 0;
                default -> set.xor(set.get(from, to));
            }
            hash = hash * 31 + set.hashCode() + set.length() + set.cardinality() + set.size() + set.get(from, to).hashCode();
            hash = hash * 31 + set.nextSetBit(from) + set.nextClearBit(from) * 3 + set.previousSetBit(to) * 5 + set.previousClearBit(to) * 7;
            hash = hash * 31 + Arrays.hashCode(set.toLongArray()) + Arrays.hashCode(set.toByteArray()) + (BitSet.valueOf(set.toByteArray()).equals(set) ? 1 : 0);
        }
        System.out.println(hash);
        show(set);
    }

    public static void main(String[] args) {
        show(new BitSet());
        show(new BitSet(0));
        show(new BitSet(65));
        show(of(0, 3, 64, 1000));
        BitSet set = of(5, 70, 200);
        set.clear(200);
        show(set);
        set.clear();
        show(set);
        show(BitSet.valueOf(new long[] {5, 0, 1, 0, 0}));
        show(BitSet.valueOf(new byte[] {-1, 0, 7, 0, 0, 0, 0, 0, -128, 0}));
        System.out.println(Arrays.toString(of(1, 9, 64).toByteArray()) + " " + Arrays.toString(of(1, 9, 64).toLongArray()));
        show(of(1, 5, 130).get(5, 131));
        show(of(1, 5, 130).get(5, 5));
        BitSet same = of(1, 2);
        same.and(same);
        same.or(same);
        System.out.println(same + " " + same.equals(of(2, 1)) + " " + same.equals(null) + " " + of().equals(new BitSet(500)));
        same.xor(same);
        System.out.println(same);
        BitSet top = of(3, Integer.MAX_VALUE);
        System.out.println(top.nextSetBit(4) + " " + top.cardinality() + " " + top.length() + " " + top);
        errors();
        random();
        BitSet bits = of(1, 10, 100);
        Spliterator.OfInt s = bits.stream().spliterator();
        System.out.println(Integer.toHexString(s.characteristics()) + " " + s.estimateSize());
        System.out.println(bits.stream().sum() + " " + bits.stream().mapToObj(Integer::toString).collect(Collectors.joining(",")) + " " + new BitSet().stream().count());
        boolean[] composite = new boolean[1];
        BitSet primes = new BitSet(1000);
        primes.set(2, 1000);
        for (int i = 2; i * i < 1000; i = primes.nextSetBit(i + 1)) for (int k = i * i; k < 1000; k += i) primes.clear(k);
        System.out.println(primes.cardinality() + " " + primes.previousSetBit(999) + " " + composite.length);
    }
}
