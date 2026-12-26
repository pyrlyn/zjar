package com.example;

/** Ops, which Gen.java writes, inherits two default methods and declares none. Java throws an error when the call runs (JVMS 6.5). */
public final class Main {
    interface Source {
        default int next() {
            return 1;
        }
    }

    interface Other {
        default int next() {
            return 2;
        }
    }

    static int read(Source source) {
        return source.next();
    }

    public static void main(String[] args) {
        System.out.println(read(new Ops()));
    }
}
