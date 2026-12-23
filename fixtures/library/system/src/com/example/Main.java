package com.example;

public class Main {
    private static boolean between(long low, long value, long high) {
        return low <= value && value <= high;
    }

    public static void main(String[] args) {
        long start = System.nanoTime();
        long now = System.currentTimeMillis();
        // 2020 to 2100, in milliseconds.
        System.out.println(between(1_577_836_800_000L, now, 4_102_444_800_000L));
        long later = System.currentTimeMillis();
        while (later - now < 20) {
            later = System.currentTimeMillis();
        }
        // Both clocks run at the same speed.
        long passed = System.nanoTime() - start;
        System.out.println(between(15_000_000L, passed, 60_000_000_000L));

        Object object = new Object();
        System.out.println(System.identityHashCode(object) == object.hashCode());
        System.out.println(System.identityHashCode(null));
        String text = new String("text");
        System.out.println(text.hashCode() == "text".hashCode());
        System.out.println(System.identityHashCode(text) == System.identityHashCode("text"));
        System.out.println(System.identityHashCode(text) == System.identityHashCode(text));

        System.out.print("line" + System.lineSeparator());
        System.out.println(System.lineSeparator().length());
        System.gc();
        System.out.println(object.equals(object));
    }
}
