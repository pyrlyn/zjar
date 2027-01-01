package com.example;

import java.util.Arrays;

/** Loops in which some checks of the index can fail and others cannot. */
public class Main {
    int[] data;

    Main(int size) {
        data = new int[size];
    }

    static int down(int[] a, int from) {
        int sum = 0;
        for (int i = from; i >= 0; i--) sum = sum * 31 + a[i];
        return sum;
    }

    static int below(int[] a, int to) {
        int sum = 0;
        for (int i = a.length - 1; i >= to; i--) sum = sum * 31 + a[i];
        return sum;
    }

    static int up(int[] a, int from, int to, int step) {
        int sum = 0;
        for (int i = from; i < to; i += step) sum = sum * 31 + a[i];
        return sum;
    }

    static int atMost(int[] a) {
        int sum = 0;
        for (int i = 0; i <= a.length; i++) sum += a[i];
        return sum;
    }

    static void sort(int[] a) {
        for (int i = a.length - 1; i > 0; i--) {
            for (int j = 0; j < i; j++) {
                if (a[j] > a[j + 1]) {
                    int one = a[j];
                    a[j] = a[j + 1];
                    a[j + 1] = one;
                }
            }
        }
    }

    static long rows(long[][] rows) {
        long sum = 0;
        for (int i = 0; i < rows.length; i++) {
            for (int j = 0; j < rows[i].length; j++) sum = sum * 31 + rows[i][j];
        }
        return sum;
    }

    /** The array changes while the loop runs. */
    int shrink() {
        int sum = 0;
        for (int i = 0; i < data.length; i++) {
            data[i] = i;
            sum += data[i];
            if (i == 5) data = new int[i + 2];
        }
        return sum * 100 + data.length;
    }

    int late(int length) {
        int sum = 0;
        for (int i = 0; i < length; i++) {
            if (i == 3) data = new int[2];
            sum += data[i];
        }
        return sum;
    }

    static int half(int[] a, int wanted) {
        int low = 0;
        int high = a.length - 1;
        while (low <= high) {
            int middle = (low + high) >>> 1;
            if (a[middle] < wanted) low = middle + 1;
            else if (a[middle] > wanted) high = middle - 1;
            else return middle;
        }
        return -low - 1;
    }

    static byte narrow(byte[] bytes, char[] chars, short[] shorts) {
        for (int i = bytes.length; --i >= 0; ) {
            bytes[i] += chars[i] - shorts[i];
            chars[i] = (char) bytes[i];
            shorts[i] = (short) chars[i];
        }
        return bytes[0];
    }

    interface Work {
        long run();
    }

    static void show(String name, Work work) {
        try {
            System.out.println(name + " " + work.run());
        } catch (RuntimeException e) {
            System.out.println(name + " " + e);
        }
    }

    public static void main(String[] args) {
        int[] a = new int[9];
        for (int i = 0; i < a.length; i++) a[i] = (i * 7 + 3) % 10;
        for (int from : new int[] {-1, 0, 8, 9, Integer.MAX_VALUE, Integer.MIN_VALUE}) {
            show("down " + from, () -> down(a, from));
            show("below " + from, () -> below(a, from));
            show("up " + from, () -> up(a, from, a.length, 1));
            show("to " + from, () -> up(a, 0, from, 2));
        }
        show("around", () -> up(a, 5, Integer.MAX_VALUE, Integer.MAX_VALUE));
        show("most", () -> atMost(a));
        show("empty", () -> down(new int[0], -1) + below(new int[0], 0));
        show("none", () -> atMost(null));
        sort(a);
        System.out.println(Arrays.toString(a));
        for (int i = -1; i < 11; i += 2) {
            int wanted = i;
            show("half " + i, () -> half(a, wanted));
        }
        show("rows", () -> rows(new long[][] {{1, 2}, {}, {3}}));
        show("rows", () -> rows(new long[][] {{1, 2}, null, {3}}));
        show("shrink", () -> new Main(20).shrink());
        show("late", () -> new Main(20).late(3));
        show("late", () -> new Main(20).late(4));
        show("narrow", () -> narrow(new byte[] {-5, 100, 7}, "abc".toCharArray(), new short[] {1, -2, 3}));
        show("narrow", () -> narrow(new byte[] {-5, 100, 7}, "ab".toCharArray(), new short[3]));
    }
}
