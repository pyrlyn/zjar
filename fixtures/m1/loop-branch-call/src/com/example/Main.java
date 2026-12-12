package com.example;

// Milestone 1 acceptance fixture (plan.md section 2): a loop, both sides of a
// branch, locals, and a static call into another class. Uses only int
// arithmetic and System.out.println(int).
public class Main {
    public static void main(String[] args) {
        int sum = 0;
        for (int i = 0; i < 10; i++) {
            if (Util.isEven(i)) {
                sum += Util.square(i);
            } else {
                sum -= i;
            }
        }
        System.out.println(sum);
        System.out.println(Util.factorial(10));
    }
}
