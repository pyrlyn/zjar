package com.example;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.List;
import java.util.ListIterator;
import java.util.PriorityQueue;
import java.util.Random;

/** Random calls on the queues and on a linked list. All that they return goes into a hash, and now and then the whole queue is printed. */
public class Main {
    private static int hash;

    private static void note(Object value) {
        hash = hash * 31 + (value == null ? 7 : value.hashCode());
    }

    private static List<Integer> some(Random random) {
        List<Integer> some = new ArrayList<>();
        for (int i = random.nextInt(6); i > 0; i--) some.add(random.nextInt(40));
        return some;
    }

    private static void common(Collection<Integer> all, Random random, int what) {
        int value = random.nextInt(40);
        switch (what) {
            case 0 -> note(all.contains(value));
            case 1 -> note(all.remove((Object) value));
            case 2 -> note(all.addAll(some(random)));
            case 3 -> note(all.removeIf(e -> e % 7 == value % 7));
            case 4 -> note(all.removeAll(some(random)));
            case 5 -> {
                if (random.nextInt(4) == 0) note(all.retainAll(List.of(1, 2, 3, 5, 8, 13, 21, 34)));
            }
            case 6 -> {
                for (Object e : all.toArray()) note(e);
                note(all.toArray(new Integer[random.nextInt(30)]).length);
            }
            case 7 -> {
                for (Iterator<Integer> it = all.iterator(); it.hasNext(); ) {
                    Integer e = it.next();
                    note(e);
                    if (random.nextInt(5) == 0) it.remove();
                }
            }
            case 8 -> all.forEach(Main::note);
            default -> {
                if (random.nextInt(20) == 0) all.clear();
            }
        }
    }

    private static void ends(Deque<Integer> deque, Random random) {
        int value = random.nextInt(40);
        switch (random.nextInt(14)) {
            case 0, 1 -> deque.addFirst(value);
            case 2, 3 -> deque.addLast(value);
            case 4 -> note(deque.offerFirst(value));
            case 5 -> note(deque.offer(value));
            case 6 -> deque.push(value);
            case 7 -> note(deque.pollFirst());
            case 8 -> note(deque.pollLast());
            case 9 -> note(deque.peekFirst());
            case 10 -> note(deque.peekLast());
            case 11 -> note(deque.removeFirstOccurrence(value));
            case 12 -> note(deque.removeLastOccurrence(value));
            default -> {
                for (Iterator<Integer> it = deque.descendingIterator(); it.hasNext(); ) {
                    note(it.next());
                    if (random.nextInt(6) == 0) it.remove();
                }
            }
        }
    }

    private static void places(LinkedList<Integer> list, Random random) {
        int value = random.nextInt(40);
        int size = list.size();
        switch (random.nextInt(10)) {
            case 0 -> list.add(random.nextInt(size + 1), value);
            case 1 -> note(list.addAll(random.nextInt(size + 1), some(random)));
            case 2 -> note(size == 0 ? null : list.get(random.nextInt(size)));
            case 3 -> note(size == 0 ? null : list.set(random.nextInt(size), value));
            case 4 -> note(size == 0 ? null : list.remove(random.nextInt(size)));
            case 5 -> note(list.indexOf(value) * 100 + list.lastIndexOf(value));
            case 6 -> list.sort(random.nextBoolean() ? null : Collections.reverseOrder());
            case 7 -> {
                int from = random.nextInt(size + 1);
                List<Integer> part = list.subList(from, from + random.nextInt(size - from + 1));
                note(part);
                if (random.nextInt(4) == 0) part.clear();
                else part.add(value);
            }
            case 8 -> list.replaceAll(e -> e + 1);
            default -> {
                ListIterator<Integer> it = list.listIterator(random.nextInt(size + 1));
                for (int i = 0; i < 12; i++) {
                    note(it.nextIndex());
                    boolean on = random.nextBoolean();
                    if (on ? it.hasNext() : it.hasPrevious()) {
                        note(on ? it.next() : it.previous());
                        switch (random.nextInt(5)) {
                            case 0 -> it.remove();
                            case 1 -> it.set(value + i);
                            case 2 -> it.add(value - i);
                            default -> {}
                        }
                    }
                }
            }
        }
    }

    private static void run(Collection<Integer> all, int seed) {
        Random random = new Random(seed);
        hash = 1;
        for (int i = 1; i <= 3000; i++) {
            if (random.nextInt(3) == 0) common(all, random, random.nextInt(10));
            else if (all instanceof LinkedList && random.nextBoolean()) places((LinkedList<Integer>) all, random);
            else if (all instanceof Deque) ends((Deque<Integer>) all, random);
            else if (random.nextInt(3) != 0) all.add(random.nextInt(40));
            else note(((PriorityQueue<Integer>) all).poll());
            if (i % 500 == 0) System.out.println(all.size() + " " + hash + " " + all);
        }
    }

    public static void main(String[] args) {
        for (int seed = 1; seed <= 3; seed++) {
            run(new ArrayDeque<>(seed), seed);
            run(new LinkedList<>(), seed);
            run(new PriorityQueue<>(), seed);
            run(new PriorityQueue<>(3, Collections.reverseOrder()), seed);
            run(new PriorityQueue<>((a, b) -> a % 5 - b % 5), seed);
        }
    }
}
