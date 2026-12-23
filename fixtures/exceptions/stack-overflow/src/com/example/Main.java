package com.example;

import java.util.function.IntUnaryOperator;

// Recursion without end. Each method that calls itself does so in the line in
// which it starts: which of the two Java names first depends on whether it has
// compiled the method. For the same reason most of them call nothing else. How deep it gets differs, so nothing prints that.
public class Main {
    static int calls;
    static int ends;
    static int entered;

    // Objects in each frame, which must be freed on the way out.
    static int objects(int n) { int[] kept = {n, n + 1}; int[][] both = {kept, {n}}; return objects(n + 1) + both[1][0]; }

    static void even(Object unused) { odd(unused); }
    static void odd(Object unused) { even(unused); }

    static class Chain {
        final Chain next;
        Chain() { next = new Chain(); }
    }

    interface Shape { int size(int n); }
    static class Box implements Shape { public int size(int n) { return Main.size(this, n); } }
    static class Bag implements Shape { public int size(int n) { return Main.size(this, n) + 1; } }
    static int size(Shape shape, int n) { return shape.size(n + 1); }

    static IntUnaryOperator self;

    static synchronized void locked() { locked(); }

    static class Fails { static int value = objects(0); }

    // The first instruction is in the loop.
    static void loop() { while (calls >= 0) { calls++; loop(); } }

    static int guarded(int n) { try { return guarded(n + 1); } finally { ends++; } }

    // A handler in the method that runs out of stack does not cover its start.
    static int caught(int n) { try { entered++; return caught(n + 1); } catch (StackOverflowError e) { return n; } }

    static long sum(int n) { return n == 0 ? 0 : n + sum(n - 1); }

    static void show(String name, Runnable run) {
        try {
            run.run();
            System.out.println(name + " returned");
        } catch (StackOverflowError e) {
            StackTraceElement[] trace = e.getStackTrace();
            System.out.println(name + ": " + e + ", " + e.getMessage() + ", " + e.getCause() + ", " + trace.length);
            // Java can also run out of stack in the constructor of Object.
            if (name.equals("constructor")) return;
            for (int i = 0; i < 4; i++) System.out.println("  " + (name.equals("two") || name.equals("shapes") ? trace[i].getFileName() : trace[i]));
        }
    }

    public static void main(String[] args) {
        show("objects", () -> objects(0));
        show("two", () -> even(new Object()));
        show("constructor", () -> new Chain());
        show("shapes", () -> size(args.length == 0 ? new Box() : new Bag(), 0));
        self = n -> self.applyAsInt(n + 1);
        show("lambda", () -> self.applyAsInt(0));
        show("locked", () -> locked());
        show("locked again", () -> locked());
        show("loop", () -> loop());
        System.out.println(calls > 1000);
        show("guarded", () -> guarded(0));
        System.out.println(ends > 1000);
        int last = caught(0);
        System.out.println(last > 1000);
        System.out.println(entered - last);
        show("initializer", () -> System.out.println(Fails.value));
        try {
            System.out.println(Fails.value);
        } catch (NoClassDefFoundError e) {
            System.out.println(e.getMessage());
        }
        // It works again after each of them.
        int times = 0;
        for (int i = 0; i < 50; i++) {
            try {
                objects(i);
            } catch (VirtualMachineError e) {
                times++;
            }
        }
        System.out.println(times);
        try {
            objects(0);
        } catch (Throwable e) {
            System.out.println(e instanceof Error);
        }
        System.out.println(sum(4000));
        try {
            throw new StackOverflowError("own");
        } catch (Error e) {
            System.out.println(e + " " + new StackOverflowError().getMessage());
        }
        class Own extends VirtualMachineError {
            Own(Throwable cause) { super("mine", cause); }
        }
        System.out.println(new Own(new StackOverflowError()).getCause());
        try {
            try {
                objects(0);
            } finally {
                System.out.println("finally");
            }
        } catch (StackOverflowError e) {
            System.out.println("last");
        }
    }
}
