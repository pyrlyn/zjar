package com.example;

/**
 * Arrays that several locals, stack slots and static fields share, and whose
 * last reference goes away in every way a method can drop one. The program
 * built with --opt none reports an array that is never freed, and the tests
 * run with freed memory overwritten, so an array that is freed too early
 * prints other numbers.
 */
public final class Main {
    static int[] kept;
    static final int[] table = {3, 1, 4, 1, 5, 9, 2, 6};
    static long[] longs = new long[2];

    private Main() {
    }

    static int[] range(int n) {
        int[] a = new int[n];
        for (int i = 0; i < a.length; i++) a[i] = i;
        return a;
    }

    static int sum(int[] a) {
        int s = 0;
        for (int x : a) s += x;
        return s;
    }

    // The parameter ends in the middle of the method.
    static int replaced(int[] a) {
        int before = sum(a);
        a = range(3);
        return before * 100 + sum(a);
    }

    // The stack still holds the old array when the local changes.
    static int overwritten(int[] a) {
        return a[1] + (a = range(4))[3] + a.length;
    }

    static int storedWhileOnStack(int[] a) {
        a[index(a = null)] = 7;
        return a == null ? 1 : 0;
    }

    static int index(int[] ignored) {
        return 1;
    }

    // A long takes the slots of two arrays.
    static long reused(int n) {
        long result = 0;
        if (n > 0) {
            int[] a = range(n);
            int[] b = range(n + 1);
            result = sum(a) + sum(b);
        }
        if (n > 1) {
            long wide = n;
            result += wide;
        }
        return result;
    }

    // One of two arrays reaches the end, and only on some paths.
    static int[] pick(int n) {
        int[] a = range(n);
        int[] b = range(n + 1);
        if (n > 4) return a;
        if (n > 2) {
            int[] c = n > 3 ? a : b;
            return c;
        }
        return n > 1 ? null : b;
    }

    static int[] reversed(int[] a) {
        for (int i = 0, j = a.length - 1; i < j; i++, j--) {
            int x = a[i];
            a[i] = a[j];
            a[j] = x;
        }
        return a;
    }

    static int chain(int depth, int[] a) {
        if (depth == 0) return sum(a);
        int[] next = new int[a.length + 1];
        for (int i = 0; i < a.length; i++) next[i] = a[i] + 1;
        return chain(depth - 1, next) + a.length;
    }

    static int fields() {
        kept = range(5);
        int[] old = kept;
        kept = kept;
        kept = new int[] {sum(kept), sum(old)};
        old[0] = 50;
        int result = sum(old) * 1000 + sum(kept);
        kept = null;
        longs = new long[] {result, longs[0]};
        return result;
    }

    // The loop leaves with an array in some locals and not in others.
    static int leave(int n) {
        for (int i = 0;; i++) {
            int[] a = new int[i + 1];
            a[i] = i;
            if (i == n) break;
            int[] b = a;
            if (b[i] == n - 1) continue;
            a = null;
        }
        return n;
    }

    static int select(int n) {
        int[] a = range(4);
        switch (n) {
            case 0:
                return a[0];
            case 1:
                a = null;
                break;
            case 2:
                a = range(9);
            default:
                a[1]++;
        }
        return a == null ? -1 : sum(a);
    }

    static void sort(int[] a) {
        for (int i = 1; i < a.length; i++) {
            int x = a[i];
            int j = i;
            while (j > 0 && a[j - 1] > x) {
                a[j] = a[j - 1];
                j--;
            }
            a[j] = x;
        }
    }

    static int primes(int limit) {
        boolean[] composite = new boolean[limit];
        int count = 0;
        for (int i = 2; i < limit; i++) {
            if (composite[i]) continue;
            count++;
            for (int j = 2 * i; j < limit; j += i) composite[j] = true;
        }
        return count;
    }

    static double dot(double[] a, double[] b) {
        double s = 0;
        for (int i = 0; i < a.length; i++) s += a[i] * b[i];
        return s;
    }

    public static void main(String[] args) {
        System.out.println(replaced(range(5)));
        System.out.println(overwritten(range(3)));
        System.out.println(storedWhileOnStack(range(3)));
        for (int i = 0; i < 3; i++) System.out.println(reused(i));
        for (int i = 0; i < 6; i++) {
            int[] a = pick(i);
            System.out.println(a == null ? -1 : sum(reversed(a)) + a.length * 1000);
        }
        System.out.println(chain(6, range(4)));
        System.out.println(fields());
        System.out.println(longs[0]);
        System.out.println(leave(5));
        for (int i = 0; i < 4; i++) System.out.println(select(i));
        sort(table);
        for (int x : table) System.out.println(x);
        System.out.println(primes(1000));
        System.out.println(dot(new double[] {1, 2, 3}, new double[] {0.5, 0.25, 0.125}));
        range(10);
    }
}
