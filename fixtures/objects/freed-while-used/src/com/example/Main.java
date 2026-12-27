package com.example;

/**
 * What was read from a field or an array is still in use when the field or the
 * element that led to it changes, or when the object that had it is gone.
 */
public class Main {
    static final class Box {
        String text;
        Box next;
        int[] numbers;

        Box(String text, Box next) {
            this.text = text;
            this.next = next;
            this.numbers = new int[] {text.length(), 7};
        }

        String clear() {
            text = null;
            next = null;
            numbers = null;
            return "-";
        }

        int empty() {
            numbers = new int[] {-1, -1};
            return 1;
        }
    }

    static Box shared;

    static String made(int i) {
        return "made " + i;
    }

    static String drop() {
        shared = null;
        return "/";
    }

    static int first(int[] numbers, int[] others) {
        return numbers[0] * 100 + others[0];
    }

    static String both(Box a, Box b) {
        return a.text + "," + (b == null ? "none" : b.text);
    }

    static String fail(Object[] all) {
        all[0] = null;
        throw new IllegalStateException(made(9));
    }

    static String late(Box box) {
        try {
            return box.next.text.concat(fail(new Object[] {box.next = null}));
        } catch (IllegalStateException e) {
            return e.getMessage() + " " + box.next;
        }
    }

    static int missing(Box box) {
        try {
            return box.next.numbers[0] + box.next.next.next.numbers[0];
        } catch (NullPointerException e) {
            return -box.next.numbers[1];
        }
    }

    public static void main(String[] args) {
        for (int i = 1; i <= 2; i++) {
            Box box = new Box(made(i), new Box(made(10 * i), null));
            // A call changes the field.
            System.out.println(box.text.concat(box.clear()));
            box = new Box(made(i), new Box(made(20 * i), null));
            System.out.println(box.next.text.concat(box.clear()));
            box = new Box(made(i), null);
            System.out.println(box.numbers[box.empty()] + " " + box.numbers[0]);

            // A store does, between the read and the use.
            box = new Box(made(i), new Box(made(30 * i), null));
            System.out.println(both(box.next, box.next = null));
            System.out.println(both(box, box = null));
            int[][] rows = {{i, 2}, {3, 4}};
            System.out.println(first(rows[0], rows[0] = new int[] {5}));
            System.out.println(first(rows[1], rows[1] = rows[0]));

            // The object that had it was only on the stack.
            System.out.println(new Box(made(i), new Box(made(40 * i), null)).next.text.length());
            System.out.println(new Box(made(i), new Box(made(50 * i), null)).next.numbers[0]);
            System.out.println(new int[][] {{6 * i}, {7}}[0][0]);

            // A static field.
            shared = new Box(made(i), new Box(made(60 * i), null));
            System.out.println(shared.next.text.concat(drop()));
            shared = new Box(made(i), null);
            System.out.println(both(shared, shared = null));

            // With an exception on the way.
            System.out.println(late(new Box(made(i), new Box(made(70 * i), null))));
            System.out.println(missing(new Box(made(i), new Box(made(80 * i), null))));
        }
    }
}
