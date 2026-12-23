package com.example;

/** Every kind of element at its limits, and references in every kind of local. */
public final class Main {
    private Main() {
    }

    static void single(int n) {
        int[] ints = new int[n];
        float[] floats = new float[n];
        ints[0] = Integer.MIN_VALUE;
        ints[n - 1] = Integer.MAX_VALUE;
        ints[n - 1] += 2;
        floats[0] = -0.0f;
        floats[n - 1] = Float.MIN_VALUE;
        floats[1] = 0.0f / floats[2];
        for (int i = 0; i < n; i++) {
            System.out.println(ints[i]);
            System.out.println(floats[i]);
        }
    }

    static void wide(int n) {
        long[] longs = new long[n];
        double[] doubles = new double[n];
        longs[0] = Long.MIN_VALUE;
        longs[n - 1]--;
        longs[1] = longs[2]++ + 5;
        doubles[0] = -0.0;
        doubles[n - 1] = Double.MAX_VALUE;
        doubles[1] = doubles[2] = 1e-310;
        for (int i = 0; i < n; i++) {
            System.out.println(longs[i]);
            System.out.println(doubles[i]);
        }
    }

    static int[] same(int[] a) {
        return a;
    }

    // The slots 0 to 4 and one after them.
    static int slots(int n) {
        int[] a = new int[n];
        int[] b = null;
        int[] c = same(a);
        long pad = n;
        int[] d = same(b);
        int result = a.length;
        if (a == c) result += 10;
        if (a != d) result += 100;
        if (b == null) result += 1000;
        if (c != null) result += 10000;
        if (b != d) result += 100000;
        return result + (int) pad;
    }

    // The array types have only Object in common.
    static int common(int n) {
        int[] ints = {n};
        double[] doubles = {n};
        Object o = n > 0 ? ints : doubles;
        Object p = n > 1 ? doubles : ints;
        return (o == p ? 1 : 0) + (o == null ? 2 : 0);
    }

    static byte[] literal() {
        return new byte[] {1, -2, 127, -128};
    }

    static boolean[] flags(int n) {
        boolean[] f = new boolean[n];
        f[n / 2] = true;
        f[0] |= f[n / 2];
        return f;
    }

    static int narrow(int n) {
        char[] c = {'a', '\uffff'};
        short[] s = {-1, 32767};
        s[1]++;
        c[1] += 2;
        byte[] b = literal();
        b[2]++;
        int sum = 0;
        for (byte x : b) sum = sum * 31 + x;
        for (boolean x : flags(n)) sum = sum * 2 + (x ? 1 : 0);
        return sum * 31 + c[0] * 7 + c[1] + s[0] * 3 + s[1];
    }

    public static void main(String[] args) {
        single(4);
        wide(4);
        System.out.println(slots(3));
        System.out.println(slots(0));
        for (int i = 0; i < 3; i++) System.out.println(common(i));
        System.out.println(narrow(5));
        int[] samples = {0, 1, 2, -1, -2, 127, 128, -129, 32768, 65535, 70000, 70001, Integer.MIN_VALUE};
        for (int x : samples) {
            System.out.println(Ops.storeZ(x));
            System.out.println(Ops.storeB(x));
            System.out.println(Ops.storeC(x));
            System.out.println(Ops.storeS(x));
        }
        System.out.println(Ops.wideLocals(0));
        System.out.println(Ops.wideLocals(7));
        System.out.println(Ops.compareOut());
    }
}
