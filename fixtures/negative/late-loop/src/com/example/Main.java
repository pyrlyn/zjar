package com.example;

/** In the second round the array has the node of the first one, which the field makes a circle. */
public final class Main {
    static class Node {
        Node next;
    }

    public static void main(String[] args) {
        Node[] nodes = new Node[1];
        for (int i = 0; i < 2; i++) {
            Node node = i == 0 ? new Node() : nodes[0];
            nodes[0] = node;
            node.next = nodes[0];
        }
        System.out.println(nodes[0].next == nodes[0]);
    }
}
