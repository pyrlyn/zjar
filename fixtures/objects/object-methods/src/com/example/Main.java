package com.example;

import java.io.PrintStream;

/** `equals`, `hashCode` and `toString` of `java.lang.Object` and of classes that override them. */
public class Main {
    interface Shape {
        default String shown() {
            return "[" + this.toString() + "]";
        }
    }

    interface Named {
        String toString();
    }

    static class Plain {
    }

    static class Point implements Shape, Named {
        final int x;
        final int y;

        Point(int x, int y) {
            this.x = x;
            this.y = y;
        }

        @Override
        public boolean equals(Object other) {
            if (super.equals(other)) return true;
            if (!(other instanceof Point)) return false;
            Point point = (Point) other;
            return x == point.x && y == point.y;
        }

        @Override
        public int hashCode() {
            return 31 * x + y;
        }

        @Override
        public String toString() {
            return "(" + x + ", " + y + ")";
        }
    }

    /** Has the `toString` of Object with its own `hashCode`. */
    static class Hashed {
        final int hash;

        Hashed(int hash) {
            this.hash = hash;
        }

        @Override
        public int hashCode() {
            return hash;
        }
    }

    static class Deep extends Point {
        Deep(int x) {
            super(x, x);
        }

        @Override
        public String toString() {
            return "deep " + super.toString() + " " + super.hashCode();
        }
    }

    static class Points {
        final Point[] all;

        Points(Point... all) {
            this.all = all;
        }

        @Override
        public String toString() {
            String text = "";
            for (Point point : all) text += ">" + point;
            return text;
        }
    }

    static boolean startsWith(String text, String start) {
        if (text.length() <= start.length()) return false;
        for (int i = 0; i < start.length(); i++) {
            if (text.charAt(i) != start.charAt(i)) return false;
        }
        return true;
    }

    /** The end of the text is another one in each run. */
    static void identity(Object object, String name) {
        String text = object.toString();
        System.out.println(startsWith(text, name + "@") ? name : text);
        System.out.println(text.equals(object.toString()));
        System.out.println(object.hashCode() == object.hashCode());
        System.out.println(object.hashCode() >= 0);
        System.out.println(object.equals(object));
        System.out.println(object.equals(null));
        System.out.println(object.equals(name));
    }

    static String describe(Object object) {
        return object.hashCode() + " " + object + " " + object.equals("abc");
    }

    static String named(Named named) {
        return named.toString() + named.hashCode() + named.equals(named);
    }

    static void nulls() {
        Object object = null;
        int[] ints = null;
        Named named = null;
        Hashed hashed = null;
        String[] strings = {null, "x"};
        try {
            object.toString();
        } catch (NullPointerException e) {
            System.out.println(e.getMessage());
        }
        try {
            ints.hashCode();
        } catch (NullPointerException e) {
            System.out.println(e.getMessage());
        }
        try {
            named.toString();
        } catch (NullPointerException e) {
            System.out.println(e.getMessage());
        }
        try {
            named.hashCode();
        } catch (NullPointerException e) {
            System.out.println(e.getMessage());
        }
        try {
            hashed.hashCode();
        } catch (NullPointerException e) {
            System.out.println(e.getMessage());
        }
        try {
            strings[1].equals(((Object) strings[0]).toString());
        } catch (NullPointerException e) {
            System.out.println(e.getMessage());
        }
    }

    public static void main(String[] args) {
        identity(new Object(), "java.lang.Object");
        identity(new Plain(), "com.example.Main$Plain");
        identity(new int[0], "[I");
        identity(new boolean[2][3], "[[Z");
        identity(new String[] {"a"}, "[Ljava.lang.String;");
        identity(new Point[1][1][], "[[[Lcom.example.Main$Point;");
        identity(args, "[Ljava.lang.String;");
        PrintStream out = System.out;
        System.out.println(out.equals(System.out));
        System.out.println(out.equals(System.err));

        // Both are there at once.
        Object one = new Object();
        Object two = new Object();
        System.out.println(one.hashCode() == two.hashCode());
        System.out.println(one.toString().equals(two.toString()));

        System.out.println(describe(new Point(3, 4)));
        System.out.println(describe(new Deep(5)));
        System.out.println(describe("abc"));
        System.out.println(describe(""));
        System.out.println(new Point(1, 2).equals(new Point(1, 2)));
        System.out.println(new Point(1, 2).equals(new Deep(1)));
        System.out.println(new Point(1, 1).equals(new Deep(1)));
        System.out.println(new Point(1, 2).shown());
        System.out.println(new Deep(2).shown());
        System.out.println(named(new Deep(7)));
        System.out.println(((Object) "text").toString() == "text");

        for (int hash : new int[] {0, 1, 0xabc, 0x7fffffff, 0x80000000, -1}) {
            System.out.println(new Hashed(hash).toString());
        }

        System.out.println(new Points(new Point(0, 0), new Deep(1), null, new Point(2, 2)).toString());

        Throwable thrown = new IllegalStateException("bad");
        Object same = thrown;
        System.out.println(same.toString());
        System.out.println(same.equals(thrown));
        try {
            int[] none = new int[-1];
        } catch (NegativeArraySizeException e) {
            same = e;
        }
        System.out.println(same.toString());
        nulls();
    }
}
