package com.example;

/** Reflection can make an object hold itself. */
public class Main {
    static class Node {
        Object next;
    }

    public static void main(String[] args) throws ReflectiveOperationException {
        Node node = new Node();
        Node.class.getDeclaredField("next").set(node, node);
        System.out.println(node.next == node);
    }
}
