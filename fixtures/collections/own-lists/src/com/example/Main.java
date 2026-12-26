package com.example;

import java.util.AbstractCollection;
import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.ConcurrentModificationException;
import java.util.Iterator;
import java.util.List;
import java.util.ListIterator;
import java.util.NoSuchElementException;
import java.util.RandomAccess;

/** Classes of the program that build on those of java.util. */
public class Main {
    interface Action {
        void run();
    }

    static void fails(String name, Action action) {
        try {
            action.run();
            System.out.println(name + ": nothing");
        } catch (RuntimeException e) {
            System.out.println(name + ": " + e + (e.getCause() == null ? "" : " by " + e.getCause()));
        }
    }

    /** Only what it must have. */
    static class Range extends AbstractList<Integer> {
        final int from;
        final int to;

        Range(int from, int to) {
            this.from = from;
            this.to = to;
        }

        @Override
        public Integer get(int index) {
            if (index < 0 || index >= size()) throw new IndexOutOfBoundsException("no " + index);
            return from + index;
        }

        @Override
        public int size() {
            return to - from;
        }
    }

    /** One that changes, with the methods of the superclass for all else. */
    static class Backwards<E> extends AbstractList<E> implements RandomAccess {
        private final List<E> list = new ArrayList<>();

        @Override
        public E get(int index) {
            return list.get(size() - 1 - index);
        }

        @Override
        public E set(int index, E element) {
            return list.set(size() - 1 - index, element);
        }

        @Override
        public void add(int index, E element) {
            list.add(size() - index, element);
            modCount++;
        }

        @Override
        public E remove(int index) {
            modCount++;
            return list.remove(size() - 1 - index);
        }

        @Override
        public int size() {
            return list.size();
        }

        int changes() {
            return modCount;
        }
    }

    /** The iterator gives another number of elements than size() says. */
    static class Wrong extends AbstractCollection<String> {
        final int size;
        final int given;

        Wrong(int size, int given) {
            this.size = size;
            this.given = given;
        }

        @Override
        public int size() {
            return size;
        }

        @Override
        public Iterator<String> iterator() {
            return new Iterator<>() {
                int next;

                @Override
                public boolean hasNext() {
                    return next < given;
                }

                @Override
                public String next() {
                    return "w" + next++;
                }
            };
        }
    }

    /** Counts what goes through the methods that it overrides. */
    static class Counting extends ArrayList<String> {
        int added;
        int removed;

        @Override
        public boolean add(String s) {
            added++;
            return super.add(s);
        }

        @Override
        public String remove(int index) {
            removed++;
            return super.remove(index);
        }

        void cut(int from, int to) {
            removeRange(from, to);
        }

        int changes() {
            return modCount;
        }
    }

    record Countdown(int from) implements Iterable<Integer> {
        @Override
        public Iterator<Integer> iterator() {
            return new Iterator<>() {
                int next = from;

                @Override
                public boolean hasNext() {
                    return next > 0;
                }

                @Override
                public Integer next() {
                    if (next == 0) throw new NoSuchElementException("over");
                    return next--;
                }
            };
        }
    }

    static void range() {
        List<Integer> range = new Range(3, 8);
        System.out.println(range + " " + range.hashCode() + " " + range.contains(5) + range.contains("5") + range.indexOf(7) + range.lastIndexOf(3) + range.indexOf(8) + range.isEmpty());
        System.out.println(range.equals(new ArrayList<>(range)) + " " + new ArrayList<>(range).equals(range) + range.equals(new Range(3, 9)) + range.containsAll(new Range(4, 6)) + (range instanceof RandomAccess) + (range.subList(1, 2) instanceof RandomAccess));
        System.out.println(range.subList(1, 4) + " " + range.subList(1, 4).subList(1, 2) + Arrays.toString(range.toArray()) + Arrays.toString(range.toArray(new Integer[7])));
        fails("add", () -> range.add(1));
        fails("add", () -> range.add(0, 1));
        fails("addAll", () -> range.addAll(new Range(0, 1)));
        fails("addAll", () -> range.addAll(9, new Range(0, 1)));
        fails("set", () -> range.set(0, 1));
        fails("remove", () -> range.remove(0));
        fails("remove", () -> range.remove((Object) 3));
        fails("removeAll", () -> range.removeAll(range));
        fails("removeIf", () -> range.removeIf(i -> i == 9));
        fails("removeIf", () -> range.removeIf(i -> i == 4));
        fails("clear", range::clear);
        fails("clear", () -> new Range(0, 0).clear());
        fails("sort", () -> range.sort(null));
        fails("replaceAll", () -> range.replaceAll(i -> i));
        fails("get", () -> range.get(5));
        fails("subList", () -> range.subList(0, 6));
        fails("listIterator", () -> range.listIterator(6));
        ListIterator<Integer> it = range.listIterator(5);
        fails("next", it::next);
        System.out.println(it.previous() + " " + it.previousIndex());
        fails("remove", it::remove);
        fails("set", () -> it.set(0));
        fails("add", () -> it.add(0));
    }

