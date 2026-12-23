package com.example;

/** A null object of a call that has only one method to run. */
public final class Main {
    static final class Leaf {
        private void touch(boolean flag) {
            System.out.println(flag ? 1 : 0);
        }
    }

    static final class Branch {
        Leaf leaf;

        Branch(Leaf leaf) {
            this.leaf = leaf;
        }

        void both() {
            leaf.touch(true);
            this.leaf = null;
            this.leaf.touch(false);
        }
    }

    public static void main(String[] args) {
        new Branch(new Leaf()).both();
    }
}
