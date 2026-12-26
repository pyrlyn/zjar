package com.example;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.ListIterator;
import java.util.RandomAccess;

/** List.of, List.copyOf and Arrays.asList: what they allow, and what they throw for the rest. */
public class Main {
    interface Action {
        void run();
    }

    static void fails(String name, Action action) {
        try {
            action.run();
            System.out.println(name + ": nothing");
        } catch (RuntimeException e) {
            System.out.println(name + ": " + e);
        }
    }

    static void sizes() {
        List<List<Integer>> all = new ArrayList<>();
        all.add(List.of());
        all.add(List.of(1));
        all.add(List.of(1, 2));
        all.add(List.of(1, 2, 3));
        all.add(List.of(1, 2, 3, 4));
        all.add(List.of(1, 2, 3, 4, 5));
        all.add(List.of(1, 2, 3, 4, 5, 6));
        all.add(List.of(1, 2, 3, 4, 5, 6, 7));
        all.add(List.of(1, 2, 3, 4, 5, 6, 7, 8));
        all.add(List.of(1, 2, 3, 4, 5, 6, 7, 8, 9));
        all.add(List.of(1, 2, 3, 4, 5, 6, 7, 8, 9, 10));
        all.add(List.of(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11));
        all.add(List.of(new Integer[] {4, 5, 4}));
        for (List<Integer> list : all) {
            System.out.println(list + " " + list.size() + list.isEmpty() + list.hashCode() + list.equals(new ArrayList<>(list)) + new ArrayList<>(list).equals(list) + " " + list.indexOf(2) + list.lastIndexOf(4) + list.contains(4) + list.getClass().getName());
        }
    }

    static void look(String name, List<String> list) {
        System.out.println(name + " " + list + " " + list.getClass().getName() + (list instanceof RandomAccess) + (list instanceof Serializable));
        for (int index : new int[] {-1, 0, 1, 2, 3}) {
            fails("get " + index, () -> System.out.println(list.get(index)));
            fails("listIterator " + index, () -> System.out.println(list.listIterator(index).nextIndex()));
        }
        fails("contains", () -> System.out.println(list.contains(null)));
        fails("indexOf", () -> System.out.println(list.indexOf(null)));
        fails("lastIndexOf", () -> System.out.println(list.lastIndexOf(null)));
        fails("containsAll", () -> System.out.println(list.containsAll(list)));
        fails("add", () -> list.add("x"));
        fails("add at", () -> list.add(0, "x"));
        fails("addAll", () -> list.addAll(new ArrayList<>()));
        fails("addAll", () -> list.addAll(list));
        fails("addAll at", () -> list.addAll(0, new ArrayList<>()));
        fails("remove", () -> list.remove("x"));
        fails("remove", () -> list.remove("a"));
        fails("remove at", () -> list.remove(0));
        fails("removeAll", () -> list.removeAll(new ArrayList<>()));
        fails("removeIf", () -> list.removeIf(s -> false));
        fails("removeIf", () -> list.removeIf(s -> true));
        fails("retainAll", () -> list.retainAll(list));
        fails("clear", list::clear);
        fails("set", () -> System.out.println(list.set(0, "s") + list));
        fails("sort", () -> list.sort(null));
        fails("replaceAll", () -> list.replaceAll(s -> s + "'"));
        fails("subList", () -> System.out.println(list.subList(0, 1) + list.subList(0, 1).getClass().getName()));
        fails("subList", () -> list.subList(-1, 1));
        fails("subList", () -> list.subList(1, 0));
        fails("subList", () -> list.subList(0, 9));
        Object[] array = list.toArray();
        String[] strings = list.toArray(new String[0]);
        String[] large = list.toArray(new String[] {"1", "2", "3", "4"});
        System.out.println(Arrays.toString(array) + array.getClass().getName() + Arrays.toString(strings) + Arrays.toString(large));
        fails("toArray", () -> list.toArray((String[]) null));
        System.out.println(list);
    }

    static void walk(String name, List<String> list) {
        Iterator<String> it = list.iterator();
        fails("remove", it::remove);
        while (it.hasNext()) System.out.print(it.next() + ",");
        fails("next", it::next);
        fails("remove", it::remove);
        ListIterator<String> both = list.listIterator(list.size());
        while (both.hasPrevious()) System.out.print(both.previousIndex() + both.previous() + ",");
        fails("previous", both::previous);
        fails("next", () -> System.out.println(both.next()));
        fails("add", () -> both.add("x"));
        fails("set", () -> both.set("x"));
        fails("remove", both::remove);
        list.forEach(s -> System.out.print(s + "."));
        list.iterator().forEachRemaining(s -> System.out.print(s + "."));
        System.out.println();
        fails("forEach", () -> list.forEach(null));
        fails("iterator", () -> list.iterator().forEachRemaining(null));
    }

    static void nulls() {
        String no = null;
        fails("of", () -> List.of(no));
        fails("of", () -> List.of("a", no));
        fails("of", () -> List.of(no, "a"));
        fails("of", () -> List.of("a", "b", no));
        fails("of", () -> List.of((String[]) null));
        fails("of", () -> List.of(new String[] {"a", null}));
        fails("of", () -> List.of(new String[] {null}));
        fails("copyOf", () -> List.copyOf(null));
        fails("copyOf", () -> List.copyOf(Arrays.asList("a", null)));
        fails("asList", () -> Arrays.asList((String[]) null));
    }

