package com.example;

/** A call through an interface. */
public final class Main {
    interface Source {
        int next();
    }

    static final class One implements Source {
        public int next() {
            return 1;
        }
    }

    static int read(Source source) {
        return source.next();
    }

    public static void main(String[] args) {
        System.out.println(read(new One()));
    }
}
