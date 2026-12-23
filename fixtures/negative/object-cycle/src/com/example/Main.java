package com.example;

/** A list never holds itself here, but the compiler cannot know. See docs/arc-weak-policy.md, rule 3. */
public final class Main {
    static class Node {
        Node next;
        int value;
    }

    public static void main(String[] args) {
        Node last = new Node();
        Node first = last;
        for (int i = 0; i < 2; i++) {
            last.next = new Node();
            last = last.next;
        }
        System.out.println(first.next.value);
    }
}
