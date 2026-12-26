package com.example;

// Calls what Gen.java writes.
public class Main {
    public static class Box {
        int[] data = {1};
    }

    public static void main(String[] args) {
        System.out.println(Ops.again(-1));
        System.out.println(Ops.again(5));
        System.out.println(Ops.pending(new int[2], 0));
        System.out.println(Ops.pending(new int[2], 4));
        System.out.println(Ops.order(0));
        System.out.println(Ops.order(1));
        System.out.println(Ops.order(2));
        System.out.println(Ops.first(new int[] {4}, 0));
        System.out.println(Ops.first(new int[] {4}, 1));
        System.out.println(Ops.first(null, 0));
        System.out.println(Ops.falls(0));
        System.out.println(Ops.falls(2));
        System.out.println(Ops.nullThrown());
        System.out.println(Ops.merged(0));
        System.out.println(Ops.merged(1));
        System.out.println(Ops.unused(9));
        System.out.println(Ops.dropped(0, 1));
        System.out.println(Ops.dropped(1, 0));
        System.out.println(Ops.dropped(1, 1));
        System.out.println(Ops.same());
    }
}
