package com.example;

/** `System.out` in a weak field. No weak count is kept for it. */
public final class Main {
    static final class Box {
        Object value;
    }

    static Box kept;

    static Object pick(int i) {
        return i == 0 ? System.out : new Box();
    }

    public static void main(String[] args) {
        kept = new Box();
        for (int i = 0; i < 1000; i++) {
            Box box = new Box();
            box.value = pick(0);
            kept.value = box.value;
        }
        System.out.println(kept.value == pick(0) ? 1 : 0);
        Box other = new Box();
        kept.value = other;
        System.out.println(kept.value == other ? 1 : 0);
        kept.value = pick(0);
        System.out.println(kept.value instanceof Box ? 1 : 0);
    }
}
