package com.example;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Enumeration;
import java.util.Iterator;
import java.util.List;
import java.util.ListIterator;
import java.util.Random;
import java.util.Stack;
import java.util.Vector;

/** Vector and Stack. */
public class Main {
    private static void message(Runnable what) {
        try {
            what.run();
            System.out.println("nothing");
        } catch (RuntimeException e) {
            System.out.println(e);
        }
    }

    /** Uses what only a subclass can see. */
    private static final class Open extends Vector<String> {
        Open(int capacity, int increment) {
            super(capacity, increment);
        }

        String state() {
            return elementCount + "/" + elementData.length + "+" + capacityIncrement;
        }

        void cut(int from, int to) {
            removeRange(from, to);
        }
    }

    private static void limits() {
        Vector<String> vector = new Vector<>();
        message(() -> vector.firstElement());
        message(() -> vector.lastElement());
        message(() -> vector.elementAt(0));
        message(() -> vector.get(0));
        message(() -> vector.get(-1));
        message(() -> vector.set(0, "a"));
        message(() -> vector.setElementAt("a", 0));
        message(() -> vector.removeElementAt(0));
        message(() -> vector.insertElementAt("a", 1));
        message(() -> vector.add(-1, "a"));
        message(() -> vector.remove(0));
        message(() -> vector.addAll(1, List.of("a")));
        message(() -> vector.addAll(null));
        message(() -> vector.listIterator(1));
        message(() -> vector.elements().nextElement());
        message(() -> vector.iterator().next());
        message(() -> vector.lastIndexOf("a", 0));
        message(() -> new Vector<String>(-1));
        message(() -> new Vector<String>(-1, 2));
        message(() -> new Vector<String>((List<String>) null));
        vector.add("a");
        vector.add("b");
        message(() -> vector.removeElementAt(-1));
        message(() -> vector.setSize(-1));
        message(() -> vector.subList(1, 3));
        message(() -> {
            for (String each : vector) vector.add(each);
        });
        message(() -> vector.forEach(each -> vector.add(each)));
        message(() -> vector.sort((a, b) -> {
            vector.add("c");
            return 0;
        }));
        System.out.println(vector + " " + vector.capacity());
    }

    private static void room() {
        Open open = new Open(2, 3);
        StringBuilder states = new StringBuilder();
        for (int i = 0; i < 7; i++) {
            open.add("s" + i);
            states.append(open.state()).append(' ');
        }
        open.ensureCapacity(9);
        states.append(open.state()).append(' ');
        open.trimToSize();
        states.append(open.state()).append(' ');
        open.addAll(List.of("x", "y", "z", "w", "v"));
        states.append(open.state()).append(' ');
        open.setSize(20);
        states.append(open.state()).append(' ');
        open.setSize(4);
        open.cut(1, 3);
        System.out.println(states + open.state() + " " + open);
        Vector<Integer> doubled = new Vector<>(0);
        for (int i = 0; i < 9; i++) {
            doubled.add(i);
            System.out.print(doubled.capacity() + " ");
        }
        System.out.println(new Vector<>(doubled).capacity() + " " + new Vector<>().capacity());
    }

    private static void random() {
        Random random = new Random(11);
        Vector<Integer> vector = new Vector<>();
        List<Integer> list = new ArrayList<>();
        int hash = 1;
        for (int i = 0; i < 5000; i++) {
            int value = random.nextInt(20);
            int at = random.nextInt(list.size() + 1);
            Object result = switch (random.nextInt(18)) {
                case 0, 1, 2 -> vector.add(value) == list.add(value);
                case 3, 4 -> {
                    vector.add(at, value);
                    list.add(at, value);
                    yield at;
                }
                case 5 -> vector.remove((Object) value) == list.remove((Object) value);
                case 6 -> at == list.size() ? "end" : vector.remove(at).equals(list.remove(at));
                case 7 -> vector.indexOf(value) + " " + vector.lastIndexOf(value) + " " + list.indexOf(value) + " " + list.lastIndexOf(value);
                case 8 -> vector.removeIf(each -> each == value) == list.removeIf(each -> each == value);
                case 9 -> vector.addAll(at, List.of(value, value + 1)) == list.addAll(at, List.of(value, value + 1));
                case 10 -> random.nextInt(9) == 0 && vector.retainAll(List.of(1, 2, 3, 4, 5, 6, 7, 8)) == list.retainAll(List.of(1, 2, 3, 4, 5, 6, 7, 8));
                case 11 -> vector.removeAll(List.of(value)) == list.removeAll(List.of(value));
                case 12 -> {
                    vector.replaceAll(each -> each + 1);
                    list.replaceAll(each -> each + 1);
                    yield vector.toArray().length;
                }
                case 13 -> {
                    vector.sort(null);
                    list.sort(null);
                    yield vector.toArray(new Integer[2]).length;
                }
                case 14 -> {
                    vector.subList(at, list.size()).clear();
                    list.subList(at, list.size()).clear();
                    yield "cut";
                }
                case 15 -> vector.capacity();
                case 16 -> {
                    int sum = 0;
                    for (Iterator<Integer> it = vector.iterator(); it.hasNext(); ) sum = sum * 3 + it.next();
                    yield sum;
                }
                default -> vector.indexOf(value, at) + vector.hashCode();
            };
            if (!vector.equals(list) || !list.equals(vector)) System.out.println("differs at " + i);
            hash = hash * 31 + result.hashCode();
        }
        System.out.println(hash + " " + vector);
    }

    public static void main(String[] args) {
        limits();
        room();
        random();
        Vector<String> vector = new Vector<>(Arrays.asList("x", "y", "z"));
        String[] copied = new String[4];
        vector.copyInto(copied);
        System.out.println(Arrays.toString(copied) + " " + vector.removeElement("y") + " " + vector.removeElement("y") + " " + vector.firstElement() + vector.lastElement() + vector.elementAt(1));
        for (Enumeration<String> all = vector.elements(); all.hasMoreElements(); ) System.out.print(all.nextElement() + " ");
        vector.removeAllElements();
        System.out.println(vector.isEmpty() + " " + Collections.list(vector.elements()));

        vector.addAll(List.of("1", "2", "3"));
        ListIterator<String> walk = vector.listIterator(3);
        message(() -> walk.next());
        message(() -> walk.set("x"));
        message(() -> walk.remove());
        StringBuilder steps = new StringBuilder();
        while (walk.hasPrevious()) {
            int index = walk.previousIndex();
            String each = walk.previous();
            if (each.equals("2")) walk.set("two");
            if (each.equals("1")) walk.add("zero");
            steps.append(index).append(each).append(walk.nextIndex()).append(' ');
            if (each.equals("3")) walk.remove();
            if (vector.size() > 4) break;
        }
        message(() -> walk.previous());
        walk.forEachRemaining(each -> steps.append(each));
        System.out.println(steps + " " + vector);
        vector.add("late");
        message(() -> walk.next());
        message(() -> walk.previous());

        Stack<Integer> stack = new Stack<>();
        message(() -> stack.pop());
        message(() -> stack.peek());
        System.out.println(stack.push(1) + stack.push(2) + stack.push(3) + " " + stack + " " + stack.search(1) + " " + stack.search(3) + " " + stack.search(4) + " " + stack.peek() + " " + stack.pop() + " " + stack.pop() + " " + stack.empty() + " " + stack.pop() + " " + stack.empty());
    }
}
