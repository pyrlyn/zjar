package com.example;

/** A weak field can hold a constant, which is always there, and a string that something else keeps. */
public final class Main {
    static final class Node {
        String label;
        String other;

        Node(String label) {
            this.label = label;
        }
    }

    static Node kept;

    static int read(String[] args) {
        Node node = new Node("constant");
        node.other = node.label;
        node.label = null;
        node.label = args[0];
        System.out.println(node.label);
        node.label = node.other;
        System.out.println(node.label);
        return node.label == "constant" ? 1 : 0;
    }

    public static void main(String[] args) {
        System.out.println(read(new String[] {args.length == 0 ? "none" : args[0]}));
        kept = new Node("kept");
        System.out.println(kept.label);
    }
}
