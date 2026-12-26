package com.example;

/** Source, which Gen.java writes, has a default `hashCode`, but the object has the one of `java.lang.Object` (JVMS 5.4.6). */
public final class Main {
    static final class One implements Source {
    }

    static int read(Source source) {
        return source.hashCode();
    }

    public static void main(String[] args) {
        System.out.println(read(new One()));
    }
}
