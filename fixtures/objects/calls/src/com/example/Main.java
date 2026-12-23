package com.example;

import com.other.Louder;
import com.other.Square;

/** Which method a call runs, and the values that it passes and returns. */
public final class Main {
    /** In the package of Shape again, below a class of another one. */
    static class Rect extends Square {
        private final int height;

        Rect(int width, int height) {
            super(width);
            this.height = height;
        }

        @Override
        public int area(int scale) {
            return side * height * scale;
        }

        // Overrides both Shape.hidden and Square.hidden.
        @Override
        public int hidden() {
            return super.hidden() + 10;
        }

        @Override
        public boolean flag(byte b, char c) {
            return !super.flag(b, c);
        }
    }

    static final class Dot extends Shape {
        Dot() {
            super(2);
        }

        @Override
        public int area(int scale) {
            return scale;
        }

        @Override
        int hidden() {
            return 3;
        }

        // Not an override: the one in Shape is private.
        int secret() {
            return 9;
        }

        byte small() {
            return (byte) 300;
        }

        char letter() {
            return 'x';
        }

        short cut() {
            return (short) 70000;
        }

        float part() {
            return 0.5f;
        }

        double exact() {
            return -0.0;
        }

        int[] numbers(int n) {
            return n > 0 ? new int[n] : null;
        }

        void touch() {
            id++;
        }
    }

    /** No object of it is made, so its version is not one of the choices. */
    static class Unused extends Shape {
        Unused() {
            super(3);
        }

        @Override
        public native int area(int scale);
    }

    /** Calls itself through the subclass. */
    static class Counter {
        int calls;

        int down(int n) {
            calls++;
            return n == 0 ? calls : down(n - 1);
        }
    }

    static class Twice extends Counter {
        @Override
        int down(int n) {
            calls += 10;
            return super.down(n);
        }
    }

    static Shape pick(int i) {
        switch (i) {
            case 0:
                return new Square(4);
            case 1:
                return new Rect(2, 5);
            default:
                return new Dot();
        }
    }

    static int area(Shape shape, int scale) {
        return shape.area(scale);
    }

    static long wide(Shape shape, long a, double b, int c) {
        return shape.wide(a, b, c);
    }

    static boolean flag(Shape shape, byte b, char c) {
        return shape.flag(b, c);
    }

    static Shape next(Shape shape) {
        return shape.next();
    }

    static void all(Dot dot) {
        dot.touch();
        System.out.println(dot.secret());
        System.out.println(dot.id);
        System.out.println(dot.small());
        System.out.println((int) dot.letter());
        System.out.println(dot.cut());
        System.out.println(dot.part());
        System.out.println(dot.exact());
        System.out.println(dot.numbers(3).length);
        System.out.println(length(dot.numbers(0)));
    }

    static int length(int[] numbers) {
        return numbers == null ? -1 : numbers.length;
    }

    static int unused(Unused unused) {
        return unused == null ? -1 : unused.area(1);
    }

    public static void main(String[] args) {
        for (int i = 0; i < 3; i++) {
            Shape shape = pick(i);
            System.out.println(shape.id);
            System.out.println(area(shape, 2));
            System.out.println(shape.twice(3));
            System.out.println(shape.callHidden());
            System.out.println(shape.callSecret());
            System.out.println(wide(shape, 1L << 40, 2.5, i));
            System.out.println(flag(shape, (byte) -1, 'a') ? 1 : 0);
            System.out.println(flag(shape, (byte) 120, 'a') ? 1 : 0);
            System.out.println(area(next(next(shape)), 1));
            int[] counts = new int[1];
            for (int k = 0; k < 4; k++) shape = shape.swap(pick(k), counts);
            System.out.println(shape.id);
        }
        Square square = new Rect(1, 2);
        System.out.println(square.hidden());
        System.out.println(square.secret());
        System.out.println(square.next().hidden());
        System.out.println(new Loud().callHidden());
        System.out.println(new Louder().callHidden());
        all(new Dot());
        System.out.println(unused(null));
        Counter counter = new Twice();
        System.out.println(counter.down(4));
        System.out.println(new Counter().down(4));
    }
}
