package com.example;

import java.util.AbstractQueue;
import java.util.AbstractSequentialList;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.List;
import java.util.ListIterator;
import java.util.PriorityQueue;
import java.util.Queue;

/** ArrayDeque, LinkedList and PriorityQueue at their limits, and queues and lists of the program. */
public class Main {
    private static void message(Runnable what) {
        try {
            what.run();
            System.out.println("nothing");
        } catch (RuntimeException e) {
            System.out.println(e);
        }
    }

    private record Task(String name, int priority) implements Comparable<Task> {
        public int compareTo(Task other) {
            return Integer.compare(priority, other.priority);
        }
    }

    /** Holds two elements at most. */
    private static final class Pair<E> extends AbstractQueue<E> {
        private E first;
        private E second;

        public boolean offer(E e) {
            if (first == null) first = e;
            else if (second == null) second = e;
            else return false;
            return true;
        }

        public E poll() {
            E polled = first;
            first = second;
            second = null;
            return polled;
        }

        public E peek() {
            return first;
        }

        public Iterator<E> iterator() {
            List<E> all = new ArrayList<>();
            if (first != null) all.add(first);
            if (second != null) all.add(second);
            return all.iterator();
        }

        public int size() {
            return first == null ? 0 : second == null ? 1 : 2;
        }
    }

    private static final class Sequence extends AbstractSequentialList<String> {
        private final List<String> all = new ArrayList<>(List.of("a", "b", "c"));

        public ListIterator<String> listIterator(int index) {
            return all.listIterator(index);
        }

        public int size() {
            return all.size();
        }
    }

    private static void ends(Deque<String> deque) {
        message(() -> deque.removeFirst());
        message(() -> deque.removeLast());
        message(() -> deque.getFirst());
        message(() -> deque.getLast());
        message(() -> deque.element());
        message(() -> deque.remove());
        message(() -> deque.pop());
        System.out.println(deque.poll() + " " + deque.peek() + " " + deque.pollLast() + " " + deque.peekLast() + " " + deque + " " + deque.isEmpty());
        for (int i = 0; i < 20; i++) deque.push("w" + i);
        System.out.println(deque + " " + deque.pop() + " " + deque.peekLast() + " " + deque.size());
        System.out.println(deque.contains("w3") + " " + deque.contains(null) + " " + deque.remove("w3") + " " + deque.remove(null) + " " + deque.contains("w3"));
        Iterator<String> it = deque.iterator();
        message(it::remove);
        it.next();
        it.remove();
        message(it::remove);
        System.out.println(deque.peek());
        deque.clear();
        message(() -> deque.iterator().next());
        message(() -> deque.addAll(null));
        message(() -> deque.addAll(Arrays.asList("x", null, "y")));
        System.out.println(deque);
    }

    private static void linked() {
        LinkedList<Integer> list = new LinkedList<>(List.of(1, 2, 3));
        message(() -> list.get(3));
        message(() -> list.get(-1));
        message(() -> list.set(3, 0));
        message(() -> list.add(4, 0));
        message(() -> list.remove(5));
        message(() -> list.addAll(7, List.of()));
        message(() -> list.listIterator(4));
        message(() -> list.listIterator().set(4));
        message(() -> {
            for (Integer e : list) if (e == 1) list.add(4);
        });
        message(() -> {
            for (Integer e : list) if (e == 3) list.remove(e);
        });
        message(() -> {
            for (Integer e : list) list.addAll(List.of());
        });
        System.out.println(list + " " + list.equals(List.of(1, 2, 4)) + " " + list.hashCode() + " " + list.equals(new ArrayList<>(list)));
        Queue<Integer> queue = list;
        queue.add(null);
        System.out.println(queue + " " + list.indexOf(null) + " " + list.peekLast() + " " + list.lastIndexOf(9));
        // A long one ends without a deep recursion.
        for (int i = 0; i < 200000; i++) list.add(i);
        System.out.println(list.size() + " " + list.get(100000) + " " + list.getLast());
    }

    private static void priority() {
        PriorityQueue<Task> tasks = new PriorityQueue<>();
        for (int i = 0; i < 9; i++) tasks.add(new Task("t" + i, i * 5 % 7));
        System.out.println(tasks);
        PriorityQueue<Task> copy = new PriorityQueue<>(tasks);
        while (!tasks.isEmpty()) System.out.print(tasks.remove().name() + " ");
        System.out.println(tasks.peek() + " " + tasks.poll() + " " + copy.size() + " " + copy.comparator());
        message(() -> tasks.remove());
        message(() -> tasks.element());
        message(() -> tasks.add(null));
        message(() -> tasks.addAll(tasks));
        message(() -> new PriorityQueue<Task>(0));
        message(() -> new PriorityQueue<>(Arrays.asList(2, null)));
        message(() -> {
            for (Task task : copy) copy.add(task);
        });
        PriorityQueue<String> words = new PriorityQueue<>(Comparator.comparing(String::length).reversed());
        words.addAll(List.of("a", "ccc", "bb", "dddd"));
        System.out.println(words + " " + new PriorityQueue<>((Collection<String>) words).poll() + " " + words.contains("bb") + " " + words.remove("ccc") + " " + words);
        message(() -> {
            PriorityQueue<Object> objects = new PriorityQueue<>();
            objects.add(new int[0]);
        });
        message(() -> new PriorityQueue<Object>(List.of(new int[0])));
        message(() -> new PriorityQueue<Object>(Arrays.asList((Object) null)));
        message(() -> new PriorityQueue<Object>(List.of("a", 1)));
        System.out.println(new PriorityQueue<>(List.of(5, 3, 8, 1, 9, 2)));
    }

    private static void own() {
        Queue<String> pair = new Pair<>();
        message(() -> pair.remove());
        message(() -> pair.element());
        System.out.println(pair.addAll(List.of("p", "q")) + " " + pair + " " + pair.element());
        message(() -> pair.add("r"));
        message(() -> pair.addAll(pair));
        System.out.println(pair.remove() + " " + pair);
        pair.clear();
        System.out.println(pair.isEmpty());
        List<String> sequence = new Sequence();
        sequence.add(1, "x");
        System.out.println(sequence + " " + sequence.set(0, "y") + " " + sequence.remove(2) + " " + sequence.get(2) + " " + sequence.addAll(1, List.of("m", "n")) + " " + sequence);
        message(() -> sequence.get(5));
        message(() -> sequence.remove(5));
        message(() -> sequence.get(9));
    }

    private static void stack() {
        Deque<String> deque = new ArrayDeque<>(List.of("a", "b"));
        Queue<String> stack = Collections.asLifoQueue(deque);
        System.out.println(stack.add("c") + " " + stack.offer("d") + " " + stack + " " + deque.peekLast() + " " + stack.poll() + " " + stack.element());
        System.out.println(stack.addAll(List.of("e", "f")) + " " + stack.remove("a") + " " + stack.size() + " " + stack);
        message(() -> Collections.asLifoQueue(null));
    }

    public static void main(String[] args) {
        ends(new ArrayDeque<>());
        ends(new LinkedList<>());
        linked();
        priority();
        own();
        stack();
    }
}
