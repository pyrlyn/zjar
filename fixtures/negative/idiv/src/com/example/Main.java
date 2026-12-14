package com.example;

// idiv is refused in this stage (plan.md open question 1 is not decided).
public class Main {
    public static void main(String[] args) {
        System.out.println(div(8, 3));
    }

    static int div(int a, int b) {
        return a / b;
    }
}
