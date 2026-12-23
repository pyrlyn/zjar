package com.example;

/** Ops, which Gen.java writes, calls the default method of an interface that it does not name itself (JVMS 4.10.1.9). */
public final class Main {
    interface Source {
        default int next() {
            return 1;
        }
    }

    interface Middle extends Source {
    }

    public static void main(String[] args) {
        System.out.println(new Ops().next());
    }
}