    static void backwards() {
        Backwards<String> list = new Backwards<>();
        for (String s : new String[] {"d", "a", "c", "b"}) list.add(s);
        System.out.println(list + " " + list.list + " " + list.changes());
        list.sort(null);
        list.addAll(1, new ArrayList<>(list));
        System.out.println(list + " " + list.list + " " + list.changes());
        list.subList(1, 5).clear();
        System.out.println(list + " " + list.changes() + " " + list.removeIf(s -> s.equals("c")) + list.remove("d") + list.removeAll(new ArrayList<>(list.subList(0, 1))) + list);
        ListIterator<String> it = list.listIterator();
        it.add("1");
        it.add("2");
        it.next();
        it.set("3");
        it.previous();
        it.remove();
        System.out.println(list + " " + it.nextIndex() + it.hasNext());
        list.add("late");
        fails("next", it::next);
        fails("previous", it::previous);
        list.clear();
        System.out.println(list + " " + list.changes());
    }

    static void collections() {
        for (int[] sizes : new int[][] {{3, 3}, {3, 1}, {1, 3}, {0, 2}, {2, 0}}) {
            Collection<String> wrong = new Wrong(sizes[0], sizes[1]);
            System.out.println(wrong + " " + Arrays.toString(wrong.toArray()) + Arrays.toString(wrong.toArray(new String[0])) + Arrays.toString(wrong.toArray(new String[] {"1", "2", "3", "4"})) + Arrays.toString(wrong.toArray(new String[] {"1", "2"})));
        }
        Collection<String> some = new Wrong(2, 2);
        fails("add", () -> some.add(""));
        fails("addAll", () -> some.addAll(some));
        fails("remove", () -> some.remove("w1"));
        System.out.println(some.remove("w2") + " " + some.contains("w1") + some.contains(null) + some.isEmpty());
        fails("clear", some::clear);
        fails("removeAll", () -> some.removeAll(some));
        fails("retainAll", () -> some.retainAll(null));
        System.out.println(some.retainAll(some));
    }

    static void counting() {
        Counting list = new Counting();
        list.add("a");
        list.addAll(new Wrong(4, 4));
        list.remove("w0");
        list.remove(0);
        Iterator<String> it = list.iterator();
        it.next();
        it.remove();
        System.out.println(list + " " + list.added + " " + list.removed + " " + list.changes());
        list.cut(0, 1);
        fails("cut", () -> list.cut(1, 0));
        System.out.println(list + " " + list.changes() + " " + list.getClass().getSuperclass());
    }

    static void iterables() {
        int sum = 0;
        for (int i : new Countdown(4)) sum += i;
        System.out.println(sum);
        new Countdown(3).forEach(i -> System.out.print(i + " "));
        Iterator<Integer> it = new Countdown(3).iterator();
        it.next();
        it.forEachRemaining(i -> System.out.print(i + ";"));
        System.out.println();
        fails("next", it::next);
        fails("remove", it::remove);
        fails("forEach", () -> new Countdown(3).forEach(null));
        Iterable<String> lambda = () -> new Wrong(0, 2).iterator();
        for (String s : lambda) System.out.print(s + ".");
        System.out.println();
        try {
            for (Object o : new Backwards<>()) System.out.println(o);
        } catch (ConcurrentModificationException e) {
            System.out.println(e);
        }
    }

    public static void main(String[] args) {
        range();
        backwards();
        collections();
        counting();
        iterables();
    }
}
