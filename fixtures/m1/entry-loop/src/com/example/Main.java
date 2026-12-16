package com.example;

// Loops whose head is the first instruction of the method, and joins with a
// value on the stack.
public class Main {
    public static void main(String[] args) {
        System.out.println(down(5));
        System.out.println(down(6));
        System.out.println(down(20));
        System.out.println(twice(3));
        // The nested loops below always pass the smaller argument first.
        System.out.println(pick(5, 3, 1));
        System.out.println(pick(5, 3, 6));
        for (int i = -2; i < 3; i++) {
            for (int j = 2; j > -3; j--) {
                if (i == j) continue;
                System.out.println(i < j ? pick(i, j, i ^ j) : pick(j, i, i | j));
            }
        }
    }

    static int down(int n) {
        while (n > 5) n -= 3;
        return n;
    }

    static int twice(int n) {
        do {
            n = n + n;
        } while (n < 100);
        return n;
    }

    static int pick(int a, int b, int c) {
        return a > b ? (b > c ? a - c : c) : (a == c ? b : a * c);
    }
}
