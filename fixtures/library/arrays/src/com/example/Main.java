package com.example;

import java.util.Arrays;
import java.util.Objects;

/** What java.util.Arrays does with arrays of every type. */
public final class Main {
    private static final class Point implements Comparable<Point> {
        final int x;

        Point(int x) {
            this.x = x;
        }

        @Override
        public boolean equals(Object other) {
            System.out.println(this + " equals " + other);
            return other instanceof Point && ((Point) other).x == x;
        }

        @Override
        public int hashCode() {
            System.out.println("hash of " + this);
            return x;
        }

        @Override
        public String toString() {
            return "P" + x;
        }

        @Override
        public int compareTo(Point other) {
            return Integer.compare(x, other.x);
        }
    }

    public static void main(String[] args) {
        booleans();
        bytes();
        chars();
        shorts();
        ints();
        longs();
        floats();
        doubles();
        objects();
        deep();
        generators();
        copies();
        lifetimes();
    }

    private static void booleans() {
        boolean[] a = {true, false, true};
        boolean[] b = Arrays.copyOf(a, 5);
        System.out.println(Arrays.toString(a) + Arrays.toString(b) + Arrays.toString(new boolean[0]) + Arrays.toString((boolean[]) null));
        System.out.println(Arrays.hashCode(a) + " " + Arrays.hashCode(b) + " " + Arrays.hashCode((boolean[]) null));
        System.out.println(Arrays.equals(a, b) + " " + Arrays.equals(a, 0, 3, b, 0, 3) + " " + Arrays.equals(a, a.clone()) + " " + Arrays.equals(a, null));
        System.out.println(Arrays.mismatch(a, b) + " " + Arrays.compare(a, b) + " " + Arrays.compare(a, 1, 2, a, 0, 1) + " " + Arrays.compare(a, 0, 1, a, 1, 2));
        Arrays.fill(b, 1, 4, true);
        System.out.println(Arrays.toString(b) + Arrays.toString(Arrays.copyOfRange(b, 3, 8)));
        Arrays.fill(b, false);
        System.out.println(Arrays.toString(b));
    }

    private static void bytes() {
        byte[] a = {3, -128, 127, 0, -1};
        byte[] sorted = a.clone();
        Arrays.sort(sorted);
        System.out.println(Arrays.toString(a) + Arrays.toString(sorted) + Arrays.hashCode(a) + " " + Arrays.toString((byte[]) null));
        for (int key = -129; key < 129; key += 32) System.out.print(Arrays.binarySearch(sorted, (byte) key) + " ");
        System.out.println(Arrays.binarySearch(sorted, 1, 3, (byte) 127));
        System.out.println(Arrays.compare(a, sorted) + " " + Arrays.compareUnsigned(a, sorted) + " " + Arrays.compareUnsigned(a, 1, 2, a, 2, 3) + " " + Arrays.compare(a, 1, 2, a, 2, 3));
        System.out.println(Arrays.mismatch(a, sorted) + " " + Arrays.mismatch(a, 1, 3, a, 1, 4) + " " + Arrays.mismatch(a, a) + " " + Arrays.equals(a, sorted));
        Arrays.fill(a, 2, 4, (byte) -7);
        System.out.println(Arrays.toString(a) + Arrays.toString(Arrays.copyOf(a, 2)) + Arrays.toString(Arrays.copyOfRange(a, 4, 7)));
        Arrays.fill(a, (byte) 200);
        Arrays.parallelSort(a);
        System.out.println(Arrays.toString(a));
    }

    private static void chars() {
        char[] a = "hello, \uffff world \u0416".toCharArray();
        char[] sorted = a.clone();
        Arrays.sort(sorted, 2, 12);
        System.out.println(Arrays.toString(a) + Arrays.toString(sorted) + Arrays.hashCode(a) + Arrays.toString((char[]) null));
        Arrays.parallelSort(sorted);
        System.out.println(new String(sorted) + Arrays.binarySearch(sorted, 'o') + Arrays.binarySearch(sorted, '\u0415') + " " + Arrays.binarySearch(sorted, 3, 9, 'z'));
        System.out.println(Arrays.compare(a, sorted) + " " + Arrays.compare(a, 7, 8, a, 0, 1) + " " + Arrays.mismatch(a, a.clone()) + " " + Arrays.equals(a, 2, 4, a, 3, 5));
        Arrays.fill(a, 1, 3, '-');
        System.out.println(new String(a) + new String(Arrays.copyOf(a, 4)) + Arrays.toString(Arrays.copyOf(new char[] {'x'}, 2)));
        Arrays.fill(a, '*');
        System.out.println(a);
    }

