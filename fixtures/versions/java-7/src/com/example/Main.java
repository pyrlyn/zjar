package com.example;

/** Java 7: private members of nested classes go through methods that javac adds. */
public class Main {
    interface Shape {
        double area();
    }

    enum Kind { SMALL, LARGE }

    private static int made;
    private int count = 3;

    private static class Square implements Shape, AutoCloseable {
        private final double side;

        private Square(double side) {
            this.side = side;
            made++;
        }

        @Override
        public strictfp double area() {
            return side * side;
        }

        @Override
        public void close() {
            System.out.println("close " + side);
        }
    }

    private class Counter {
        private int next() {
            return ++count;
        }
    }

    private static Kind kind(Shape shape) {
        return shape.area() > 10 ? Kind.LARGE : Kind.SMALL;
    }

    private static int number(String text) {
        switch (text) {
            case "one":
                return 1;
            case "Aa":
            case "BB":
                return 2;
            default:
                return 0;
        }
    }

    public static void main(String[] args) {
        try (Square square = new Square(1.5); Square large = new Square(4)) {
            for (Square it : new Square[] {square, large}) {
                switch (kind(it)) {
                    case SMALL:
                        System.out.println("small " + it.side);
                        break;
                    default:
                        System.out.println("large " + it.area());
                }
            }
        }
        System.out.println(made + " " + number("one") + number("Aa") + number("BB") + number("two"));
        Main main = new Main();
        Counter counter = main.new Counter();
        System.out.println(counter.next() + counter.next() + " " + main.count);
        Object text = "text";
        System.out.println(text.getClass() + " " + Counter.class.isMemberClass());
        try {
            Object[] kinds = Kind.values();
            kinds[0] = text;
        } catch (ArrayStoreException | ClassCastException e) {
            System.out.println(e);
        }
    }
}
