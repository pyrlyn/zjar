package com.example;

/** The method that gets the new node keeps it, so what is written after that can make a circle. */
public final class Main {
    static class Node {
        Node next;
    }

    static Node kept;

    static Node keep(Node node) {
        kept = node;
        return node;
    }

    public static void main(String[] args) {
        Node node = new Node();
        keep(node);
        node.next = kept;
        System.out.println(node.next == node);
    }
}