    private static void shorts() {
        short[] a = {300, -32768, 32767, 0, -1, 300};
        short[] sorted = a.clone();
        Arrays.sort(sorted);
        System.out.println(Arrays.toString(a) + Arrays.toString(sorted) + Arrays.hashCode(a) + " " + Arrays.binarySearch(sorted, (short) 5));
        System.out.println(Arrays.compare(a, sorted) + " " + Arrays.compareUnsigned(sorted, a) + " " + Arrays.compareUnsigned(a, 1, 3, a, 2, 4) + " " + Arrays.mismatch(a, sorted));
        Arrays.fill(a, 0, 0, (short) 9);
        Arrays.fill(a, 5, 6, (short) 9);
        System.out.println(Arrays.toString(a) + Arrays.equals(a, sorted) + Arrays.toString(Arrays.copyOfRange(a, 1, 1)));
        Arrays.fill(a, (short) 70000);
        System.out.println(Arrays.toString(a));
    }

    private static void ints() {
        int[] a = {5, Integer.MIN_VALUE, 3, Integer.MAX_VALUE, -1, 3};
        int[] sorted = Arrays.copyOf(a, a.length);
        Arrays.sort(sorted);
        System.out.println(Arrays.toString(a) + Arrays.toString(sorted) + Arrays.hashCode(a) + " " + Arrays.toString((int[]) null) + Arrays.hashCode(new int[0]));
        for (int key : new int[] {Integer.MIN_VALUE, -2, 4, 5, Integer.MAX_VALUE}) System.out.print(Arrays.binarySearch(sorted, key) + " ");
        // Not sorted, so only the steps of the search decide.
        for (int key : a) System.out.print(Arrays.binarySearch(a, key) + " ");
        System.out.println(Arrays.binarySearch(sorted, 2, 2, 7));
        System.out.println(Arrays.compare(a, sorted) + " " + Arrays.compareUnsigned(a, sorted) + " " + Arrays.compare(a, 1, 2, a, 0, 1) + " " + Arrays.compareUnsigned(a, 1, 2, a, 0, 1));
        System.out.println(Arrays.compare(a, null) + " " + Arrays.compare((int[]) null, a) + " " + Arrays.compare((int[]) null, null) + " " + Arrays.compare(a, new int[] {5}) + " " + Arrays.mismatch(new int[0], a));
        Arrays.sort(a, 1, 4);
        System.out.println(Arrays.toString(a));
        Arrays.fill(a, 1, 3, 8);
        System.out.println(Arrays.toString(a) + Arrays.equals(a, 1, 2, a, 2, 3) + Arrays.equals(a, 1, 2, a, 2, 4));
        int[] many = new int[5000];
        for (int i = 0, v = 1; i < many.length; i++) many[i] = v = v * 1103515245 + 12345;
        int[] parallel = many.clone();
        Arrays.sort(many);
        Arrays.parallelSort(parallel);
        System.out.println(Arrays.hashCode(many) + " " + Arrays.equals(many, parallel));
    }

    private static void longs() {
        long[] a = {5L << 40, Long.MIN_VALUE, 3, Long.MAX_VALUE, -1};
        long[] sorted = a.clone();
        Arrays.sort(sorted);
        System.out.println(Arrays.toString(a) + Arrays.toString(sorted) + Arrays.hashCode(a) + " " + Arrays.binarySearch(sorted, 4L) + Arrays.binarySearch(sorted, 0, 5, -1L));
        System.out.println(Arrays.compare(a, sorted) + " " + Arrays.compareUnsigned(sorted, a) + " " + Arrays.compareUnsigned(a, 4, 5, a, 1, 2) + " " + Arrays.mismatch(a, 0, 2, a, 0, 2));
        Arrays.fill(a, 1, 3, 1L << 33);
        System.out.println(Arrays.toString(a) + Arrays.toString(Arrays.copyOf(a, 6)) + Arrays.toString(Arrays.copyOfRange(a, 4, 6)));
        Arrays.fill(a, -9L);
        System.out.println(Arrays.toString(a) + Arrays.equals(a, sorted));
    }

    private static void floats() {
        float nan = Float.intBitsToFloat(0x7fc00001);
        float[] a = {1.5f, nan, -0.0f, 0.0f, Float.NEGATIVE_INFINITY, Float.NaN, -2f, 1e10f};
        float[] sorted = a.clone();
        Arrays.sort(sorted);
        System.out.println(Arrays.toString(a) + Arrays.toString(sorted) + Arrays.hashCode(a));
        System.out.println(Arrays.binarySearch(sorted, 0f) + " " + Arrays.binarySearch(sorted, -0f) + " " + Arrays.binarySearch(sorted, Float.NaN) + " " + Arrays.binarySearch(sorted, 0, 3, 7f));
        System.out.println(Arrays.equals(new float[] {nan}, new float[] {Float.NaN}) + " " + Arrays.equals(new float[] {0f}, new float[] {-0f}) + " " + Arrays.compare(new float[] {0f}, new float[] {-0f}) + " " + Arrays.mismatch(a, 1, 2, a, 5, 6));
        Arrays.fill(a, 0, 2, 0.1f);
        System.out.println(Arrays.toString(Arrays.copyOfRange(a, 1, 3)));
        Arrays.fill(a, 3);
        System.out.println(Arrays.toString(a));
    }

