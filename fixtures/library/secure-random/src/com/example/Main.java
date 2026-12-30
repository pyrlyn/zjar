package com.example;

import java.security.SecureRandom;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;

/** Random bytes of the system: they differ each time, so only what is always true of them is written. */
public class Main {
    public static void main(String[] args) {
        SecureRandom r = new SecureRandom();
        Set<Long> seen = new HashSet<>();
        for (int i = 0; i < 1000; i++) seen.add(r.nextLong());
        System.out.println(seen.size());
        int[] counts = new int[256];
        byte[] bytes = new byte[256 * 400];
        r.nextBytes(bytes);
        for (byte b : bytes) counts[b & 255]++;
        boolean even = true;
        for (int c : counts) even &= c > 200 && c < 600;
        System.out.println(even);
        // A seed only adds to what is there.
        SecureRandom a = new SecureRandom(new byte[] {1}), b = new SecureRandom(new byte[] {1});
        a.setSeed(5);
        b.setSeed(5);
        System.out.println(a.nextLong() == b.nextLong());
        boolean inside = true;
        for (int i = 0; i < 2000; i++) {
            int n = r.nextInt(10), m = r.nextInt(-3, 4);
            double d = r.nextDouble();
            inside &= n >= 0 && n < 10 && m >= -3 && m < 4 && d >= 0 && d < 1;
        }
        System.out.println(inside);
        System.out.println(r.generateSeed(20).length + " " + SecureRandom.getSeed(3).length + " " + r.ints(5, 0, 3).filter(i -> i > 2).count());
        r.nextBytes(new byte[0]);
        Random plain = r;
        plain.setSeed(7);
        System.out.println(plain.nextLong() == new Random(7).nextLong());
        try {
            r.generateSeed(-1);
        } catch (IllegalArgumentException e) {
            System.out.println(e.getMessage());
        }
        try {
            r.setSeed((byte[]) null);
        } catch (NullPointerException e) {
            System.out.println("null");
        }
    }
}