    static void same() {
        List<String> ab = List.of("a", "b");
        System.out.println((List.copyOf(ab) == ab) + " " + (List.of() == List.of()) + (List.copyOf(new ArrayList<>()) == List.of()) + (List.copyOf(Arrays.asList("a", "b")) == ab) + List.copyOf(Arrays.asList("a", "b")).equals(ab));
        List<String> part = List.of("a", "b", "c", "d").subList(1, 3);
        System.out.println(part + " " + (List.copyOf(part) == part) + part.equals(Arrays.asList("b", "c")) + part.hashCode());
        String[] array = {"a", "b", "c"};
        List<String> view = Arrays.asList(array);
        List<String> copy = List.of(array);
        array[1] = "B";
        view.set(2, "C");
        System.out.println(view + " " + copy + Arrays.toString(array));
        view.sort(null);
        view.replaceAll(s -> s + s);
        System.out.println(view + " " + Arrays.toString(array));
        Integer[] numbers = {3, 1, 2};
        Arrays.asList(numbers).sort((a, b) -> b - a);
        System.out.println(Arrays.toString(numbers));
        System.out.println(Arrays.asList(1, null, 3) + " " + Arrays.asList(1, null, 3).indexOf(null) + Arrays.asList(1, null, 3).contains(null) + Arrays.asList(1, null, 3).hashCode() + Arrays.asList());
        List<Object> objects = Arrays.asList((Object[]) new String[1]);
        fails("store", () -> objects.set(0, 1));
        System.out.println(objects + " " + objects.toArray().getClass().getName());
        Object[] own = Arrays.asList("x", "y").toArray();
        own[0] = 1;
        System.out.println(Arrays.toString(own));
    }

    /** Says when it is compared. */
    record Loud(String name) {
        @Override
        public boolean equals(Object o) {
            System.out.print(name + "=" + (o instanceof Loud ? ((Loud) o).name : o) + " ");
            return o instanceof Loud && ((Loud) o).name.equals(name);
        }

        @Override
        public int hashCode() {
            System.out.print(name + "# ");
            return name.hashCode();
        }
    }

    static void nested() {
        List<List<Integer>> table = List.of(List.of(1, 2, 3), List.of(), List.of(4), Arrays.asList(5, 6), new ArrayList<>(List.of(7)));
        System.out.println(table + " " + table.hashCode() + table.equals(List.copyOf(new ArrayList<>(table))));
        table.get(4).add(8);
        List<List<List<Integer>>> deep = Arrays.asList(table, List.of(table.get(0)), table.subList(1, 3));
        System.out.println(deep + " " + deep.contains(table) + deep.indexOf(List.of(List.of(1, 2, 3))));
        List<Object> mixed = List.of("text", 1, 2.5, 'c', List.of("in"), new int[0].length);
        System.out.println(mixed);
    }

    static void order() {
        List<Loud> two = List.of(new Loud("a"), new Loud("b"));
        List<Loud> three = List.of(new Loud("a"), new Loud("b"), new Loud("c"));
        List<Loud> view = Arrays.asList(new Loud("a"), new Loud("b"), new Loud("c"));
        for (List<Loud> list : List.of(two, three, view, three.subList(0, 2), view.subList(0, 2), new ArrayList<>(three))) {
            System.out.println(list.contains(new Loud("b2")));
            System.out.println(list.indexOf(new Loud("b")) + " " + list.lastIndexOf(new Loud("a")));
            System.out.println(list.equals(three) + " " + list.equals(two) + " " + three.equals(list));
            System.out.println(list.hashCode());
            System.out.println(list.containsAll(two));
        }
        Iterator<Loud> it = three.iterator();
        ListIterator<Loud> both = (ListIterator<Loud>) it;
        fails("hasPrevious", both::hasPrevious);
        fails("nextIndex", both::nextIndex);
        fails("previousIndex", both::previousIndex);
        fails("previous", both::previous);
        System.out.println(it.getClass().getName() + " " + view.iterator().getClass().getName() + " " + view.listIterator().getClass().getName() + " " + view.getClass().getSimpleName());
    }

    public static void main(String[] args) {
        sizes();
        look("of", List.of());
        look("of", List.of("a"));
        look("of", List.of("a", "b"));
        look("of", List.of("a", "b", "a"));
        look("part", List.of("a", "b", "a", "c").subList(0, 3));
        look("part", List.of("a", "b").subList(0, 2));
        look("asList", Arrays.asList("a", "b", "a"));
        look("part", Arrays.asList("a", "b", "a", "c").subList(0, 3));
        walk("of", List.of("a", "b"));
        walk("of", List.of("a", "b", "c"));
        walk("part", List.of("a", "b", "c").subList(1, 3));
        walk("asList", Arrays.asList("a", "b", "c"));
        nulls();
        same();
        nested();
        order();
    }
}
