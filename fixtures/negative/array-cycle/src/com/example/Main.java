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
        fill(root);
        System.out.println(root.children.length);
    }

    /** Its caller knows the node, so the field can change late. */
    static void fill(Node node) {
        node.children = new Leaf[2];
    }
}
