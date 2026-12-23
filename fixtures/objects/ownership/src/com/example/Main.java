package com.example;

/**
 * Objects that fields, locals, stack slots and other objects share, and whose
 * last reference goes away in every way there is. As for arrays, the build
 * with --opt none reports an object that is never freed, and freed memory is
 * overwritten, so an object that is freed too early prints other numbers.
 */
public final class Main {
    static class Leaf {
        int v;

        Leaf(int v) {
            this.v = v;
        }
    }

    static class Named extends Leaf {
        int[] name;

        Named(int v) {
            super(v);
            name = new int[] {v, v + 1};
        }
    }

    static class Branch {
        Leaf left;
        Leaf right;
        int[][] rows;

        Branch(Leaf left, Leaf right) {
            this.left = left;
            this.right = right;
        }
    }

    static class Wide {
        Leaf left;
        long pad = 9;
        Leaf right;
        Branch below;

        Wide(Leaf leaf, Branch below) {
            left = leaf;
            right = leaf;
            this.below = below;
        }
    }

    static class Tree {
        Wide top;
        Tree() {
        }

        // The parameter is overwritten while the field still needs the object.
        Tree(Wide w) {
            top = w;
            w = new Wide(new Leaf(1), null);
            top.pad += w.pad;
        }
    }

    static Leaf kept;
    static Tree tree;
    static Object any;

    private Main() {
    }

    static int sum(Branch b) {
        if (b == null) return 0;
        return (b.left == null ? 0 : b.left.v) * 10 + (b.right == null ? 0 : b.right.v);
    }

    static Branch branch(int n) {
        return new Branch(new Leaf(n), new Named(n + 1));
    }

    static int shared() {
        Leaf leaf = new Leaf(5);
        Branch a = new Branch(leaf, leaf);
        Branch b = new Branch(a.right, new Leaf(6));
        leaf = null;
        a.left = null;
        a = null;
        return sum(b);
    }

    // The object that held the result is freed first.
    static Leaf fromFreed(int n) {
        return branch(n).right;
    }

    static int[] nameFromFreed(int n) {
        return ((new Named(n))).name;
    }

    static int storeInFreed() {
        branch(1).left = new Leaf(3);
        return branch(2).left.v += 4;
    }

    static int storeSelf() {
        Branch b = branch(3);
        b.left = b.left;
        b.right = b.left = b.right;
        return sum(b);
    }

    static int swap(Branch b) {
        Leaf t = b.left;
        b.left = b.right;
        b.right = t;
        return sum(b);
    }

    // The stack still holds what the field and the local lose.
    static int overwritten(Branch b) {
        return b.left.v + (b.left = new Leaf(7)).v * 10 + (b = branch(8)).left.v * 100 + b.right.v;
    }

    static int deep(int n) {
        Tree t = new Tree(new Wide(new Named(n), branch(n + 2)));
        Branch below = t.top.below;
        t.top = null;
        t = new Tree();
        return sum(below) + (t.top == null ? 1 : 0);
    }

    static Leaf choose(int n, Branch b) {
        Leaf l = n > 1 ? b.left : new Leaf(n);
        if (n > 2) return l;
        kept = l;
        return n == 0 ? null : kept;
    }

    static int loop(int n) {
        Branch last = null;
        int total = 0;
        for (int i = 0; i < n; i++) {
            Branch b = branch(i);
            if (i % 3 == 1) continue;
            if (last != null) b.left = last.right;
            last = b;
            total += sum(last);
            if (i == 8) break;
        }
        return total;
    }

    static int rows() {
        Branch b = branch(0);
        b.rows = new int[3][2];
        int[] row = b.rows[1];
        b.rows[2] = row;
        b.rows = null;
        row[1] = 12;
        return row[1];
    }

    public static void main(String[] args) {
        System.out.println(sum(branch(1)));
        System.out.println(shared());
        System.out.println(fromFreed(4).v);
        System.out.println(nameFromFreed(6)[1]);
        System.out.println(storeInFreed());
        System.out.println(storeSelf());
        System.out.println(swap(branch(5)));
        System.out.println(overwritten(branch(2)));
        System.out.println(deep(3));
        for (int i = 0; i < 4; i++) {
            Leaf l = choose(i, branch(i));
            System.out.println(l == null ? -1 : l.v);
        }
        System.out.println(kept.v);
        System.out.println(loop(12));
        System.out.println(rows());
        tree = new Tree(new Wide(kept, branch(9)));
        any = tree.top.below;
        tree.top.below = null;
        kept = null;
        System.out.println(tree.top.left.v + tree.top.pad);
        any = new Named(2);
        any = tree;
        tree = null;
    }
}
