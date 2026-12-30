package com.example;

import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;

/** Java 6: class files that may lack the types where paths meet, as these do. */
public class Main {
    interface Named {
        String name();
    }

    abstract static class Shape {
        abstract double area();
    }

    static class Circle extends Shape implements Named, Runnable {
        @Override
        double area() {
            return 3;
        }

        @Override
        public String name() {
            return "circle";
        }

        @Override
        public void run() {
            System.out.println("run " + name());
        }
    }

    static class Square extends Shape implements Runnable, Named {
        final double side;

        Square(double side) {
            // Another constructor runs on each path.
            this(side > 2 ? "large" : side > 1 ? null : "small", side);
        }

        Square(String what, double side) {
            super();
            this.side = side;
            System.out.println(what);
        }

        @Override
        double area() {
            return side * side;
        }

        @Override
        public String name() {
            return "square";
        }

        @Override
        public void run() {
            System.out.println("run " + name() + side);
        }
    }

    static class Counted {
        static int alive;
        final int[] numbers;

        Counted(int size) {
            numbers = new int[size];
            alive++;
        }
    }

    static String describe(Object value) {
        String text;
        if (value == null) text = null;
        else if (value instanceof Shape) text = "shape " + ((Shape) value).area();
        else text = value.toString();
        return text == null ? "nothing" : text;
    }

    static long sum(int n) {
        long all = 0;
        double other = 0;
        for (int i = 0; i < n; i++) {
            // One slot has values of different types one after the other.
            if (i % 2 == 0) {
                long twice = 2L * i;
                all += twice;
            } else {
                double half = i / 2.0;
                other += half;
            }
            for (int j = i; j > 0; j /= 2) {
                float third = j;
                if (third > 100) break;
                all += (long) third;
            }
        }
        return all + (long) other;
    }

    static int number(String text) {
        int result = -1;
        for (int round = 0; round < 3; round++) {
            try {
                result = Integer.parseInt(text);
                if (result > 5) return result;
                text = null;
            } catch (NumberFormatException e) {
                result -= text == null ? 10 : text.length();
                text = "" + round;
            } finally {
                System.out.println("round " + round + " " + result);
            }
        }
        return result;
    }

    static int elements(boolean numbers, int at) {
        Object[] all = numbers ? new Integer[] {1, 2} : new String[] {"a", "bc"};
        try {
            all[at] = "x";
        } catch (ArrayStoreException e) {
            System.out.println(e.getMessage());
        } catch (ArrayIndexOutOfBoundsException e) {
            System.out.println(e.getMessage());
            return all.length;
        }
        return all[at].hashCode();
    }

    static Counted last(int n) {
        Counted last = null;
        while (n-- > 0) {
            Counted next = new Counted(n);
            synchronized (next) {
                if (last == null || last.numbers.length % 3 != 0) last = next;
            }
        }
        return last;
    }

    public static void main(String[] args) {
        for (int i = 0; i < 4; i++) {
            Shape shape = i % 2 == 0 ? new Circle() : new Square(i);
            System.out.println(describe(shape) + " " + describe(i == 3 ? null : i));
            ((Named) shape).name();
            Runnable run = i % 2 == 0 ? new Circle() : i == 1 ? new Square(1.5) : new Runnable() {
                @Override
                public void run() {
                    System.out.println("run " + this.getClass().getName());
                }
            };
            run.run();
            List<Integer> list = i < 2 ? new ArrayList<Integer>() : new LinkedList<Integer>();
            list.add(i);
            Comparable<?> either = i < 2 ? (Comparable<?>) "text" : Integer.valueOf(i);
            System.out.println(list + " " + either);
        }
        System.out.println(sum(1000));
        System.out.println(number("3") + " " + number("33") + " " + number("no"));
        System.out.println(elements(true, 0) + " " + elements(false, 1) + " " + elements(false, 2));
        System.out.println(last(100).numbers.length + " " + Counted.alive);
        try {
            Object[] none = args.length == 0 ? null : args;
            System.out.println(none[1]);
        } catch (NullPointerException e) {
            System.out.println(e.getMessage());
        }
    }
}
