package com.example;

/** Java 1.3: `finally` is a subroutine, and there are no constants for classes. */
public class Main {
    static int work(int n) {
        if (n < 0) throw new IllegalStateException("minus " + -n);
        if (n > 7) throw new IndexOutOfBoundsException("too large: " + n);
        return n * 10;
    }

    static void say(String text) {
        System.out.println("  " + text + " at line " + new Throwable().getStackTrace()[1].getLineNumber());
    }

    interface Task {
        Object run(int n);
    }

    static void each(String name, int from, int to, Task task) {
        for (int i = from; i <= to; i++) {
            System.out.println(name + " " + i);
            try {
                System.out.println("  = " + task.run(i));
            } catch (RuntimeException e) {
                System.out.println("  " + e + " at line " + e.getStackTrace()[1].getLineNumber());
            }
        }
    }

    public static void main(String[] args) {
        System.out.println(First.TEXT);
        each("one", 7, 8, new Task() {
            public Object run(int n) {
                return Finally.one(n);
            }
        });
        each("two", 3, 8, new Task() {
            public Object run(int n) {
                return Finally.two(n);
            }
        });
        each("left", 4, 8, new Task() {
            public Object run(int n) {
                return Finally.left(n);
            }
        });
        each("types", 0, 1, new Task() {
            public Object run(int n) {
                return Finally.types(n > 0);
            }
        });
        each("made", 0, 1, new Task() {
            public Object run(int n) {
                return Finally.made(n > 0);
            }
        });
    }
}
