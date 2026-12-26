package com.example;

/** Constructors: their order, their arguments, and objects that are still being made. */
public final class Main {
    static int step;

    static int log(int v) {
        System.out.println(++step * 1000 + v);
        return v;
    }

    static class Base {
        static final int KIND = log(1);
        int base = log(2);
        final int given;

        Base() {
            this(log(3));
        }

        Base(int given) {
            this.given = given;
            log(4);
        }
    }

    static class Derived extends Base {
        static final int KIND = log(5);
        int own = log(6);
        final long wide;

        Derived(long wide) {
            this.wide = wide;
            log(7);
        }

        // The arguments of the other constructor come before anything else.
        Derived(boolean big, int v) {
            super(big ? log(8) : v > 3 ? log(9) : log(10));
            this.wide = big ? 1L << 33 : v;
            if (v == 5) return;
            own += log(11);
        }
    }

    static class Lazy {
        static final int KIND = log(12);
        final Base one;
        final Base two;

        Lazy(Base one, Base two) {
            this.one = one;
            this.two = two;
        }
    }

    // An object that its constructor hands out before it is finished.
    static class Early {
        static Early last;
        final int v;

        Early(int v) {
            last = this;
            log(last.v);
            this.v = v;
            log(last.v);
        }
    }

    static class Outer {
        static int first = 40;
        int held = first;

        // `javac` stores the outer object before it calls super().
        class Inner {
            int sum = held + 2;
        }
    }

    static int values(Derived d) {
        return log(d.base + d.given + d.own + (int) d.wide);
    }

    // Two objects that are not initialized are on the stack across the branches.
    static Lazy nested(boolean c, int v) {
        return new Lazy(c ? new Derived(v) : new Base(v > 2 ? v : -v), new Derived(!c, v));
    }

    static int depth(int n) {
        return n == 0 ? 0 : new Base(depth(n - 1) + 1).given;
    }

    static void unused() {
        new Base(20);
        new Derived(21L);
    }

    public static void main(String[] args) {
        log(0);
        Derived d = new Derived(30L);
        values(d);
        for (int v = 3; v < 6; v++) values(new Derived(v == 4, v));
        Lazy lazy = nested(true, 1);
        log(lazy.one.given + lazy.two.given);
        lazy = nested(false, 3);
        log(lazy.one.given + lazy.two.given);
        lazy = nested(false, 2);
        log(lazy.one.given + lazy.two.given);
        log(new Early(13).v);
        log(Early.last.v);
        log(new Outer().new Inner().sum);
        Outer.first = 50;
        log(new Outer().new Inner().sum);
        log(depth(6));
        unused();
        log(Base.KIND + Derived.KIND + Lazy.KIND);
    }
}
