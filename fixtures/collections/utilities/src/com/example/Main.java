package com.example;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.ListIterator;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/** The methods of java.util.Collections. */
public class Main {
    private static void message(Runnable what) {
        try {
            what.run();
            System.out.println("nothing");
        } catch (RuntimeException e) {
            System.out.println(e);
        }
    }

    private static void algorithms() {
        List<Integer> list = new ArrayList<>();
        for (int i = 0; i < 12; i++) list.add(i * 7 % 12);
        System.out.println(list + " " + Collections.max(list) + " " + Collections.min(list) + " " + Collections.max(list, Collections.reverseOrder()));
        Collections.sort(list);
        System.out.println(list + " " + Collections.binarySearch(list, 5) + " " + Collections.binarySearch(list, 40));
        Collections.shuffle(list, new Random(3));
        System.out.println(list);
        Collections.shuffle(list.subList(2, 5), new Random(4));
        System.out.println(list);
        Collections.sort(list, Collections.reverseOrder());
        System.out.println(list + " " + Collections.binarySearch(list, 3, Comparator.reverseOrder()) + " " + Collections.binarySearch(list, -3, Comparator.reverseOrder()));
        for (int distance : new int[] {3, -4, 0, 25, -12}) {
            Collections.rotate(list, distance);
            System.out.println(distance + " " + list);
        }
        Collections.reverse(list);
        Collections.swap(list, 0, 11);
        System.out.println(list);
        List<String> words = Arrays.asList("a", null, "b", "a", null, "b", "a");
        System.out.println(Collections.frequency(words, "a") + " " + Collections.frequency(words, null) + " " + Collections.replaceAll(words, null, "n") + " " + words + " " + Collections.replaceAll(words, "z", "y"));
        System.out.println(Collections.indexOfSubList(words, List.of("b", "a")) + " " + Collections.lastIndexOfSubList(words, List.of("b", "a")) + " " + Collections.indexOfSubList(words, List.of("b", "b")) + " " + Collections.indexOfSubList(words, List.of()));
        System.out.println(Collections.disjoint(words, List.of("x")) + " " + Collections.disjoint(words, Set.of("x", "b")) + " " + Collections.disjoint(new HashSet<>(words), words));
        Collections.copy(words, List.of("1", "2"));
        System.out.println(words);
        Collections.fill(words, "f");
        System.out.println(words + " " + Collections.addAll(new HashSet<>(words), "f", "f") + " " + Collections.addAll(new HashSet<>(words), "f", "g"));
        List<String> copy = Collections.list(Collections.enumeration(List.of("p", "q")));
        System.out.println(copy + " " + Collections.nCopies(3, "x") + " " + Collections.nCopies(3, "x").subList(1, 3) + " " + Collections.nCopies(0, 1));
        Set<String> linked = Collections.newSetFromMap(new LinkedHashMap<>());
        Collections.addAll(linked, "z", "y", "z", "x");
        System.out.println(linked + " " + linked.remove("y") + " " + linked.contains("y") + " " + linked);
    }

    private static void fixed() {
        System.out.println(Collections.emptyList() + " " + Collections.emptySet() + " " + Collections.emptyMap() + " " + (Collections.emptyList() == Collections.EMPTY_LIST));
        System.out.println(Collections.singleton(1) + " " + Collections.singletonList("one") + " " + Collections.singletonMap("k", null));
        System.out.println(Collections.emptyList().equals(new ArrayList<>()) + " " + Collections.singletonList(1).equals(List.of(1)) + " " + Collections.singletonMap(1, 2).equals(Map.of(1, 2)));
        System.out.println(Collections.singletonList(null).hashCode() + " " + Collections.singleton(null).hashCode() + " " + Collections.singletonMap(3, 5).hashCode() + " " + Collections.emptyList().hashCode());
        Enumeration<Object> none = Collections.emptyEnumeration();
        System.out.println(none.hasMoreElements() + " " + Collections.emptyIterator().hasNext() + " " + Collections.emptyListIterator().previousIndex());
        message(() -> Collections.emptyList().add(1));
        message(() -> Collections.emptyList().clear());
        message(() -> Collections.emptyList().get(0));
        message(() -> Collections.emptyList().iterator().next());
        message(() -> Collections.emptyMap().put(1, 2));
        message(() -> Collections.emptyMap().merge(1, 2, (a, b) -> a));
        message(() -> Collections.singletonList(1).set(0, 2));
        message(() -> Collections.singletonList(1).get(1));
        message(() -> Collections.singleton(1).remove(1));
        message(() -> Collections.singleton(1).add(2));
        message(() -> Collections.singletonMap(1, 2).entrySet().iterator().next().setValue(4));
        message(() -> Collections.nCopies(-1, 1));
        message(() -> Collections.nCopies(2, 1).get(2));
        message(() -> Collections.nCopies(2, 1).subList(1, 4));
        message(() -> Collections.copy(new ArrayList<>(), List.of(1)));
        message(() -> Collections.max(new ArrayList<Integer>()));
        message(() -> Collections.newSetFromMap(new HashMap<>(Map.of(1, true))));
        message(() -> none.nextElement());
    }

