package com.example;

/** `AssertionError` takes any object. An exception is the cause too. */
public final class Main {
    static final class Detail {
        @Override
        public String toString() {
            return "a detail";
        }
    }

    static void show(Object detail) {
        AssertionError error = new AssertionError(detail);
        System.out.println(error);
        System.out.println(error.getMessage() == null);
        System.out.println(error.getCause());
        System.out.println(error.getCause() == detail);
    }

    public static void main(String[] args) {
        show("a string");
        show(null);
        show(new Detail());
        show(new IllegalArgumentException("the cause"));
        show(new Error());
        try {
            throw new AssertionError("thrown");
        } catch (Error e) {
            System.out.println(e.getMessage());
        }
    }
}
