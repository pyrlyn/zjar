package com.example;

// Exceptions that leave a method: static, virtual and interface calls,
// constructors, and each type of result.
public class Main {
    static class Stop extends RuntimeException {
        final long at;

        Stop(long at) {
            this.at = at;
        }
    }

    interface Step {
        double run(int n, int[] log);

        default int twice(int n, int[] log) {
            return (int) (run(n, log) + run(n - 1, log));
        }
    }

    static class Down implements Step {
        public double run(int n, int[] log) {
            log[0]++;
            if (n == 0) throw new Stop(log[0]);
            return n + run(n - 1, log);
        }
    }

    static class Bounded implements Step {
        public double run(int n, int[] log) {
            if (n < 0) return 0.5;
            log[n]++;
            return n + run(n - 1, log);
        }
    }

    static class Part {
        final int[] data;
        int[] next;

        Part(int n) {
            data = new int[n];
        }

        Part(int n, int[] next) {
            this(n);
            this.next = next;
            if (data.length == 3) throw new Stop(n);
        }

        long total(long base) {
            if (base < 0) throw new IllegalArgumentException();
            return base + data.length;
        }

        float half(float x) {
            return x / (1 / data.length);
        }

        Part self(boolean fail) {
            if (fail) throw new UnsupportedOperationException();
            return this;
        }

        void check(int i) {
            data[i] = i;
        }
    }

    static int run(Step step, int n, int size) {
        int[] log = new int[size];
        try {
            return step.twice(n, log);
        } catch (Stop e) {
            return -(int) e.at;
        } catch (ArrayIndexOutOfBoundsException e) {
            return -1000 - log[0];
        }
    }

    static int make(int n) {
        try {
            return new Part(n, new int[1]).data.length;
        } catch (Stop e) {
            return -3;
        } catch (NegativeArraySizeException e) {
            return -4;
        }
    }

    // An object is on the stack, and arguments are ready, when it throws.
    static int pending(Part part, int d) {
        try {
            return sum(new int[] {1}, new Part(2), 6 / d, part.self(d == 2));
        } catch (ArithmeticException e) {
            return -1;
        } catch (UnsupportedOperationException e) {
            return -2;
        }
    }

    static int sum(int[] a, Part b, int c, Part d) {
        return a.length + b.data.length + c + d.data.length;
    }

    static int results(Part part, int which) {
        try {
            if (which == 0) return (int) part.total(5);
            if (which == 1) return (int) part.total(-5);
            if (which == 2) return (int) part.half(3);
            if (which == 3) part.check(1);
            if (which == 4) part.check(9);
            return part.data[1];
        } catch (IllegalArgumentException e) {
            return -1;
        } catch (ArithmeticException e) {
            return -2;
        } catch (IndexOutOfBoundsException e) {
            return -3;
        }
    }

    static int depth(int n) {
        Part local = new Part(n);
        if (n == 0) throw new Stop(77);
        return depth(n - 1) + local.data.length;
    }

    static void checked(int n) throws java.io.IOException {
        if (n > 1) throw new java.io.IOException();
        if (n > 0) throw new Error();
    }

    static int thrown(int n) {
        try {
            checked(n);
        } catch (java.io.IOException e) {
            return 1;
        } catch (Error e) {
            return 2;
        }
        return 3;
    }

    // Cannot throw by itself.
    static int passes(int n) {
        return depth(n);
    }

    static int through(int n) {
        try {
            return passes(n);
        } catch (Stop e) {
            return -8;
        }
    }

    public static void main(String[] args) {
        System.out.println(through(2));
        System.out.println(run(new Down(), 4, 1));
        System.out.println(run(new Bounded(), 2, 3));
        System.out.println(run(new Bounded(), 4, 3));
        System.out.println(make(2));
        System.out.println(make(3));
        System.out.println(make(-1));
        Part part = new Part(2);
        System.out.println(pending(part, 0));
        System.out.println(pending(part, 2));
        System.out.println(pending(part, 3));
        for (int i = 0; i < 6; i++) System.out.println(results(part, i));
        try {
            System.out.println(depth(50));
        } catch (Stop e) {
            System.out.println(e.at);
        }
        for (int i = 0; i < 3; i++) System.out.println(thrown(i));
    }
}
