package com.example;

/** `invokevirtual` finds a method that only an interface of the class declares. */
public final class Main {
    interface Source {
        default int next() {
            return 1;
        }
    }

    abstract static class Base implements Source {
    }

    static final class One extends Base {
    }

    static int read(Base base) {
        return base.next();
    }

    public static void main(String[] args) {
        System.out.println(read(new One()));
    }
}
