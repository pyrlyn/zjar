package com.example;

import com.example.lib.Open;

// Which method a static call reaches and may reach: nestmates, a superclass,
// another package and a protected method.
public class Main extends Open {
    public static void main(String[] args) {
        System.out.println(Inner.plusSecret(2));
        System.out.println(Sub.inherited(5));
        System.out.println(Open.shared(7));
        System.out.println(guarded(9));
        System.out.println(isOdd(9) ? 1 : 0);
        System.out.println(isOdd(0) ? 1 : 0);
        System.out.println(isOdd(8) ? 1 : 0);
    }

    private static int secret() {
        return 40;
    }

    static boolean isOdd(int n) {
        return n == 0 ? false : isEven(n - 1);
    }

    static boolean isEven(int n) {
        return n == 0 ? true : isOdd(n - 1);
    }

    static class Inner {
        private static int plusSecret(int x) {
            return x + secret();
        }
    }

    static class Base {
        static int inherited(int x) {
            return x * 3;
        }
    }

    static class Sub extends Base {}
}
