package com.example;

// A class whose initializer throws can never be used after that (JVMS 5.5).
public class Main {
    static int zero;

    static class Bad {
        static int value = 5;
        static int fails = 1 / zero;

        static int get() {
            return value;
        }
    }

    static class Broken extends Error {
    }

    static class Throws {
        static {
            if (zero == 0) throw new Broken();
        }

        static void run() {
        }
    }

    static class Base {
        static int seen;

        static {
            log = log * 10 + 1;
            if (zero == 0) throw new UnsupportedOperationException();
        }
    }

    static class Derived extends Base {
        static int own = Main.zero + 2;

        static {
            log = log * 10 + 2;
        }
    }

    static class Good {
        static int value;

        static {
            try {
                value = 6 / zero;
            } catch (ArithmeticException e) {
                value = 9;
            }
        }
    }

    static int log;

    static int use(int which) {
        try {
            if (which == 0) return Bad.get();
            if (which == 1) return Bad.value;
            if (which == 2) {
                Bad.value = 1;
                return 1;
            }
            if (which == 3) return new Bad() == null ? 0 : 1;
            if (which == 4) {
                Throws.run();
                return 4;
            }
            if (which == 5) return Derived.own;
            if (which == 6) return new Derived() == null ? 0 : 1;
            if (which == 7) return Base.seen;
            return Good.value;
        } catch (ExceptionInInitializerError e) {
            return -1;
        } catch (NoClassDefFoundError e) {
            return -2;
        } catch (Broken e) {
            return -3;
        }
    }

    static class Leak {
        static int count = 41;
        int n = 8;

        static {
            Main.leaked = new Leak();
            zero = 1 / zero;
        }

        int again() {
            return new Leak().n;
        }

        int plain() {
            return n;
        }

        int shared() {
            return ++count;
        }

        int call() {
            return helper();
        }

        static int helper() {
            return 3;
        }
    }

    static Leak leaked;

    static int leak(int which) {
        try {
            if (which == 0) return new Leak().n;
            if (which == 1) return leaked.plain();
            if (which == 2) return leaked.shared();
            if (which == 3) return leaked.call();
            return leaked.again();
        } catch (LinkageError e) {
            return e instanceof ExceptionInInitializerError ? -1 : -2;
        }
    }

    public static void main(String[] args) {
        for (int i = 0; i < 9; i++) {
            System.out.println(use(i));
            System.out.println(use(i));
        }
        System.out.println(log);
        for (int i = 0; i < 5; i++) System.out.println(leak(i));
        leaked = null;
    }
}
