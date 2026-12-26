package com.example;

/** A constructor fails: the parameters are counted after `this`, which the message can name too. */
public final class Main {
    static class Leaf {
        double value;
    }

    static class Holder {
        Leaf leaf;

        Holder(long wide, Leaf given) {
            if (wide > 1) given.value++;
            this.leaf.value = 2;
        }
    }

    public static void main(String[] args) {
        System.out.println(1);
        new Holder(1, new Leaf());
    }
}
