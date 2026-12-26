package com.example;

/** A list, a tree with parents and a doubly linked list. The file `ownership` answers their cycles. */
public final class Main {
    static final class Node {
        final int value;
        Node next;
        Node previous;

        Node(int value, Node next) {
            this.value = value;
            this.next = next;
            if (next != null) next.previous = this;
        }
    }

    static class Tree {
        Tree parent;
        final Tree[] children;
        int weight;

        Tree(Tree parent, int children, int weight) {
            this.parent = parent;
            this.children = new Tree[children];
            this.weight = weight;
        }

        int depth() {
            int depth = 0;
            for (Tree at = this; at.parent != null; at = at.parent) depth++;
            return depth;
        }
    }

    static final class Root extends Tree {
        Root(int children) {
            super(null, children, 1);
        }
    }

    static Tree kept;

    static Node list(int length) {
        Node head = null;
        for (int i = 0; i < length; i++) head = new Node(i, head);
        return head;
    }

    static long sum(Node head) {
        long sum = 0;
        for (Node at = head; at != null; at = at.next) sum += at.value;
        return sum;
    }

    static int back(Node last) {
        int steps = 0;
        while (last.previous != null) {
            last = last.previous;
            steps++;
        }
        return steps;
    }

    static Node last(Node head) {
        while (head.next != null) head = head.next;
        return head;
    }

    static Tree grow(Tree parent, int levels) {
        Tree tree = new Tree(parent, levels == 0 ? 0 : 2, levels);
        for (int i = 0; i < tree.children.length; i++) tree.children[i] = grow(tree, levels - 1);
        return tree;
    }

    /** The parent of `tree` is replaced, by itself too, and set to null. */
    static int move(Tree tree, Tree to) {
        tree.parent = tree;
        int same = tree.parent == tree ? 1 : 0;
        tree.parent = to;
        int depth = tree.depth();
        tree.parent = null;
        return same * 100 + depth * 10 + tree.depth();
    }

    public static void main(String[] args) {
        // Freed one by one, not one inside the other.
        Node head = list(1000000);
        System.out.println(sum(head));
        System.out.println(back(last(head)));
        head = list(3);
        System.out.println(sum(head));
        head.next.next = null;
        System.out.println(back(last(head)));

        Root root = new Root(2);
        root.children[0] = grow(root, 3);
        root.children[1] = grow(root, 1);
        Tree leaf = root.children[0].children[1].children[0].children[1];
        System.out.println(leaf.depth());
        System.out.println(leaf.parent.parent.parent.parent == root ? 1 : 0);
        System.out.println(leaf.parent.parent.weight);
        System.out.println(move(leaf, root.children[1]));
        root.children[1] = null;
        System.out.println(root.children[0].children[0].depth());
        kept = root;

        // The only reference to the list is on the stack, and so is that to the
        // new parent, which nothing reads.
        System.out.println(list(2).previous == null ? 1 : 0);
        System.out.println(grow(root, 0).parent == root ? 1 : 0);
        leaf.parent = new Root(1);
        leaf.parent = root;
        System.out.println(leaf.depth());
    }
}
