package com.example;

/** `System.out` is no element for an array of a class of the program. */
public final class Main {
    static final class Box {
    }

    static Object pick(int i) {
        return i == 0 ? System.out : new Box();
    }

    public static void main(String[] args) {
        Object[] boxes = new Box[2];
        boxes[0] = pick(1);
        System.out.println(boxes[0] instanceof Object[] ? 1 : 0);
        System.out.println(pick(0) instanceof Object[] ? 1 : 0);
        System.out.println(boxes[0] == null ? 1 : 0);
        boxes[1] = pick(0);
    }
}
