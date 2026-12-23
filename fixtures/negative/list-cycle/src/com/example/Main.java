package com.example;

/** A list that holds itself, through a method, an exception and a static field. */
public final class Main {
    static final class Bag {
        private final Object[] items = new Object[4];
        private int size;

        void add(Object item) {
            items[size++] = item;
        }
    }

    static final class Carrier extends RuntimeException {
        final Object load;

        Carrier(Object load) {
            this.load = load;
        }
    }

    static Object shared;

    static void send(Object load) {
        throw new Carrier(load);
    }

    public static void main(String[] args) {
        Bag bag = new Bag();
        Bag other = new Bag();
        other.add(bag);
        shared = bag;
        try {
            send(shared);
        } catch (Carrier e) {
            bag.add(e.load);
        }
        System.out.println(bag.items[0] == bag);
    }
}
