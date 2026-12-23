package com.example;

/** The array in a node holds that node. */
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
        node.children[1] = (Leaf) node;
    }
}
