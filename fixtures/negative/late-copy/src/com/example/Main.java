package com.example;

/** Copying elements into an array that others know can make a circle. */
public final class Main {
    static class Node {
        Node next;
    }

    public static void main(String[] args) {
        Object[] from = new Object[1];
        Object[] to = {from};
        System.arraycopy(to, 0, from, 0, 1);
        System.out.println(from[0] == from);
    }
}
