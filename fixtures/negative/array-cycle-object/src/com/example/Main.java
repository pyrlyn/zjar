package com.example;

/** An `Object[]` field can hold every array of objects, also one that leads back. */
public final class Main {
    static class Holder {
        Object[] parts;
    }

    public static void main(String[] args) {
        Holder holder = new Holder();
        holder.parts = new Holder[1];
        System.out.println(holder.parts.length);
    }
}
