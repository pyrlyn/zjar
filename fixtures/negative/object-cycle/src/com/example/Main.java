package com.example;

/** A list never holds itself here, but the compiler cannot know. See docs/arc-weak-policy.md, rule 3. */
public final class Main {
    static class Node {
        Node next;
        int value;
    }

    public static void main(String[] args) {
        Node a = new Node();
        a.next = new Node();
        System.out.println(a.next.value);
    }
}
