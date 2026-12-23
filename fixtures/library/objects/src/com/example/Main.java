package com.example;

import java.util.Objects;

/** The methods of Objects. */
public class Main {
    static class Point {
        final int x;

        Point(int x) {
            this.x = x;
        }

        @Override
        public boolean equals(Object other) {
            System.out.print("equals ");
            return other instanceof Point && ((Point) other).x == x;
        }

        @Override
        public int hashCode() {
            System.out.print("hash ");
            return Objects.hash(x, "point");
        }

        @Override
        public String toString() {
            return x < 0 ? null : "Point " + x;
        }
    }

    class Inner {
        final int size = 3;
    }

    static void fails(Object value, String message) {
        try {
            System.out.println(message == null ? Objects.requireNonNull(value) : Objects.requireNonNull(value, message));
        } catch (NullPointerException failure) {
            System.out.println(failure);
        }
    }

    static void other(Object value, Object instead) {
        try {
            System.out.println(Objects.requireNonNullElse(value, instead));
        } catch (NullPointerException failure) {
            System.out.println(failure);
        }
    }

    static String check(int kind, long a, long b, long length) {
        try {
            return "" + switch (kind) {
                case 0 -> Objects.checkIndex((int) a, (int) length);
                case 1 -> Objects.checkFromToIndex((int) a, (int) b, (int) length);
                case 2 -> Objects.checkFromIndexSize((int) a, (int) b, (int) length);
                case 3 -> Objects.checkIndex(a, length);
                case 4 -> Objects.checkFromToIndex(a, b, length);
                default -> Objects.checkFromIndexSize(a, b, length);
            };
        } catch (IndexOutOfBoundsException failure) {
            return failure.toString();
        }
    }

    public static void main(String[] args) {
        Object one = new Point(1);
        Object same = new Point(1);
        Object[] values = {null, one, same, new Point(2), "text", new String("text"), 7, 7L};
        for (Object a : values) {
            for (Object b : values) System.out.print(Objects.equals(a, b) + " ");
            System.out.println();
        }
        for (Object value : values) {
            System.out.println(Objects.hashCode(value) + " " + Objects.isNull(value) + Objects.nonNull(value) + " " + Objects.toString(value) + " " + Objects.toString(value, "none"));
        }
        System.out.println(Objects.toString(null, null) + Objects.toString(new Point(-1)) + Objects.toString(new Point(-1), "none"));
        System.out.println(Objects.hash() + " " + Objects.hash((Object[]) null) + " " + Objects.hash((Object) null) + " " + Objects.hash(1, 2L, 'c', null, 1.5, "end"));
        System.out.println(Objects.hash(values));

        fails("there", null);
        fails("there", "message");
        fails(null, null);
        fails(null, "message");
        try {
            Objects.requireNonNull(null, (String) null);
        } catch (NullPointerException failure) {
            System.out.println(failure.getMessage());
        }
        String text = Objects.requireNonNull("a string");
        System.out.println(text.length());
        other("first", "second");
        other(null, "second");
        other("first", null);
        other(null, null);

        Main outer = new Main();
        System.out.println(outer.new Inner().size);
        outer = null;
        try {
            System.out.println(outer.new Inner().size);
        } catch (NullPointerException failure) {
            System.out.println(failure);
        }

        long[] numbers = {0, 1, -1, 5, 6, Integer.MAX_VALUE, Integer.MIN_VALUE, Long.MAX_VALUE, Long.MIN_VALUE};
        for (int kind = 0; kind < 6; kind++) {
            for (long length : numbers) {
                for (long a : numbers) {
                    if (kind % 3 == 0) System.out.println(check(kind, a, 0, length));
                    else for (long b : numbers) System.out.println(check(kind, a, b, length));
                }
            }
        }
    }
}
