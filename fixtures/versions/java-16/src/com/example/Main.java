package com.example;

/** Java 16: records and patterns. */
public class Main {
    record Point(int x, double y) {
        Point {
            if (x < 0) {
                throw new IllegalArgumentException("x " + x);
            }
        }
    }

    private static String describe(Object value) {
        if (value instanceof Point point && point.x() > 1) {
            return "far " + point.y;
        }
        return switch (value instanceof String text ? text.length() : -1) {
            case -1 -> "other " + value;
            case 0 -> "empty";
            default -> """
                    text of
                      several lines""";
        };
    }

    public static void main(String[] args) {
        System.out.println(describe(new Point(2, 0.5)));
        System.out.println(describe(new Point(1, -0.0)));
        System.out.println(describe(""));
        System.out.println(describe("abc"));
        System.out.println(new Point(3, 4).equals(new Point(3, 4)) + " " + Point.class.isRecord());
        try {
            new Point(-1, 0);
        } catch (IllegalArgumentException e) {
            System.out.println(e.getMessage());
        }
    }
}