    private static void unmodifiable() {
        List<String> list = new ArrayList<>(List.of("b", "a"));
        List<String> view = Collections.unmodifiableList(list);
        list.add("c");
        System.out.println(view + " " + view.equals(list) + " " + (view.hashCode() == list.hashCode()) + " " + view.subList(1, 3) + " " + view.indexOf("c"));
        System.out.println((Collections.unmodifiableList(view) == view) + " " + Collections.unmodifiableCollection(list).equals(list));
        for (ListIterator<String> it = view.listIterator(3); it.hasPrevious(); ) System.out.print(it.previous() + " ");
        System.out.println();
        message(() -> view.add("d"));
        message(() -> view.sort(null));
        message(() -> view.removeIf(word -> false));
        message(() -> view.listIterator().set("x"));
        message(() -> view.subList(0, 1).clear());
        message(() -> view.get(7));
        message(() -> Collections.unmodifiableList(null));
        Map<String, Integer> map = new LinkedHashMap<>();
        map.put("x", 1);
        map.put("y", 2);
        Map<String, Integer> fixed = Collections.unmodifiableMap(map);
        System.out.println(fixed + " " + fixed.equals(map) + " " + fixed.keySet() + " " + fixed.values() + " " + fixed.entrySet() + " " + fixed.getOrDefault("z", 0));
        message(() -> fixed.put("x", 3));
        message(() -> fixed.entrySet().iterator().next().setValue(3));
        message(() -> fixed.keySet().remove("x"));
        message(() -> fixed.entrySet().toArray(new Map.Entry<?, ?>[0])[0].setValue(null));
        message(() -> fixed.computeIfAbsent("x", key -> 1));
        fixed.forEach((key, value) -> System.out.print(key + value + " "));
        fixed.entrySet().forEach(entry -> System.out.print(entry + " "));
        System.out.println(fixed.entrySet().contains(Map.entry("x", 1)));
        Iterator<Integer> values = Collections.unmodifiableSet(new HashSet<>(List.of(4))).iterator();
        System.out.println(values.next());
        message(values::remove);
        Collection<List<String>> nested = Collections.unmodifiableCollection(List.of(view, Collections.emptyList()));
        System.out.println(nested);
    }

    private static void comparators() {
        Comparator<String> length = Comparator.comparing(String::length);
        System.out.println((Collections.reverseOrder(Collections.reverseOrder(length)) == length) + " " + (Collections.<String>reverseOrder(null) == Collections.<String>reverseOrder()));
        System.out.println(Collections.reverseOrder(length).equals(Collections.reverseOrder(length)) + " " + (Collections.<Integer>reverseOrder().reversed() == Comparator.<Integer>naturalOrder()));
        List<String> words = new ArrayList<>(List.of("ccc", "a", "bb", "dd"));
        words.sort(Collections.reverseOrder(length));
        System.out.println(words);
        message(() -> Collections.<String>reverseOrder().compare(null, "a"));
        message(() -> Collections.<String>reverseOrder().compare("a", null));
    }

    public static void main(String[] args) {
        algorithms();
        fixed();
        unmodifiable();
        comparators();
    }
}
