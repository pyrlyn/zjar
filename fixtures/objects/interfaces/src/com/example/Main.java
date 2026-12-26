package com.example;

import com.other.Base;
import com.other.Meter;

/** Calls through interfaces: implementations, default methods, `super` and static methods. */
public final class Main {
    interface Shape {
        int area(int scale);

        default int twice(int scale) {
            return 2 * area(scale);
        }
    }

    interface Solid extends Shape {
        long volume(long height, double factor);

        @Override
        default int twice(int scale) {
            return Shape.super.twice(scale) + 1000;
        }

        static int count() {
            return 6;
        }
    }

    interface Labeled {
        default int twice(int scale) {
            return -scale;
        }

        private int hidden(int n) {
            return n + twice(n);
        }

        private static int offset() {
            return 100;
        }

        default int label() {
            return hidden(7) + offset();
        }
    }

    static class Square implements Shape {
        final int side;

        Square(int side) {
            this.side = side;
        }

        @Override
        public int area(int scale) {
            return side * side * scale;
        }
    }

    /** The method comes from the superclass, the other default from the more specific interface. */
    static final class Cube extends Square implements Solid {
        Cube(int side) {
            super(side);
        }

        @Override
        public long volume(long height, double factor) {
            return (long) (area(1) * height * factor);
        }
    }

    /** Two unrelated defaults: the class has to choose. */
    static final class Tag implements Shape, Labeled {
        @Override
        public int area(int scale) {
            return scale + 3;
        }

        @Override
        public int twice(int scale) {
            return Shape.super.twice(scale) * 10 + Labeled.super.twice(scale);
        }
    }

    /** Declares nothing of its interface. */
    abstract static class Partial implements Shape {
        int both(int scale) {
            return area(scale) + twice(scale);
        }
    }

    static final class Full extends Partial {
        @Override
        public int area(int scale) {
            return 40 + scale;
        }

        @Override
        public int twice(int scale) {
            return super.twice(scale) + 1;
        }
    }

    /** The superclass does not know the interface, whose method it implements. */
    static final class Late extends Base implements Shape {
    }

    static int area(Shape shape, int scale) {
        return shape.area(scale);
    }

    static int twice(Shape shape, int scale) {
        return shape.twice(scale);
    }

    static long volume(Solid solid, long height, double factor) {
        return solid.volume(height, factor);
    }

    static int solidTwice(Solid solid) {
        return solid.twice(5);
    }

    static int label(Labeled labeled) {
        return labeled.label();
    }

    static int partial(Partial partial, int scale) {
        return partial.area(scale) + partial.both(scale);
    }

    static Shape pick(int i) {
        switch (i) {
            case 0:
                return new Square(3);
            case 1:
                return new Cube(4);
            case 2:
                return new Tag();
            case 3:
                return new Full();
            default:
                return new Late();
        }
    }

    public static void main(String[] args) {
        for (int i = 0; i < 5; i++) {
            Shape shape = pick(i);
            System.out.println(area(shape, 2));
            System.out.println(twice(shape, 2));
            System.out.println(area(pick(i), i));
        }
        Cube cube = new Cube(3);
        System.out.println(volume(cube, 5L, 1.5));
        System.out.println(solidTwice(cube));
        System.out.println(cube.twice(1));
        System.out.println(label(new Tag()));
        System.out.println(partial(new Full(), 3));
        System.out.println(Solid.count());
        // Only the static method initializes the interface.
        Meter meter = new Quiet();
        System.out.println(meter.read());
        System.out.println(Meter.start());
        System.out.println(Meter.start());
    }

    static final class Quiet implements Meter {
        @Override
        public int read() {
            return 8;
        }
    }
}
