package com.example;

/** The type of the first field leads to nothing. Its subclass leads back. */
public final class Main {
    static class Part {
    }

    static class Parent {
        Part child;
    }

    static class Child extends Part {
        Parent owner;
    }

    // Leads to the cycle and is not in it.
    static class Root {
        Parent parent = new Parent();
    }

    public static void main(String[] args) {
        Root root = new Root();
        root.parent.child = new Child();
        System.out.println(root.parent.child == null ? 1 : 0);
    }
}
