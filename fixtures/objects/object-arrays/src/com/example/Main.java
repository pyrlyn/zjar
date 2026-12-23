package com.example;

/** Arrays of objects: what they hold, their types and their counts. */
public final class Main {
    interface Shape {
        int area();
    }

    static class Square implements Shape {
        final int side;

        Square(int side) {
            this.side = side;
        }

        @Override
        public int area() {
            return side * side;
        }
    }

    static final class Oblong extends Square {
        final int other;

        Oblong(int side, int other) {
            super(side);
            this.other = other;
        }

        @Override
        public int area() {
            return side * other;
        }
    }

    /** Holds arrays of objects that do not lead back to it. */
    static final class Drawing {
        Shape[] shapes;
        Square[][] grid;
        static Square[] shared = {new Square(9), null};
    }

    static int total(Shape[] shapes) {
        int sum = 0;
        for (Shape shape : shapes) {
            if (shape != null) {
                sum += shape.area();
            }
        }
        return sum;
    }

    static Square swap(Square[] array, int i, Square next) {
        Square old = array[i];
        array[i] = next;
        return old;
    }

    static int store(Object[] array, Object value) {
        array[0] = value;
        return array.length;
    }

    static Square[] make(int n) {
        return new Square[n];
    }

    static Object pick(int i) {
        switch (i) {
            case 0:
                return new Square[1];
            case 1:
                return new Oblong[1];
            case 2:
                return new Shape[1];
            case 3:
                return new Square[2][3];
            case 4:
                return new Shape[2][];
            case 5:
                return new int[2][2];
            case 6:
                return new int[1];
            case 7:
                return new Square(1);
            default:
                return null;
        }
    }

    static int add(int bits, boolean bit) {
        return bits * 2 + (bit ? 1 : 0);
    }

    static int types(Object o) {
        int bits = 0;
        bits = add(bits, o instanceof Square[]);
        bits = add(bits, o instanceof Oblong[]);
        bits = add(bits, o instanceof Shape[]);
        bits = add(bits, o instanceof Object[]);
        bits = add(bits, o instanceof Square[][]);
        bits = add(bits, o instanceof Shape[][]);
        bits = add(bits, o instanceof Object[][]);
        bits = add(bits, o instanceof int[][]);
        bits = add(bits, o instanceof Drawing[]);
        return bits;
    }

    static int rows(int n) {
        Square[][] rows = new Square[n][2];
        rows[0][1] = new Oblong(2, 3);
        rows[1] = new Oblong[] {new Oblong(4, 5)};
        Square[][] outer = new Square[3][];
        outer[2] = rows[1];
        rows = null;
        return add(outer[2][0].area(), outer[0] instanceof Square[]);
    }

    static int cast(Object o) {
        return ((Shape[]) o).length;
    }

    static int draw() {
        Drawing drawing = new Drawing();
        drawing.shapes = new Shape[] {new Square(1), new Oblong(2, 5)};
        drawing.grid = new Square[][] {{new Square(3)}, Drawing.shared};
        Shape kept = drawing.grid[0][0];
        Shape[] shapes = drawing.shapes;
        drawing = null;
        return total(shapes) + kept.area();
    }

    public static void main(String[] args) {
        Square[] squares = make(3);
        System.out.println(total(squares));
        squares[0] = new Square(2);
        squares[2] = new Oblong(3, 4);
        System.out.println(total(squares));
        System.out.println(swap(squares, 0, squares[2]).area());
        System.out.println(squares[0] == squares[2] ? 1 : 0);
        System.out.println(swap(squares, 1, null) == null ? 1 : 0);
        System.out.println(total(squares));
        // The same object again, and only the array holds it.
        squares[0] = squares[0];
        squares[2] = null;
        squares[0] = squares[0];
        System.out.println(squares[0].area());
        System.out.println(store(squares, new Square(5)));
        System.out.println(squares[0].area());
        System.out.println(store(new Oblong[4], null));
        System.out.println(store(new int[5][], new int[1]));
        System.out.println(store(new Shape[6][], squares));
        for (int i = 0; i < 9; i++) {
            System.out.println(types(pick(i)));
        }
        System.out.println(rows(2));
        System.out.println(cast(squares));
        System.out.println(draw());
        System.out.println(total(Drawing.shared));
    }
}
