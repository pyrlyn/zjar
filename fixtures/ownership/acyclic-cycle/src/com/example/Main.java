package com.example;

/** A wrong declaration: two nodes hold each other and stay until the program ends. */
public final class Main {
    static final class Node {
        Node next;
    }

    public static void main(String[] args) {
        Node node = new Node();
        node.next = new Node();
        node.next.next = node;
        System.out.println(node.next.next == node ? 1 : 0);
    }
}
