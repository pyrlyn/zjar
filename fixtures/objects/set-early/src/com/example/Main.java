package com.example;

import java.util.Arrays;
import java.util.Objects;

/**
 * Methods that fill objects and arrays which nothing else knows yet. No circle is possible, so there is no ownership
 * file. At --opt none a leak would show.
 */
public final class Main {
    static class Node {
        /** Not an `Object`: that could be the list itself. */
        Comparable<?> value;
        Node next;
        Node[] more;

        Node self() {
            return this;
        }
    }

    /** Its nodes get their neighbour before the list knows them. */
    static final class Stack {
        private Node top;

        void push(Comparable<?> value) {
            Node node = new Node();
            node.value = value;
            node.next = top;
            top = node;
        }

        Object pop() {
            Node node = top;
            top = node.next;
            node.next = null;
            return node.value;
        }
    }

    static int turn;

    static boolean flip() {
        return (++turn & 1) == 0;
    }

    /** One of two new objects, or in the loop always another one. */
    static Node paths(Node end) {
        Node node;
        if (flip()) {
            node = new Node();
            node.value = "even";
        } else {
            node = new Node();
            node.value = "odd";
        }
        Node last = end;
        for (int i = 0; i < 3; i++) {
            Node one = new Node();
            Node same = one;
            same.next = last;
            one.value = i;
            try {
                one.more = new Node[] {last, i == 1 ? node : null};
                one.more[1].value.hashCode();
            } catch (NullPointerException e) {
                one.more = null;
            }
            last = one;
        }
        return last;
    }

    /** The array may be the one of the caller, which this does not write. */
    static Object[] all(Object[] given, Object more) {
        Object[] all = new Object[given.length + 1];
        System.arraycopy(given, 0, all, 0, given.length);
        all[given.length] = more;
        Object[] result = given.length > 3 ? given : all;
        return result;
    }

    static int count(Object... values) {
        int count = 0;
        for (Object value : values) {
            count += value instanceof Object[] ? count((Object[]) value) : 1;
        }
        return count;
    }

    static Node[][] table(int size) {
        Node[][] table = new Node[size][];
        for (int i = 0; i < size; i++) {
            Node[] row = new Node[size];
            for (int j = 0; j < size; j++) {
                Node node = new Node();
                node.value = i * j;
                row[j] = node;
            }
            table[i] = row;
        }
        return table;
    }

    /** Everything knows this array, but a string has no nodes. */
    static final String[] NAMES = {"first", "second"};

    public static void main(String[] args) {
        Stack stack = new Stack();
        for (int i = 0; i < 5; i++) {
            stack.push("value " + i);
        }
        System.out.println(stack.top.self() == stack.top);
        System.out.println(stack.pop() + " " + stack.pop());

        for (int i = 0; i < 2; i++) {
            StringBuilder text = new StringBuilder();
            for (Node node = paths(stack.top); node != null; node = node.next) {
                text.append(node.value).append(node.more == null ? "" : " with " + node.more[1].value).append(';');
            }
            System.out.println(text);
        }

        Object[] all = {};
        for (int i = 0; i < 6; i++) {
            all = all(all, "a" + i);
        }
        System.out.println(all.length + " " + all[3]);
        System.out.println(count(1, "two", new Object[] {3.0, new Object[] {all}, new int[4]}, new String[] {"x", "y"}));

        Node[][] table = table(3);
        System.out.println(table[2][2].value + " " + table[1][2].value);

        Node[] row = table[0];
        row[0] = null;
        System.out.println(table[0][0] + " " + table[0][1].value);
        NAMES[1] = NAMES[0] + table.length;
        System.out.println(NAMES[1]);

        // The array of the arguments, and sorting: elements only change places.
        System.out.println(Objects.hash("a", 2, 'c') + " " + Objects.hash());
        Object[] words = {"pear", "fig", "apple", "date"};
        Arrays.sort(words);
        System.out.println(Arrays.toString(words) + " " + Arrays.hashCode(words));
    }
}
