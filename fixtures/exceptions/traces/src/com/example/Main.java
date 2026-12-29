package com.example;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.function.IntUnaryOperator;

/** Where exceptions come from, and how their traces look. */
public class Main {
    static class Mine extends RuntimeException {
        Mine(String message) {
            this(message, null);
        }

        Mine(String message, Throwable cause) {
            super(message, cause);
        }

        // Its frame is left out only at the top.
        static Mine make() {
            return new Mine("made");
        }
    }

    static class Maker extends Mine {
        static Mine inside;

        Maker() {
            super("outer");
            inside = new Mine("inner");
        }
    }

    static class Refilled extends Exception {
        @Override
        public synchronized Throwable fillInStackTrace() {
            return refill();
        }

        Throwable refill() {
            return super.fillInStackTrace();
        }
    }

    static class Quiet extends Exception {
        Quiet() {
            super("quiet", null, true, false);
        }
    }

    /** Two that are the cause of each other. */
    static class Circle extends Exception {
        static final Circle ONE = new Circle(), OTHER = new Circle();

        @Override
        public Throwable getCause() {
            return this == ONE ? OTHER : ONE;
        }
    }

    static class Failing {
        static int value = divide(0);
    }

    static class FailingWithError {
        static int value;

        static {
            if (value == 0) throw new AssertionError("initializer");
        }
    }

    interface Shape {
        int area(int by);

        default int twice(int by) {
            return area(by) + area(by);
        }
    }

    static class Square implements Shape {
        @Override
        public int area(int by) {
            return 4
                    / by;
        }
    }

    static int divide(int by) {
        return 1 / by;
    }

    static void wrap(int by) {
        try {
            divide(by);
        } catch (ArithmeticException e) {
            throw new Mine("wrapped", e);
        } finally {
            System.out.println("finally");
        }
    }

    static int down(int n) {
        if (n == 0) throw new IllegalStateException("deep");
        return down(n - 1) + 1;
    }

    static int even(int n) {
        return n == 0 ? divide(n) : odd(n - 1);
    }

    static int odd(int n) {
        return even(n - 1) + 1;
    }

    static void show(Throwable thrown) {
        StringWriter text = new StringWriter();
        thrown.printStackTrace(new PrintWriter(text, true));
        System.out.print(text);
        thrown.printStackTrace(System.out);
        thrown.printStackTrace();
    }

    int[] data;

    public static void main(String[] args) throws Exception {
        try {
            wrap(0);
        } catch (Mine e) {
            show(e);
            e.addSuppressed(new Quiet());
            Mine last = new Mine("suppressed", new Mine("cause", e.getCause()));
            last.addSuppressed(e.getCause());
            e.addSuppressed(last);
            show(e);
        }
        show(new Quiet());
        show(Mine.make());
        show(new Maker());
        show(Maker.inside);
        show(new Refilled());
        show(Circle.ONE);

        for (int i = 0; i < 2; i++) {
            try {
                Failing.value = i;
            } catch (Throwable t) {
                show(t);
            }
            try {
                FailingWithError.value = i;
            } catch (Throwable t) {
                show(t);
            }
        }

        Runnable run = () -> {
            throw new Mine("lambda");
        };
        try {
            run.run();
        } catch (Mine e) {
            show(e);
            e.fillInStackTrace();
            show(e);
        }
        IntUnaryOperator reference = Main::divide;
        try {
            reference.applyAsInt(0);
        } catch (ArithmeticException e) {
            show(e);
        }
        try {
            new Square().twice(0);
        } catch (ArithmeticException e) {
            show(e);
        }

        try {
            down(3);
        } catch (IllegalStateException e) {
            show(e);
        }
        try {
            even(4);
        } catch (ArithmeticException e) {
            show(e);
        }
        try {
            down(2000);
        } catch (IllegalStateException e) {
            StackTraceElement[] trace = e.getStackTrace();
            System.out.println(trace.length + " " + trace[1023]);
        }

        Object text = "x";
        int[] two = {1, 2};
        try {
            System.out.println(two[args.length + 2]);
        } catch (RuntimeException e) {
            show(e);
        }
        try {
            System.out.println((Integer) text);
        } catch (RuntimeException e) {
            show(e);
        }
        try {
            System.out.println(new Main().data.length);
        } catch (RuntimeException e) {
            show(e);
        }
        try {
            Object[] objects = new String[1];
            objects[0] = 1;
        } catch (RuntimeException e) {
            show(e);
        }
        try {
            two = new int[-1 - args.length];
        } catch (RuntimeException e) {
            show(e);
        }
        try {
            Integer.parseInt("one");
        } catch (RuntimeException e) {
            show(e);
        }
    }
}
