package com.example;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

/** A tree with a weak field of the ownership file, and weak references to its nodes. */
public class Main {
    static final class Node extends WeakReference<Object> {
        final Node parent;
        final List<Node> children = new ArrayList<>();
        final String name;

        Node(Node parent, String name, Object of) {
            super(of);
            this.parent = parent;
            this.name = name;
            if (parent != null) parent.children.add(this);
        }

        String path() {
            return parent == null ? name : parent.path() + "/" + name;
        }
    }

    public static void main(String[] args) throws InterruptedException {
        Node root = new Node(null, "root", "text");
        List<WeakReference<Node>> all = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            Node at = i < 3 ? root : root.children.get(i % 3);
            all.add(new WeakReference<>(new Node(at, "n" + i, at)));
        }
        System.out.println(all.get(50).get().path() + " " + all.get(50).get().get().equals(root.children.get(2)) + " " + root.get());
        root.children.remove(1);
        for (int i = 0; i < 2000 && all.get(97).get() != null; i++) {
            System.gc();
            Thread.sleep(1);
        }
        int left = 0;
        for (WeakReference<Node> one : all) if (one.get() != null) left += one.get().path().length();
        System.out.println(left + " " + all.get(97).get() + " " + all.get(98).get().path());
    }
}
