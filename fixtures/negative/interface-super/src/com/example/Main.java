package com.example;

/** `invokespecial` of a default method. */
public final class Main {
    interface Source {
        default int next() {
            return 1;
        }
    }

    static final class Two implements Source {
        public int next() {
            return Source.super.next() + 1;
        }
    }

    public static void main(String[] args) {
        System.out.println(new Two().next());
    }
}
