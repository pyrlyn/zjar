package com.example;

/** Records: components of every type, the methods that Java adds, and own ones. */
public final class Main {
    record Empty() {
    }

    record Point(int x, int y) {
        static int made;

        Point {
            made++;
            if (x < 0) {
                throw new IllegalArgumentException("x " + x);
            }
        }

        Point(int both) {
            this(both, both);
        }

        int sum() {
            return x + y();
        }
    }

    record All(boolean z, byte b, short s, char c, int i, long j, float f, double d, String text, Object any,
            int[] array, Point point, Integer box) {
    }

    record Floats(float f, double d) {
    }

    /** Says when it is asked. */
    record Loud(String name, int number) {
        @Override
        public boolean equals(Object other) {
            System.out.print("equals " + name + "; ");
            return other instanceof Loud && ((Loud) other).number == number;
        }

        @Override
        public int hashCode() {
            System.out.print("hashCode " + name + "; ");
            return number;
        }

        @Override
        public String toString() {
            System.out.print("toString " + name + "; ");
            return number == 0 ? null : name;
        }
    }

    record Three(Loud first, Loud second, Loud third) {
    }

    interface Shape {
        double area();
    }

    record Square(double side) implements Shape, Comparable<Square> {
        @Override
        public double area() {
            return side * side;
        }

        @Override
        public int compareTo(Square other) {
            return Double.compare(side, other.side);
        }
    }

    record Pair<A, B>(A left, B right) {
        @Override
        public String toString() {
            return "<" + left + ", " + right + ">";
        }
    }

    private record Hidden(String größe) {
    }

    private Main() {
    }

    static void compare(Object left, Object right) {
        System.out.println(left.equals(right) + " " + right.equals(left) + " " + (left.hashCode() == right.hashCode()));
    }

    public static void main(String[] args) {
        System.out.println(new Empty() + " " + new Empty().hashCode() + " " + new Empty().equals(new Empty()));
        Point point = new Point(3, -4);
        System.out.println(point + " " + point.x() + " " + point.sum() + " " + point.hashCode());
        System.out.println(new Point(7).equals(new Point(7, 7)) + " " + Point.made);
        compare(point, new Point(3, -4));
        compare(point, new Point(3, 4));
        compare(point, point);
        compare(point, new Empty());
        System.out.println(point.equals(null));
        try {
            new Point(-1);
        } catch (IllegalArgumentException e) {
            System.out.println(e.getMessage());
        }

        int[] array = {1};
        All all = new All(true, (byte) -1, (short) 300, 'x', 1 << 30, 1L << 40, 1.5f, -0.0, "text", 'o', array, point, 1000);
        String text = all.toString();
        System.out.println(text.replace(array.toString(), "ARRAY"));
        System.out.println(all.hashCode() - array.hashCode() * 31 * 31);
        compare(all, new All(true, (byte) -1, (short) 300, 'x', 1 << 30, 1L << 40, 1.5f, -0.0, "te" + args.length + "xt", 'o', array, point, 1000));
        compare(all, new All(true, (byte) -1, (short) 300, 'x', 1 << 30, 1L << 40, 1.5f, -0.0, "text", 'o', array, new Point(3, -4), 1000));
        compare(all, new All(true, (byte) -1, (short) 300, 'x', 1 << 30, 1L << 40, 1.5f, -0.0, "text", 'o', new int[] {1}, point, 1000));
        All nothing = new All(false, (byte) 0, (short) 0, '\0', 0, 0, 0, 0, null, null, null, null, null);
        System.out.println(nothing.toString().length() + " " + nothing.hashCode());
        compare(nothing, new All(false, (byte) 0, (short) 0, '\0', 0, 0, 0, 0, null, null, null, null, null));
        compare(nothing, new All(false, (byte) 0, (short) 0, '\0', 0, 0, 0, 0, null, "", null, null, null));
        compare(nothing, all);

        compare(new Floats(Float.NaN, Double.NaN), new Floats(Float.NaN, Double.NaN));
        compare(new Floats(0f, 0), new Floats(-0f, 0));
        compare(new Floats(0f, 0), new Floats(0f, -0.0));
        System.out.println(new Floats(1e10f, 1e-5));

        Three three = new Three(new Loud("a", 1), new Loud("b", 2), new Loud("c", 0));
        System.out.println(three);
        System.out.println(three.hashCode());
        System.out.println(three.equals(new Three(new Loud("a", 1), new Loud("b", 2), new Loud("c", 0))));
        System.out.println(three.equals(new Three(new Loud("a", 1), new Loud("b", 3), new Loud("c", 0))));

        Shape shape = new Square(1.5);
        System.out.println(shape + " " + shape.area() + " " + new Square(2).compareTo(new Square(3)));
        System.out.println(new Pair<>("l", 5) + " " + new Pair<>("l", 5).equals(new Pair<>("l", 5)));
        System.out.println(new Hidden("groß"));
        record Local(long id) {
        }
        System.out.println(new Local(9) + " " + new Local(9).hashCode() + " " + (shape instanceof Record));
        for (Class<?> c : new Class<?>[] {Local.class, Point.class, Main.class, Record.class}) {
            System.out.println(c + " " + c.isRecord() + " " + c.getSuperclass());
        }
        System.out.println(Wide.of(0, "end") + " " + Wide.of(3, null).hashCode());
        compare(Wide.of(1, "end"), Wide.of(1, "end"));
        compare(Wide.of(1, "end"), Wide.of(2, "end"));
        Record any = point;
        System.out.println(any.equals(new Point(3, -4)) + " " + any);
    }
}
