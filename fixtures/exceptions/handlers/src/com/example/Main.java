package com.example;

// try, catch and finally in one method: which handler runs, what the locals
// hold there, and that each way out releases what it no longer needs.
public class Main {
    static class Failure extends Exception {
        final int code;
        int[] data = {1, 2, 3};

        Failure(int code) {
            this.code = code;
        }
    }

    static class Special extends Failure {
        Special(int code) {
            super(code * 10);
        }
    }

    static int order(int which) {
        try {
            if (which == 0) throw new Special(1);
            if (which == 1) throw new Failure(2);
            if (which == 2) throw new IllegalStateException();
            if (which == 3) throw new AssertionError();
            return 0;
        } catch (Special e) {
            return e.code;
        } catch (Failure e) {
            return e.code + e.data[2];
        } catch (IllegalStateException | UnsupportedOperationException e) {
            return 100;
        } catch (Throwable e) {
            return 200;
        }
    }

    // Each instruction runs, also athrow and the handler's own.
    static int raise(RuntimeException e) {
        try {
            throw e;
        } catch (RuntimeException caught) {
            return 1;
        }
    }

    // The value of a local is the one at the throw, not the one at the start.
    static int locals(int limit) {
        int done = 0;
        int[] last = null;
        try {
            for (int i = 0; ; i++) {
                last = new int[i + 1];
                done += 10 / (limit - i);
                last[i] = done;
            }
        } catch (ArithmeticException e) {
            return done * 100 + last.length;
        }
    }

    static int log;

    static int finals(int which) {
        try {
            log = log * 10 + 1;
            if (which == 1) return log;
            if (which == 2) throw new IllegalArgumentException();
            log = log * 10 + 2;
        } finally {
            log = log * 10 + 3;
        }
        return log;
    }

    @SuppressWarnings("finally")
    static int swallow(int d) {
        try {
            return 1 / d;
        } finally {
            return 7;
        }
    }

    // break and continue leave through finally.
    static int loop(int n) {
        int sum = 0;
        for (int i = 0; i < n; i++) {
            int[] kept = {i};
            try {
                if (i % 3 == 1) continue;
                if (i == 7) break;
                if (i % 3 == 2) throw new Failure(i);
                sum += kept[0];
            } catch (Failure e) {
                sum += e.code * 100;
            } finally {
                sum += 10000;
            }
        }
        return sum;
    }

    static int nested(int which) {
        int trace = 0;
        try {
            try {
                if (which == 0) throw new Special(3);
                if (which == 1) throw new NoSuchElement();
                trace += 1;
            } catch (Failure e) {
                trace += 2;
                throw new IllegalStateException();
            } finally {
                trace += 4;
            }
        } catch (IllegalStateException e) {
            trace += 8;
        } catch (RuntimeException e) {
            trace += 16;
        }
        return trace;
    }

    static class NoSuchElement extends java.util.NoSuchElementException {
    }

    static Failure kept;

    static int rethrow() {
        try {
            try {
                throw new Failure(6);
            } catch (Failure e) {
                kept = e;
                e.data[0] = 9;
                throw e;
            }
        } catch (Failure e) {
            return (e == kept ? 1 : 0) + e.data[0];
        }
    }

    // A handler of this method that a loop comes back to.
    static int retry(int tries) {
        int n = 0;
        while (true) {
            try {
                n++;
                if (n < tries) throw new InterruptedException();
                return n;
            } catch (InterruptedException e) {
                n++;
            }
        }
    }

    static int wide(long a, double b, int d) {
        long x = a + 1;
        double y = b * 2;
        try {
            x += 5 / d;
            y += 1;
        } catch (ArithmeticException e) {
            x = -x;
        }
        return (int) (x + (long) y);
    }

    public static void main(String[] args) {
        for (int i = 0; i < 5; i++) System.out.println(order(i));
        System.out.println(raise(new NullPointerException()));
        for (int i = 0; i < 4; i++) System.out.println(locals(i));
        for (int i = 0; i < 3; i++) {
            log = 0;
            try {
                System.out.println(finals(i));
            } catch (IllegalArgumentException e) {
                System.out.println(-1);
            }
            System.out.println(log);
        }
        System.out.println(swallow(0));
        System.out.println(swallow(1));
        System.out.println(loop(5));
        System.out.println(loop(12));
        for (int i = 0; i < 3; i++) System.out.println(nested(i));
        System.out.println(rethrow());
        kept = null;
        System.out.println(retry(1));
        System.out.println(retry(6));
        System.out.println(wide(4, 2.5, 0));
        System.out.println(wide(4, 2.5, 2));
    }
}
