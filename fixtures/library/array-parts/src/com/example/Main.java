package com.example;

import java.util.Arrays;

/** The methods of java.util.Arrays for parts of arrays of each primitive type. */
public final class Main {
    public static void main(String[] args) {
        booleans();
        bytes();
        chars();
        shorts();
        ints();
        longs();
        floats();
        doubles();
    }

    private static void booleans() {
        boolean[] a = {true, false, false, true, true};
        boolean[] b = {false, false, true, true};
        System.out.println(Arrays.equals(a, b) + " " + Arrays.equals(a, 1, 3, b, 0, 2) + " " + Arrays.equals(a, 1, 4, b, 0, 3) + " " + Arrays.equals(a, 1, 3, b, 0, 3));
        System.out.println(Arrays.mismatch(a, b) + " " + Arrays.mismatch(a, 1, 3, b, 0, 2) + " " + Arrays.mismatch(a, 1, 5, b, 0, 4) + " " + Arrays.mismatch(a, 1, 3, b, 0, 3));
        System.out.println(Arrays.compare(a, b) + " " + Arrays.compare(a, 1, 3, b, 0, 2) + " " + Arrays.compare(a, 1, 5, b, 0, 4) + " " + Arrays.compare(a, 1, 3, b, 0, 3));
        System.out.println(Arrays.toString(Arrays.copyOf(b, 6)) + Arrays.toString(Arrays.copyOfRange(a, 2, 4)) + Arrays.toString(Arrays.copyOfRange(a, 3, 7)));
    }

    private static void bytes() {
        byte[] a = {5, -3, 9, 127, -128};
        byte[] b = {-3, 9, 126, 0};
        System.out.println(Arrays.equals(a, b) + " " + Arrays.equals(a, 1, 3, b, 0, 2) + " " + Arrays.equals(a, 1, 4, b, 0, 3) + " " + Arrays.equals(a, 1, 3, b, 0, 3));
        System.out.println(Arrays.mismatch(a, b) + " " + Arrays.mismatch(a, 1, 3, b, 0, 2) + " " + Arrays.mismatch(a, 1, 5, b, 0, 4) + " " + Arrays.mismatch(a, 1, 3, b, 0, 3));
        System.out.println(Arrays.compare(a, b) + " " + Arrays.compare(a, 1, 3, b, 0, 2) + " " + Arrays.compare(a, 1, 5, b, 0, 4) + " " + Arrays.compare(a, 1, 3, b, 0, 3));
        System.out.println(Arrays.toString(Arrays.copyOf(b, 6)) + Arrays.toString(Arrays.copyOfRange(a, 2, 4)) + Arrays.toString(Arrays.copyOfRange(a, 3, 7)));
        byte[] c = a.clone();
        Arrays.sort(c, 1, 4);
        byte[] d = a.clone();
        Arrays.parallelSort(d, 2, 5);
        System.out.println(Arrays.toString(c) + Arrays.toString(d) + Arrays.binarySearch(c, 1, 4, (byte) 9) + " " + Arrays.binarySearch(c, 0, 1, (byte) 9));
        Arrays.sort(c);
        Arrays.parallelSort(d);
        System.out.println(Arrays.toString(c) + Arrays.toString(d) + Arrays.binarySearch(c, (byte) 9));
        System.out.println(Arrays.compareUnsigned(a, b) + " " + Arrays.compareUnsigned(a, 1, 5, b, 0, 4) + " " + Arrays.compareUnsigned(b, 0, 3, a, 1, 4));
    }

    private static void chars() {
        char[] a = {'e', 'a', 'z', '\uffff', 'b'};
        char[] b = {'a', 'z', 'c', 'b'};
        System.out.println(Arrays.equals(a, b) + " " + Arrays.equals(a, 1, 3, b, 0, 2) + " " + Arrays.equals(a, 1, 4, b, 0, 3) + " " + Arrays.equals(a, 1, 3, b, 0, 3));
        System.out.println(Arrays.mismatch(a, b) + " " + Arrays.mismatch(a, 1, 3, b, 0, 2) + " " + Arrays.mismatch(a, 1, 5, b, 0, 4) + " " + Arrays.mismatch(a, 1, 3, b, 0, 3));
        System.out.println(Arrays.compare(a, b) + " " + Arrays.compare(a, 1, 3, b, 0, 2) + " " + Arrays.compare(a, 1, 5, b, 0, 4) + " " + Arrays.compare(a, 1, 3, b, 0, 3));
        System.out.println(Arrays.toString(Arrays.copyOf(b, 6)) + Arrays.toString(Arrays.copyOfRange(a, 2, 4)) + Arrays.toString(Arrays.copyOfRange(a, 3, 7)));
        char[] c = a.clone();
        Arrays.sort(c, 1, 4);
        char[] d = a.clone();
        Arrays.parallelSort(d, 2, 5);
        System.out.println(Arrays.toString(c) + Arrays.toString(d) + Arrays.binarySearch(c, 1, 4, 'z') + " " + Arrays.binarySearch(c, 0, 1, 'z'));
        Arrays.sort(c);
        Arrays.parallelSort(d);
        System.out.println(Arrays.toString(c) + Arrays.toString(d) + Arrays.binarySearch(c, 'z'));
    }

