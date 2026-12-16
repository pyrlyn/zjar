package com.example;

// Integer edge cases from plan.md section 2: wrapping, masked shifts, signed
// comparisons. Division and remainder require Java exception handling.
public class Main {
    public static void main(String[] args) {
        int max = Integer.MAX_VALUE;
        int min = Integer.MIN_VALUE;
        System.out.println(max + 1);
        System.out.println(min - 1);
        System.out.println(max * 2);
        // Helpers keep the shifts in the bytecode. javac folds a constant shift.
        System.out.println(shl(1, 33));
        System.out.println(shr(-1, 35));
        System.out.println(ushr(-1, 60));
        System.out.println(min < max ? 1 : 0);
        System.out.println(-min);
    }

    static int shl(int v, int s) {
        return v << s;
    }

    static int shr(int v, int s) {
        return v >> s;
    }

    static int ushr(int v, int s) {
        return v >>> s;
    }
}
