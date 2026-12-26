package com.example;

/** An interface call on a null object, after its arguments are evaluated. */
public final class Main {
    interface Source {
        int next(int by, long more);
    }

    static final class One implements Source {
        public int next(int by, long more) {
            return by + (int) more;
        }
    }

    static Source pick(int i) {
        return i == 0 ? new One() : null;
    }

    static int tell(int i) {
        System.out.println(i);
        return i;
    }

    public static void main(String[] args) {
        for (int i = 0; i < 2; i++) {
            System.out.println(pick(i).next(tell(10 + i), tell(20 + i)));
        }
    }
}
