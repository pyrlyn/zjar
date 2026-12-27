package com.example;

public final class Main {
    static final class Lock {
        int[] next;
        int[][] numbers;

        int guarded(int n) {
            synchronized (this) {
                if (n == 0) return 1;
                return n * guarded(n - 1);
            }
        }
    }

    static Lock lock = new Lock();
    static int entered;

    static Object entering(Object object) {
        entered++;
        return object;
    }

    static int early(int[] numbers) {
        int sum = 0;
        for (int n : numbers) {
            synchronized (numbers) {
                if (n == 0) continue;
                if (n < 0) break;
                sum += n;
            }
        }
        return sum;
    }

    static String thrown(Object object, int divisor) {
        try {
            synchronized (object) {
                synchronized (lock) {
                    return "value " + 6 / divisor;
                }
            }
        } catch (ArithmeticException e) {
            return e.getMessage();
        } finally {
            System.out.println("finally");
        }
    }

    static void nulls(Lock at, Lock[] all, int i) {
        try {
            synchronized (at) {
                System.out.println("not here");
            }
        } catch (NullPointerException e) {
            System.out.println(e.getMessage());
        }
        try {
            synchronized (lock.next) {
                System.out.println("not here");
            }
        } catch (NullPointerException e) {
            System.out.println(e.getMessage());
        }
        try {
            synchronized (all[i]) {
                System.out.println("not here");
            }
        } catch (NullPointerException e) {
            System.out.println(e.getMessage());
        }
        try {
            synchronized (entering(null)) {
                System.out.println("not here");
            }
        } catch (NullPointerException e) {
            System.out.println(e.getMessage());
        }
        try {
            synchronized (lock.numbers[1]) {
                System.out.println("not here");
            }
        } catch (NullPointerException e) {
            System.out.println(e.getMessage());
        }
    }

    public static void main(String[] args) {
        System.out.println(lock.guarded(40));
        System.out.println(early(new int[] {1, 2, 0, 3, -1, 9}));
        System.out.println(thrown("text", 2));
        System.out.println(thrown(new long[1], 0));
        lock.numbers = new int[2][];
        nulls(null, new Lock[2], 1);
        // The program loses its last reference to the locked object.
        Object object = new Object();
        synchronized (object) {
            object = null;
            System.out.println("still locked");
        }
        synchronized (entering(new Lock())) {
            System.out.println(entered);
        }
        try {
            throw new IllegalMonitorStateException("own");
        } catch (RuntimeException e) {
            System.out.println(e);
        }
    }
}