    private static void shorts() {
        short[] a = {5, -3, 9, 32767, -32768};
        short[] b = {-3, 9, 300, 0};
        System.out.println(Arrays.equals(a, b) + " " + Arrays.equals(a, 1, 3, b, 0, 2) + " " + Arrays.equals(a, 1, 4, b, 0, 3) + " " + Arrays.equals(a, 1, 3, b, 0, 3));
        System.out.println(Arrays.mismatch(a, b) + " " + Arrays.mismatch(a, 1, 3, b, 0, 2) + " " + Arrays.mismatch(a, 1, 5, b, 0, 4) + " " + Arrays.mismatch(a, 1, 3, b, 0, 3));
        System.out.println(Arrays.compare(a, b) + " " + Arrays.compare(a, 1, 3, b, 0, 2) + " " + Arrays.compare(a, 1, 5, b, 0, 4) + " " + Arrays.compare(a, 1, 3, b, 0, 3));
        System.out.println(Arrays.toString(Arrays.copyOf(b, 6)) + Arrays.toString(Arrays.copyOfRange(a, 2, 4)) + Arrays.toString(Arrays.copyOfRange(a, 3, 7)));
        short[] c = a.clone();
        Arrays.sort(c, 1, 4);
        short[] d = a.clone();
        Arrays.parallelSort(d, 2, 5);
        System.out.println(Arrays.toString(c) + Arrays.toString(d) + Arrays.binarySearch(c, 1, 4, (short) 9) + " " + Arrays.binarySearch(c, 0, 1, (short) 9));
        Arrays.sort(c);
        Arrays.parallelSort(d);
        System.out.println(Arrays.toString(c) + Arrays.toString(d) + Arrays.binarySearch(c, (short) 9));
        System.out.println(Arrays.compareUnsigned(a, b) + " " + Arrays.compareUnsigned(a, 1, 5, b, 0, 4) + " " + Arrays.compareUnsigned(b, 0, 3, a, 1, 4));
    }

    private static void ints() {
        int[] a = {5, -3, 9, 2000000000, -2000000000};
        int[] b = {-3, 9, -5, 0};
        System.out.println(Arrays.equals(a, b) + " " + Arrays.equals(a, 1, 3, b, 0, 2) + " " + Arrays.equals(a, 1, 4, b, 0, 3) + " " + Arrays.equals(a, 1, 3, b, 0, 3));
        System.out.println(Arrays.mismatch(a, b) + " " + Arrays.mismatch(a, 1, 3, b, 0, 2) + " " + Arrays.mismatch(a, 1, 5, b, 0, 4) + " " + Arrays.mismatch(a, 1, 3, b, 0, 3));
        System.out.println(Arrays.compare(a, b) + " " + Arrays.compare(a, 1, 3, b, 0, 2) + " " + Arrays.compare(a, 1, 5, b, 0, 4) + " " + Arrays.compare(a, 1, 3, b, 0, 3));
        System.out.println(Arrays.toString(Arrays.copyOf(b, 6)) + Arrays.toString(Arrays.copyOfRange(a, 2, 4)) + Arrays.toString(Arrays.copyOfRange(a, 3, 7)));
        int[] c = a.clone();
        Arrays.sort(c, 1, 4);
        int[] d = a.clone();
        Arrays.parallelSort(d, 2, 5);
        System.out.println(Arrays.toString(c) + Arrays.toString(d) + Arrays.binarySearch(c, 1, 4, 9) + " " + Arrays.binarySearch(c, 0, 1, 9));
        Arrays.sort(c);
        Arrays.parallelSort(d);
        System.out.println(Arrays.toString(c) + Arrays.toString(d) + Arrays.binarySearch(c, 9));
        System.out.println(Arrays.compareUnsigned(a, b) + " " + Arrays.compareUnsigned(a, 1, 5, b, 0, 4) + " " + Arrays.compareUnsigned(b, 0, 3, a, 1, 4));
    }

