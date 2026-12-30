package com.example;

import java.util.ArrayList;
import java.util.List;

/** The same tree as collections/tree, without a word on what is weak. */
public class Main {
    static class Node {
        final String name;
        final List<Node> children = new ArrayList<>();
        Node parent;

        Node(String name) {
            this.name = name;
        }

        Node add(Node child) {
            children.add(child);
            child.parent = this;
            return this;
        }

        String path() {
            return parent == null ? name : parent.path() + "/" + name;
        }

        void print() {
            System.out.println(path() + " " + children.size());
            for (Node child : children) child.print();
        }
    }

    public static void main(String[] args) {
        Node root = new Node("root").add(new Node("a").add(new Node("b")).add(new Node("c"))).add(new Node("d"));
        root.print();
        Node moved = root.children.remove(0);
        moved.parent = null;
        moved.children.get(1).add(root);
        moved.print();
    }
}
