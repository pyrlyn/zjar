package com.example;

/** A tree: the array in a node can hold nodes. */
public final class Main {
    static class Node {
        Leaf[] children;
    }

    static final class Leaf extends Node {
    }

    public static void main(String[] args) {
        Node root = new Leaf();
        root.children = new Leaf[2];
        System.out.println(root.children.length);
    }
}
