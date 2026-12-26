package com.example;

/** `System.out` in an `Object` is of no class of the program. */
public final class Main {
    interface Named {
    }

    static final class Box implements Named {
        int value = 5;
    }

    static Object pick(int i) {
        return i == 0 ? System.out : new Box();
    }

    public static void main(String[] args) {
        for (int i = 0; i < 2; i++) {
            System.out.println(pick(i) instanceof Box ? 1 : 0);
            System.out.println(pick(i) instanceof Named ? 1 : 0);
            System.out.println(pick(i) instanceof int[] ? 1 : 0);
        }
        System.out.println(((Box) pick(1)).value);
        System.out.println(((Box) pick(0)).value);
    }
}
