package com.example;

/** A growing array of any objects, and an interface whose objects hold others. */
public final class Main {
    static final class Items {
        private Object[] items = new Object[1];
        private int size;

        void add(Object item) {
            if (size == items.length) {
                Object[] longer = new Object[size * 2];
                for (int i = 0; i < size; i++) longer[i] = items[i];
                items = longer;
            }
            items[size++] = item;
        }

        Object get(int index) {
            return items[index];
        }
    }

    interface Sum {
        int value();
    }

    static final class Number implements Sum {
        final int value;

        Number(int value) {
            this.value = value;
        }

        public int value() {
            return value;
        }
    }

    static class Pair implements Sum {
        final Sum left;
        final Sum right;

        Pair(Sum left, Sum right) {
            this.left = left;
            this.right = right;
        }

        public int value() {
            return left.value() + right.value();
        }
    }

    /** Covered by the declaration of the interface too. */
    static final class Negative extends Pair {
        Negative(Sum left, Sum right) {
            super(left, right);
        }

        public int value() {
            return -super.value();
        }
    }

    /** Its field is set late, so zjar cannot see that the chain has an end. */
    static final class Chain implements Sum {
        Sum next;

        public int value() {
            return next == null ? 1 : 1 + next.value();
        }
    }

    static void link(Chain chain, Sum next) {
        chain.next = next;
    }

    static void put(Object[] array, Object value) {
        array[0] = value;
    }

    static int late() {
        Sum chain = null;
        Object[] nested = null;
        for (int i = 0; i < 5; i++) {
            Chain longer = new Chain();
            link(longer, chain);
            chain = longer;
            Object[] outer = new Object[1];
            put(outer, nested);
            nested = outer;
        }
        int depth = 0;
        for (Object[] at = nested; at != null; at = (Object[]) at[0]) {
            depth++;
        }
        return 10 * chain.value() + depth;
    }

    public static void main(String[] args) {
        System.out.println(late());
        Items items = new Items();
        for (int i = 0; i < 9; i++) {
            Sum sum = new Number(i);
            items.add(i % 2 == 0 ? sum : new Pair(sum, new Negative(sum, new Number(100))));
        }
        items.add(new Object[] {new int[3], new Number(7)});
        items.add(new Number[] {new Number(8)});
        int total = 0;
        for (int i = 0; i < 11; i++) {
            Object item = items.get(i);
            if (item instanceof Sum) {
                System.out.println(((Sum) item).value());
            } else {
                total += ((Object[]) item).length;
            }
        }
        System.out.println(total);
    }
}
