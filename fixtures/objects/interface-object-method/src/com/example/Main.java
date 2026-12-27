package com.example;

/**
 * Source, which Gen.java writes, has a default `hashCode`, but an object has
 * the one of its class or of `java.lang.Object` (JVMS 5.4.6). Its `text` calls
 * `toString` with `invokeinterface` though it declares none: that finds the
 * one of `java.lang.Object` (JVMS 5.4.3.4), as `javac` 18 and later do it.
 */
public final class Main {
    static final class One implements Source {
    }

    static final class Two implements Source {
        @Override
        public int hashCode() {
            return 2;
        }

        @Override
        public String toString() {
            return "two";
        }
    }

    static int read(Source source) {
        return source.hashCode();
    }

    public static void main(String[] args) {
        Source one = new One();
        int hash = read(one);
        System.out.println(hash == ((Object) one).hashCode());
        System.out.println(hash == 1);
        System.out.println(read(new Two()));
        System.out.println(one.text().equals(one.toString()));
        System.out.println(new Two().text());
        System.out.println(one.same(one));
        System.out.println(one.same(new One()));
    }
}
