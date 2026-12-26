package com.example;

/** The arguments are evaluated before the object is found to be null. */
public class Main {
    int[] link(long wide, Main other, int[][] rows, double d) {
        return rows[0];
    }

    static class Sub extends Main {
        @Override
        int[] link(long wide, Main other, int[][] rows, double d) {
            return rows[1];
        }
    }

    static Main make(int i) {
        System.out.println(i);
        return i == 0 ? new Main() : i == 1 ? new Sub() : null;
    }

    static int two(int i) {
        System.out.println(i);
        return 2;
    }

    public static void main(String[] args) {
        int[][] rows = {{4}, {5}};
        for (int i = 0; i < 3; i++) {
            Main object = make(i);
            System.out.println(object.link(two(i), object, rows, 1.5)[0]);
        }
    }
}