    private static void doubles() {
        double nan = Double.longBitsToDouble(0x7ff8000000000001L);
        double[] a = {1.5, nan, -0.0, 0.0, Double.NEGATIVE_INFINITY, Double.NaN, -2, 1e300, Double.MIN_VALUE};
        double[] sorted = a.clone();
        Arrays.parallelSort(sorted);
        System.out.println(Arrays.toString(a) + Arrays.toString(sorted) + Arrays.hashCode(a));
        System.out.println(Arrays.binarySearch(sorted, 0.0) + " " + Arrays.binarySearch(sorted, -0.0) + " " + Arrays.binarySearch(sorted, nan) + " " + Arrays.binarySearch(sorted, 0, 3, 7.0));
        System.out.println(Arrays.equals(new double[] {nan}, new double[] {Double.NaN}) + " " + Arrays.equals(new double[] {0.0}, new double[] {-0.0}) + " " + Arrays.compare(new double[] {Double.NaN}, new double[] {1}) + " " + Arrays.mismatch(a, sorted));
        Arrays.fill(a, 0, 2, 0.1);
        System.out.println(Arrays.toString(Arrays.copyOfRange(a, 1, 3)) + Arrays.equals(a, a.clone()));
        Arrays.fill(a, 1.0 / 3);
        System.out.println(Arrays.toString(a));
    }

    private static void objects() {
        Point[] a = {new Point(1), null, new Point(3)};
        Point[] b = {new Point(1), null, new Point(4), null};
        System.out.println(Arrays.toString(a) + Arrays.toString(new Object[0]) + Arrays.toString((Object[]) null));
        System.out.println(Arrays.hashCode(a) + " " + Arrays.hashCode(new Object[0]) + " " + Arrays.hashCode((Object[]) null));
        System.out.println(Arrays.equals(a, b) + " " + Arrays.equals(a, Arrays.copyOf(b, 3)) + " " + Arrays.equals(a, a) + " " + Arrays.equals(a, null) + " " + Arrays.equals(null, (Object[]) null));
        System.out.println(Arrays.equals(a, 0, 2, b, 0, 2) + " " + Arrays.equals(a, 0, 1, b, 0, 2) + " " + Arrays.equals(a, 1, 2, b, 3, 4) + " " + Arrays.equals(a, 2, 3, b, 1, 2));
        Object[] copy = Arrays.copyOf(a, 5);
        System.out.println(copy.getClass() + Arrays.toString(copy) + Arrays.toString(Arrays.copyOfRange(b, 2, 6)) + Arrays.toString(Arrays.copyOf(b, 0)));
        Arrays.fill(copy, 1, 3, new Point(7));
        System.out.println(Arrays.toString(copy) + (copy[1] == copy[2]));
        Arrays.fill(copy, null);
        System.out.println(Arrays.toString(copy));
        Point[] sorted = {new Point(1), new Point(3), new Point(5)};
        for (int x = 0; x < 7; x++) System.out.print(Arrays.binarySearch(sorted, new Point(x)) + " ");
        for (int x = 0; x < 7; x++) System.out.print(Arrays.binarySearch(sorted, 1, 3, new Point(x), (p, q) -> p.x - q.x) + " ");
        System.out.println(Arrays.binarySearch(new String[] {"b", "D", "f"}, "d", String.CASE_INSENSITIVE_ORDER) + " " + Arrays.binarySearch(new String[] {"b", "d", "f"}, 0, 2, "z"));
    }

