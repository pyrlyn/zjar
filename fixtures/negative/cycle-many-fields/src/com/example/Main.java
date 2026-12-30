package com.example;

/** The message names eight of the ten fields. */
public final class Main {
    static final class Node {
        Node a, b, c, d, e, f, g, h, i, j;
    }

    public static void main(String[] args) {
        Node node = new Node();
        node.a = node.b = node.c = node.d = node.e = node;
        node.f = node.g = node.h = node.i = node.j = node;
        System.out.println(node.j.a == node);
    }
}
