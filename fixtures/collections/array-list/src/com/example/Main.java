package com.example;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.ListIterator;
import java.util.RandomAccess;

/** Every method of ArrayList, of its iterators and of its parts, and what they throw. */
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

    static List<String> of(String... elements) {
        List<String> list = new ArrayList<>();
        for (String element : elements) list.add(element);
        return list;
    }

    static List<String> letters() {
        return of("a", "b", "c", "d", "e", "f");
    }

    static void elements() {
        List<String> list = letters();
        System.out.println(list.size() + " " + list.isEmpty() + " " + list + " " + new ArrayList<String>().isEmpty() + new ArrayList<>(0));
        System.out.println(list.get(5) + list.set(1, "B") + list.remove(0) + list.remove("d") + list.remove("x") + list);
        list.add(0, "first");
        list.add(list.size(), null);
        list.add(2, "B");
        System.out.println(list + " " + list.indexOf("B") + list.lastIndexOf("B") + list.indexOf(null) + list.lastIndexOf(null) + list.indexOf("x") + list.contains("e") + list.contains(null) + list.contains(1));
        System.out.println(list.remove(null) + " " + list.remove(null) + " " + list);
        List<Integer> numbers = new ArrayList<>(3);
        for (int i = 0; i < 100; i++) numbers.add(i * i);
        numbers.remove(4);
        numbers.remove((Integer) 25);
        System.out.println(numbers + " " + numbers.hashCode());
        numbers.clear();
        System.out.println(numbers + " " + numbers.hashCode() + numbers.size());
        for (int index : new int[] {-1, 5, 6}) {
            List<String> five = of("0", "1", "2", "3", "4");
            fails("get", () -> five.get(index));
            fails("set", () -> five.set(index, ""));
            fails("remove", () -> five.remove(index));
            fails("add", () -> five.add(index, "+"));
            fails("addAll", () -> five.addAll(index, five));
            fails("listIterator", () -> five.listIterator(index));
            System.out.println(five);
        }
        fails("capacity", () -> new ArrayList<String>(-1));
        fails("collection", () -> new ArrayList<String>(null));
    }

    static void bulk() {
        List<String> list = letters();
        System.out.println(list.addAll(of("x", "y")) + " " + list.addAll(of()) + " " + list.addAll(2, list) + " " + list);
        System.out.println(list.removeAll(of("a", "f")) + " " + list.removeAll(of("a", "f")) + " " + list);
        System.out.println(list.retainAll(of("x", "b", "c")) + " " + list.retainAll(of("x", "b", "c")) + " " + list);
        System.out.println(list.containsAll(of("x", "x")) + " " + list.containsAll(of("x", "a")) + " " + list.containsAll(of()));
        System.out.println(list.removeIf(s -> s.equals("b")) + " " + list.removeIf(s -> s.equals("b")) + " " + list);
        list.replaceAll(s -> s + s);
        list.forEach(s -> System.out.print(s + ";"));
        System.out.println();
        fails("addAll", () -> list.addAll(null));
        fails("addAll", () -> list.addAll(0, null));
        fails("removeAll", () -> list.removeAll(null));
        fails("retainAll", () -> list.retainAll(null));
        fails("containsAll", () -> list.containsAll(null));
        fails("removeIf", () -> list.removeIf(null));
        fails("replaceAll", () -> list.replaceAll(null));
        fails("forEach", () -> list.forEach(null));
        List<Object> some = new ArrayList<>(letters());
        some.set(3, 3);
        // What contains() did not see before it threw stays.
        List<String> asked = new ArrayList<>() {
            @Override
            public boolean contains(Object o) {
                return ((String) o).compareTo("b") > 0;
            }
        };
        fails("removeAll", () -> some.removeAll(asked));
        System.out.println(some);
        fails("removeIf", () -> some.removeIf(o -> ((String) o).length() == 1));
        System.out.println(some);
        ArrayList<String> own = new ArrayList<>(letters());
        own.ensureCapacity(100);
        own.trimToSize();
        own.add("g");
        own.ensureCapacity(-1);
        System.out.println(own + " " + new ArrayList<>(own));
    }

    static void order() {
        List<String> list = of("pear", "Fig", "apple", "Kiwi", "fig", "date");
        list.sort(null);
        System.out.println(list);
        list.sort(String.CASE_INSENSITIVE_ORDER);
        System.out.println(list);
        list.sort(Comparator.comparing(String::length).thenComparing(Comparator.reverseOrder()));
        System.out.println(list);
        list.add(null);
        fails("sort", () -> list.sort(null));
        List<Object> mixed = new ArrayList<>(of("b"));
        mixed.add(1);
        fails("sort", () -> mixed.sort(null));
        fails("sort", () -> list.sort((a, b) -> {
            list.add("more");
            return 0;
        }));
        System.out.println(list.size());
    }

    static void arrays() {
        List<String> list = of("a", "b", "c");
        Object[] all = list.toArray();
        System.out.println(Arrays.toString(all) + all.getClass().getName());
        all[0] = 1;
        String[] large = {"1", "2", "3", "4", "5"};
        System.out.println((list.toArray(large) == large) + Arrays.toString(large));
        String[] exact = new String[3];
        System.out.println((list.toArray(exact) == exact) + Arrays.toString(exact));
        CharSequence[] small = list.toArray(new CharSequence[1]);
        System.out.println(Arrays.toString(small) + small.getClass().getName());
        System.out.println(list.toArray(String[]::new).length + " " + list);
        fails("toArray", () -> list.toArray((String[]) null));
        fails("toArray", () -> list.toArray(new Integer[0]));
        fails("toArray", () -> list.toArray(new Integer[7]));
    }

    static void iterators() {
        List<String> list = letters();
        Iterator<String> it = list.iterator();
        fails("remove", it::remove);
        while (it.hasNext()) if ("bdf".contains(it.next())) it.remove();
        System.out.println(list);
        fails("next", it::next);
        fails("remove", it::remove);
        ListIterator<String> both = list.listIterator(1);
        System.out.println(both.previousIndex() + both.next() + both.nextIndex() + both.previous() + both.previous() + both.hasPrevious() + both.hasNext());
        fails("previous", both::previous);
        both.set("A");
        both.add("z");
        fails("set", () -> both.set("?"));
        fails("remove", both::remove);
        both.next();
        both.remove();
        System.out.println(list + " " + both.nextIndex());
        it = list.iterator();
        it.next();
        it.forEachRemaining(s -> System.out.print(s + ";"));
        it.remove();
        System.out.println(list);
        Iterator<String> null_ = list.iterator();
        fails("forEachRemaining", () -> null_.forEachRemaining(null));

        // The list changes meanwhile.
        fails("for", () -> {
            for (String s : list) list.add(s);
        });
        fails("for", () -> {
            for (String s : list) if (s.equals("z")) list.remove(s);
        });
        System.out.println(list);
        fails("forEach", () -> list.forEach(s -> list.add("+")));
        fails("removeIf", () -> list.removeIf(s -> list.add("+")));
        fails("replaceAll", () -> list.replaceAll(s -> list.remove(0)));
        fails("forEachRemaining", () -> list.iterator().forEachRemaining(s -> list.clear()));
        ListIterator<String> old = list.listIterator();
        list.addAll(letters());
        fails("next", old::next);
        fails("previous", old::previous);
        fails("add", () -> old.add(""));
        old.nextIndex();
        System.out.println(list);
    }

    static void parts() {
        List<String> list = letters();
        List<String> part = list.subList(1, 5);
        System.out.println(part + " " + part.size() + part.get(0) + part.indexOf("e") + part.indexOf("a") + part.lastIndexOf("b") + part.contains("f") + part.isEmpty());
        part.set(0, "B");
        part.add("+");
        part.add(1, "-");
        part.remove("c");
        part.remove(0);
        System.out.println(part + " " + list);
        List<String> inner = part.subList(1, 3);
        inner.addAll(of("1", "2"));
        inner.addAll(0, of("0"));
        System.out.println(inner + " " + part + " " + list);
        inner.sort(null);
        inner.replaceAll(s -> s + "!");
        System.out.println(inner.removeIf(s -> s.startsWith("1")) + " " + inner.removeAll(of("2!")) + " " + inner.retainAll(of("0!", "d!")) + " " + inner + " " + part + " " + list);
        System.out.println(Arrays.toString(inner.toArray()) + Arrays.toString(inner.toArray(new String[3])) + inner.equals(of("0!", "d!")) + of("0!", "d!").equals(inner) + (inner.hashCode() == of("0!", "d!").hashCode()));
        ListIterator<String> it = inner.listIterator(1);
        it.next();
        it.remove();
        it.add("n");
        it.add("m");
        it.previous();
        it.set("M");
        System.out.println(inner + " " + part + " " + list + " " + it.nextIndex());
        inner.clear();
        System.out.println(inner + " " + part + " " + list);
        list.subList(0, 0).add("new");
        System.out.println(list);
        fails("part", part::size);
        fails("part", () -> part.get(0));
        fails("part", () -> part.add(""));
        fails("part", part::iterator);
        fails("part", part::toString);
        fails("part", () -> part.subList(0, 1));
        fails("part", () -> part.contains(""));
        fails("part", () -> part.equals(list));
        fails("part", part::hashCode);
        fails("part", part::clear);
        fails("part", part::toArray);
        List<String> three = letters().subList(2, 5);
        for (int index : new int[] {-1, 3, 4}) {
            fails("get", () -> three.get(index));
            fails("set", () -> three.set(index, ""));
            fails("remove", () -> three.remove(index));
            fails("addAll", () -> three.addAll(index, three.subList(0, 0)));
            fails("listIterator", () -> three.listIterator(index));
        }
        fails("add", () -> three.add(4, ""));
        fails("subList", () -> three.subList(-1, 1));
        fails("subList", () -> three.subList(1, 4));
        fails("subList", () -> three.subList(2, 1));
        fails("subList", () -> letters().subList(-1, 1));
        fails("subList", () -> letters().subList(1, 7));
        fails("subList", () -> letters().subList(2, 1));
        Iterator<String> each = three.iterator();
        each.next();
        three.add("later");
        fails("next", each::next);
        System.out.println(each.hasNext() + " " + three);
    }

    static void compare() {
        List<List<Integer>> lists = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            List<Integer> list = new ArrayList<>();
            for (int j = 0; j < i; j++) list.add(j);
            lists.add(list);
        }
        List<List<Integer>> same = new ArrayList<>(lists);
        System.out.println(lists + " " + lists.equals(same) + lists.equals(lists) + (lists.hashCode() == same.hashCode()) + lists.hashCode());
        same.get(3).set(2, null);
        System.out.println(lists.equals(same) + " " + lists.get(3).equals(lists.get(2)) + lists.get(2).equals(lists.get(3)) + lists.equals(null) + lists.equals("[]") + lists.get(3).hashCode());
        Object list = letters();
        System.out.println((list instanceof RandomAccess) + " " + (list instanceof Cloneable) + (list instanceof Serializable) + (list instanceof Collection) + (letters().subList(0, 1) instanceof RandomAccess));
        System.out.println(list.getClass() + " " + letters().iterator().getClass().getName() + " " + letters().subList(0, 1).getClass().getName());
    }

    public static void main(String[] args) {
        elements();
        bulk();
        order();
        arrays();
        iterators();
        parts();
        compare();
    }
}
