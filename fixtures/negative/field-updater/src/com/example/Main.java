package com.example;

import java.util.concurrent.atomic.AtomicIntegerFieldUpdater;

/** An updater finds its field by name. */
public class Main {
    volatile int count;

    public static void main(String[] args) {
        System.out.println(AtomicIntegerFieldUpdater.newUpdater(Main.class, "count").incrementAndGet(new Main()));
    }
}