    private static void longs() {
        long[] a = {5, -3, 9, 1L << 60, Long.MIN_VALUE};
        long[] b = {-3, 9, -1L << 50, 0};
        System.out.println(Arrays.equals(a, b) + " " + Arrays.equals(a, 1, 3, b, 0, 2) + " " + Arrays.equals(a, 1, 4, b, 0, 3) + " " + Arrays.equals(a, 1, 3, b, 0, 3));
        System.out.println(Arrays.mismatch(a, b) + " " + Arrays.mismatch(a, 1, 3, b, 0, 2) + " " + Arrays.mismatch(a, 1, 5, b, 0, 4) + " " + Arrays.mismatch(a, 1, 3, b, 0, 3));
        System.out.println(Arrays.compare(a, b) + " " + Arrays.compare(a, 1, 3, b, 0, 2) + " " + Arrays.compare(a, 1, 5, b, 0, 4) + " " + Arrays.compare(a, 1, 3, b, 0, 3));
        System.out.println(Arrays.toString(Arrays.copyOf(b, 6)) + Arrays.toString(Arrays.copyOfRange(a, 2, 4)) + Arrays.toString(Arrays.copyOfRange(a, 3, 7)));
        long[] c = a.clone();
        Arrays.sort(c, 1, 4);
        long[] d = a.clone();
        Arrays.parallelSort(d, 2, 5);
        System.out.println(Arrays.toString(c) + Arrays.toString(d) + Arrays.binarySearch(c, 1, 4, 9L) + " " + Arrays.binarySearch(c, 0, 1, 9L));
        Arrays.sort(c);
        Arrays.parallelSort(d);
        System.out.println(Arrays.toString(c) + Arrays.toString(d) + Arrays.binarySearch(c, 9L));
        System.out.println(Arrays.compareUnsigned(a, b) + " " + Arrays.compareUnsigned(a, 1, 5, b, 0, 4) + " " + Arrays.compareUnsigned(b, 0, 3, a, 1, 4));
    }

    private static void floats() {
        float[] a = {5, -3, 9.5f, Float.NaN, -0f};
        float[] b = {-3, 9.5f, 0, -0f};
        System.out.println(Arrays.equals(a, b) + " " + Arrays.equals(a, 1, 3, b, 0, 2) + " " + Arrays.equals(a, 1, 4, b, 0, 3) + " " + Arrays.equals(a, 1, 3, b, 0, 3));
        System.out.println(Arrays.mismatch(a, b) + " " + Arrays.mismatch(a, 1, 3, b, 0, 2) + " " + Arrays.mismatch(a, 1, 5, b, 0, 4) + " " + Arrays.mismatch(a, 1, 3, b, 0, 3));
        System.out.println(Arrays.compare(a, b) + " " + Arrays.compare(a, 1, 3, b, 0, 2) + " " + Arrays.compare(a, 1, 5, b, 0, 4) + " " + Arrays.compare(a, 1, 3, b, 0, 3));
        System.out.println(Arrays.toString(Arrays.copyOf(b, 6)) + Arrays.toString(Arrays.copyOfRange(a, 2, 4)) + Arrays.toString(Arrays.copyOfRange(a, 3, 7)));
        float[] c = a.clone();
        Arrays.sort(c, 1, 4);
        float[] d = a.clone();
        Arrays.parallelSort(d, 2, 5);
        System.out.println(Arrays.toString(c) + Arrays.toString(d) + Arrays.binarySearch(c, 1, 4, 9.5f) + " " + Arrays.binarySearch(c, 0, 1, 9.5f));
        Arrays.sort(c);
        Arrays.parallelSort(d);
        System.out.println(Arrays.toString(c) + Arrays.toString(d) + Arrays.binarySearch(c, 9.5f));
    }

    private static void doubles() {
        double[] a = {5, -3, 9.5, Double.NaN, -0.0};
        double[] b = {-3, 9.5, 0, -0.0};
        System.out.println(Arrays.equals(a, b) + " " + Arrays.equals(a, 1, 3, b, 0, 2) + " " + Arrays.equals(a, 1, 4, b, 0, 3) + " " + Arrays.equals(a, 1, 3, b, 0, 3));
        System.out.println(Arrays.mismatch(a, b) + " " + Arrays.mismatch(a, 1, 3, b, 0, 2) + " " + Arrays.mismatch(a, 1, 5, b, 0, 4) + " " + Arrays.mismatch(a, 1, 3, b, 0, 3));
        System.out.println(Arrays.compare(a, b) + " " + Arrays.compare(a, 1, 3, b, 0, 2) + " " + Arrays.compare(a, 1, 5, b, 0, 4) + " " + Arrays.compare(a, 1, 3, b, 0, 3));
        System.out.println(Arrays.toString(Arrays.copyOf(b, 6)) + Arrays.toString(Arrays.copyOfRange(a, 2, 4)) + Arrays.toString(Arrays.copyOfRange(a, 3, 7)));
        double[] c = a.clone();
        Arrays.sort(c, 1, 4);
        double[] d = a.clone();
        Arrays.parallelSort(d, 2, 5);
        System.out.println(Arrays.toString(c) + Arrays.toString(d) + Arrays.binarySearch(c, 1, 4, 9.5) + " " + Arrays.binarySearch(c, 0, 1, 9.5));
        Arrays.sort(c);
        Arrays.parallelSort(d);
        System.out.println(Arrays.toString(c) + Arrays.toString(d) + Arrays.binarySearch(c, 9.5));
    }
}
