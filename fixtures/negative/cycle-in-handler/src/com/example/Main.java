package com.example;

/** Only the handler of one instruction makes the cycle. */
public final class Main {
    static final class Box {
        Object value;
    }

    static Object shared;

    static void fail() {
        throw new IllegalStateException();
    }

    public static void main(String[] args) {
        Box box = new Box();
        shared = box;
        System.out.println("before");
        try {
            fail();
        } catch (IllegalStateException e) {
            box.value = shared;
        }
        System.out.println(box.value == box);
    }
}
