package com.example;

// Integer edge cases from plan.md section 2: wrapping, masked shifts, signed
// comparisons. Division (open question 1) is deliberately not used.
public class Main {
    public static void main(String[] args) {
        int max = Integer.MAX_VALUE;
        int min = Integer.MIN_VALUE;
        System.out.println(max + 1);
        System.out.println(min - 1);
        System.out.println(max * 2);
        System.out.println(1 << 33);
        System.out.println(-1 >> 35);
        System.out.println(-1 >>> 60);
        System.out.println(min < max ? 1 : 0);
        System.out.println(-min);
    }
}