    private static void deep() {
        Object[] a = {1, "two", null, new int[] {1, 2}, new Object[] {new boolean[1], new String[] {"x", null}, new byte[] {1}}, new char[] {'c'},
            new short[] {4}, new long[] {5}, new float[] {6}, new double[][] {{7}, null, {}}};
        Object[] b = Arrays.copyOf(a, a.length);
        b[3] = new int[] {1, 2};
        b[4] = new Object[] {new boolean[1], new String[] {"x", null}, new byte[] {1}};
        b[9] = new double[][] {{7}, null, {}};
        System.out.println(Arrays.deepToString(a));
        System.out.println(Arrays.deepToString(null) + Arrays.deepToString(new int[2][3]) + Arrays.deepToString(new Object[0]));
        System.out.println(Arrays.deepHashCode(a) + " " + Arrays.deepHashCode(b) + " " + Arrays.deepHashCode(null) + " " + Arrays.deepHashCode(new int[2][2]));
        System.out.println(Arrays.deepEquals(a, b) + " " + Arrays.equals(a, b) + " " + Arrays.deepEquals(a, null) + " " + Arrays.deepEquals(null, null));
        b[4] = new Object[] {new boolean[1], new String[] {"x", ""}, new byte[] {1}};
        System.out.println(Arrays.deepEquals(a, b) + " " + Arrays.deepEquals(new Object[] {new int[1]}, new Object[] {new long[1]}) + " " + Arrays.deepEquals(new Object[] {new int[1]}, new Object[] {new Object[1]}));
        System.out.println(Arrays.deepEquals(new Object[] {null}, new Object[] {1}) + " " + Arrays.deepEquals(new Object[] {1}, new Object[] {null}) + " " + Arrays.deepEquals(new int[1][1], new int[1][2]) + " " + Arrays.deepEquals(new int[1][1], new int[2][1]));
        System.out.println(Objects.deepEquals(a, a) + " " + Objects.deepEquals(new int[] {1}, new int[] {1}) + " " + Objects.deepEquals(null, a) + " " + Objects.deepEquals(a, null) + " " + Objects.deepEquals("s", "s") + " " + Objects.deepEquals(null, null));
        System.out.println(Objects.deepEquals(new Object[] {new Point(1)}, new Object[] {new Point(2)}));
        Object[] outer = {1, null, null};
        Object[] inner = {outer, 2, null};
        outer[1] = inner;
        outer[2] = outer;
        inner[2] = inner;
        System.out.println(Arrays.deepToString(outer) + Arrays.deepToString(inner));
        outer[1] = null;
        outer[2] = null;
        inner[2] = null;
        // The same array twice, but never inside itself.
        System.out.println(Arrays.deepToString(new Object[] {inner, inner, new Object[] {inner}}));
    }

    private static void generators() {
        int[] a = new int[4];
        Arrays.setAll(a, i -> i * i);
        long[] b = new long[3];
        Arrays.setAll(b, i -> (long) i << 33);
        double[] c = new double[3];
        Arrays.setAll(c, i -> 1.0 / i);
        String[] d = new String[3];
        Arrays.setAll(d, i -> "s" + i);
        System.out.println(Arrays.toString(a) + Arrays.toString(b) + Arrays.toString(c) + Arrays.toString(d));
        Arrays.parallelSetAll(a, i -> -i);
        Arrays.parallelSetAll(b, i -> -i);
        Arrays.parallelSetAll(c, i -> -i);
        Arrays.parallelSetAll(d, i -> d[i] + i);
        System.out.println(Arrays.toString(a) + Arrays.toString(b) + Arrays.toString(c) + Arrays.toString(d));
        Arrays.setAll(a, i -> i == 0 ? 1 : 2 * a[i - 1]);
        System.out.println(Arrays.toString(a));
    }

    private static void copies() {
        int[] a = {0, 1, 2, 3, 4, 5, 6};
        System.arraycopy(a, 0, a, 2, 4);
        System.out.println(Arrays.toString(a));
        System.arraycopy(a, 3, a, 1, 4);
        System.out.println(Arrays.toString(a));
        System.arraycopy(a, 7, new int[0], 0, 0);
        double[] d = new double[3];
        System.arraycopy(new double[] {1, 2, 3}, 1, d, 0, 2);
        System.out.println(Arrays.toString(d));
        Object[] o = {new Point(1), new Point(2), new Point(3), null};
        System.arraycopy(o, 0, o, 1, 3);
        System.out.println(Arrays.toString(o));
        System.arraycopy(o, 1, o, 0, 3);
        System.out.println(Arrays.toString(o));
        Point[] p = new Point[3];
        System.arraycopy(o, 0, p, 0, 3);
        System.arraycopy(p, 1, o, 3, 1);
        System.out.println(Arrays.toString(p) + Arrays.toString(o));
        int[][] rows = {{1}, {2}, {3}};
        System.arraycopy(rows, 0, rows, 1, 2);
        rows[0][0] = 9;
        System.out.println(Arrays.deepToString(rows));
    }

    /** At --opt none, each object that stays or goes too early is found. */
    private static void lifetimes() {
        Object[] a = new Object[40];
        for (int round = 0; round < 3; round++) {
            for (int i = 0; i < a.length; i++) a[i] = new Point(i * 7 % 40);
            Arrays.sort(a);
            Object[] half = Arrays.copyOfRange(a, 20, 60);
            Arrays.fill(a, 0, 10, half[0]);
            System.arraycopy(half, 0, a, 5, 30);
            System.out.println(Arrays.toString(a));
        }
    }
}
