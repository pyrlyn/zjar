package com.example;

/**
 * Classes that refer to themselves, but only through fields that are set before anything else knows the object. No
 * circle is possible, so there is no ownership file. At --opt none a leak would show.
 */
public final class Main {
    /** The field is not final. That does not matter as long as nothing sets it later. */
    static class Link {
        Link next;
        int value;

        Link(int value, Link next) {
            this.value = value;
            this.next = next;
        }
    }

    interface Tree {
        int sum();
    }

    record Leaf(int value) implements Tree {
        @Override
        public int sum() {
            return value;
        }
    }

    record Fork(Tree left, Tree right) implements Tree {
        Fork {
            // The object is not known elsewhere on any of these paths.
            if (left == null) {
                left = new Leaf(0);
            }
            try {
                right.sum();
            } catch (NullPointerException e) {
                right = left;
            }
        }

        @Override
        public int sum() {
            return left.sum() + right.sum();
        }
    }

    abstract static class Base {
        final Object held;

        Base(Object held) {
            this.held = held;
        }
    }

    /** Tells others of the object, but only after the last field is set. */
    static final class Known extends Base {
        static Known last;
        final Object before;

        Known(Object held, Object before) {
            super(held);
            this.before = before;
            last = this;
        }

        Known(Object held) {
            this(held, last);
        }
    }

    /** An inner class has its outer object in a field. */
    final class Inner {
        final int number;

        Inner(int number) {
            this.number = number;
        }

        Main outer() {
            return Main.this;
        }
    }

    final Object first;

    Main(Object first) {
        this.first = first;
    }

    static final class Wrong extends Exception {
        final Object about;

        Wrong(Object about, Throwable cause) {
            super(cause);
            this.about = about;
        }
    }

    public static void main(String[] args) {
        Link chain = null;
        for (int i = 0; i < 5; i++) {
            chain = new Link(i, chain);
        }
        for (Link link = chain; link != null; link = link.next) {
            System.out.print(link.value + " ");
        }
        System.out.println();

        Tree tree = new Fork(new Fork(new Leaf(1), new Leaf(2)), new Fork(null, null));
        System.out.println(tree + " " + tree.sum());

        Known one = new Known("one");
        Known two = new Known(one);
        System.out.println((two.held == one) + " " + (two.before == one) + " " + one.before + " " + (Known.last == two));

        Main outer = new Main(new Main("inside").new Inner(4));
        Main.Inner inner = outer.new Inner(5);
        System.out.println(inner.number + " " + (inner.outer() == outer) + " " + ((Inner) outer.first).outer().first);

        try {
            throw new Wrong(tree, new Wrong(one, null));
        } catch (Wrong e) {
            System.out.println((e.about == tree) + " " + (((Wrong) e.getCause()).about == one));
        }
    }
}
