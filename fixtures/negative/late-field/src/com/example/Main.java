package com.example;

/** The superclass tells others of the object before the field is set, so this makes a circle. */
public final class Main {
    static Object last;

    static class Base {
        Base() {
            last = this;
        }
    }

    static final class Late extends Base {
        final Object before;

        Late() {
            before = last;
        }
    }

    private Main() {
    }

    public static void main(String[] args) {
        Late late = new Late();
        System.out.println(late.before == late);
    }
}
