package com.example;

// zjar refuses idiv even when the divisor is nonzero (plan.md section 12).
public class Main {
    public static void main(String[] args) {
        System.out.println(div(8, 3));
    }

    static int div(int a, int b) {
        return a / b;
    }
}
