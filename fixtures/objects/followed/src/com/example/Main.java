package com.example;

/** Fields and arrays that could hold a cycle by their types, and by what the program writes do not. */
public final class Main {
    /** Every object that a list holds is stored late, in an array that can hold anything. */
    static final class Bag<T> {
        private Object[] items = new Object[1];
        private int size;

        Bag<T> add(T item) {
            if (size == items.length) items = grow(items);
            items[size++] = item;
            return this;
        }

        private static Object[] grow(Object[] old) {
            Object[] wide = new Object[2 * old.length];
            System.arraycopy(old, 0, wide, 0, old.length);
            return wide;
        }

        @SuppressWarnings("unchecked")
        T get(int i) {
            return (T) items[i];
        }

        int size() {
            return size;
        }
    }

    static final class Box {
        Object value;

        void set(Object value) {
            this.value = value;
        }
    }

    interface Action {
        Object run(Object argument);
    }

    static final class Store implements Action {
        Box to;

        public Object run(Object argument) {
            to.value = argument;
            return to;
        }
    }

    static final class Same implements Action {
        Object last;

        public Object run(Object argument) {
            last = "seen";
            return argument;
        }
    }

    static final class Carrier extends RuntimeException {
        final Object load;

        Carrier(Object load) {
            this.load = load;
        }
    }

    static Object shared;

    static void lists() {
        Bag<String> words = new Bag<>();
        for (int i = 0; i < 10; i++) words.add("word" + i);
        Bag<Bag<Integer>> rows = new Bag<>();
        for (int i = 0; i < 5; i++) {
            Bag<Integer> row = new Bag<>();
            for (int j = 0; j <= i; j++) row.add(i * j);
            rows.add(row);
        }
        int sum = 0;
        for (int i = 0; i < rows.size(); i++) for (int j = 0; j < rows.get(i).size(); j++) sum += rows.get(i).get(j);
        System.out.println(words.get(9) + " " + rows.size() + " " + sum);
    }

    /** Two instructions make the boxes. */
    static void chain() {
        Box outer = new Box();
        Box inner = new Box();
        shared = outer;
        outer.set(inner);
        inner.set("deep");
        System.out.println(((Box) ((Box) shared).value).value);
        shared = null;
    }

    /** Only `Same` gets the store itself. */
    static void actions() {
        Store store = new Store();
        store.to = new Box();
        Action[] all = {store, new Same()};
        System.out.println(all[0].run("text") == store.to);
        Action same = new Same();
        System.out.println(same.run(same) == same);
        System.out.println(store.to.value);
    }

    /** One local variable, but never both at once. */
    static void casts(boolean text) {
        Box box = new Box();
        shared = box;
        Object value = text ? "string" : box;
        if (value instanceof String s) box.value = s;
        System.out.println(box.value);
        shared = null;
    }

    static void exceptions() {
        Box box = new Box();
        shared = box;
        try {
            throw new Carrier(new int[] {1, 2, 3});
        } catch (Carrier e) {
            box.value = e.load;
        }
        System.out.println(((int[]) box.value).length);
        shared = null;
    }

    static void arrays() {
        Object[] top = new Object[2];
        shared = top;
        Object[][] table = new Object[2][2];
        table[1][0] = "cell";
        top[1] = table;
        System.out.println(((Object[][]) top[1])[1][0]);
        shared = null;
    }

    static class Node {
        Node[] children;
        Node parent;
    }

    /** The array gets no element, and nothing sets the parent. */
    static void unused(Node node) {
        node.children = new Node[2];
        System.out.println(node.children.length + " " + node.children[1] + " " + node.parent);
    }

    public static void main(String[] args) {
        lists();
        chain();
        actions();
        casts(true);
        casts(false);
        exceptions();
        arrays();
        unused(new Node());
    }
}
