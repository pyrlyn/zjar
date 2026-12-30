package com.example;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.NavigableSet;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;

/** TreeMap and TreeSet at their limits, and the views of them. */
public class Main {
    private static void message(Runnable what) {
        try {
            what.run();
            System.out.println("nothing");
        } catch (RuntimeException e) {
            System.out.println(e);
        }
    }

    private static void maps() {
        TreeMap<String, Integer> map = new TreeMap<>();
        message(() -> map.firstKey());
        message(() -> map.lastKey());
        message(() -> map.put(null, 1));
        message(() -> map.get(null));
        message(() -> map.remove(null));
        message(() -> map.merge("a", null, (a, b) -> a));
        message(() -> map.computeIfAbsent("a", null));
        System.out.println(map + " " + map.firstEntry() + " " + map.pollLastEntry() + " " + map.floorKey("a") + " " + map.isEmpty() + " " + map.comparator());
        for (String word : "the quick brown fox jumps over the lazy dog".split(" ")) map.merge(word, 1, Integer::sum);
        System.out.println(map + " " + map.firstEntry() + " " + map.lastKey() + " " + map.floorKey("g") + " " + map.higherKey("the"));
        message(() -> map.put(null, 1));
        message(() -> map.containsKey(null));
        message(() -> map.firstEntry().setValue(4));
        message(() -> map.computeIfAbsent("a", key -> map.put("b", 1)));
        message(() -> map.compute("b", (key, value) -> map.remove("dog")));
        message(() -> {
            for (String key : map.keySet()) map.remove(key);
        });
        message(() -> map.forEach((key, value) -> map.put(key + key, value)));
        System.out.println(map + " " + map.containsValue(2) + " " + map.containsValue(null) + " " + map.equals(new TreeMap<>((Map<String, Integer>) map)) + " " + map.hashCode());
        System.out.println(map.keySet() + " " + map.values() + " " + map.entrySet() + " " + map.descendingKeySet());
        System.out.println(map.replace("fox", 7) + " " + map.replace("fox", 6, 8) + " " + map.replace("fox", 7, 8) + " " + map.get("fox") + " " + map.replace("wolf", 1) + " " + map.getOrDefault("wolf", 0));
        Map.Entry<String, Integer> live = map.entrySet().iterator().next();
        live.setValue(50);
        System.out.println(live + " " + map.firstEntry().equals(live) + " " + map.firstEntry());
    }

    private static void parts() {
        NavigableMap<Integer, String> map = new TreeMap<>();
        for (int i = 0; i < 10; i++) map.put(i * 10, "v" + i);
        NavigableMap<Integer, String> middle = map.subMap(20, true, 60, false);
        System.out.println(middle + " " + middle.size() + " " + middle.firstKey() + " " + middle.lastEntry() + " " + middle.lowerKey(20) + " " + middle.ceilingKey(5) + " " + middle.floorKey(99));
        message(() -> middle.put(60, "x"));
        message(() -> middle.put(19, "x"));
        message(() -> middle.compute(60, (key, value) -> "x"));
        message(() -> middle.computeIfAbsent(60, key -> null));
        message(() -> middle.subMap(10, 30));
        message(() -> middle.subMap(30, true, 60, true));
        message(() -> middle.headMap(70));
        message(() -> middle.tailMap(0));
        message(() -> map.subMap(5, 4));
        message(() -> map.subMap(null, 4));
        message(() -> map.headMap(null));
        message(() -> map.headMap(0).firstKey());
        System.out.println(middle.get(60) + " " + middle.remove(60) + " " + middle.containsKey(20) + " " + middle.put(25, "new") + " " + middle.pollFirstEntry() + " " + map);
        NavigableMap<Integer, String> down = middle.descendingMap();
        System.out.println(down + " " + down.firstKey() + " " + down.higherKey(40) + " " + down.headMap(30, true) + " " + down.tailMap(30) + " " + down.subMap(50, 25) + " " + down.descendingMap().equals(middle));
        message(() -> down.subMap(25, 50));
        System.out.println(down.comparator().compare(1, 2) + " " + (down.comparator() == Collections.reverseOrder()));
        down.values().removeIf(value -> value.endsWith("4"));
        down.entrySet().clear();
        System.out.println(map + " " + down.isEmpty() + " " + middle.entrySet().size());
        SortedMap<Integer, String> tail = map.tailMap(70);
        map.put(75, "late");
        System.out.println(tail + " " + tail.keySet() + " " + tail.values());
    }

    private static void sets() {
        TreeSet<String> set = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        System.out.println(set.addAll(List.of("b", "C", "a", "B", "d")) + " " + set + " " + set.add("A") + " " + set.first() + " " + set.last() + " " + set.contains("c"));
        System.out.println(set.lower("b") + " " + set.floor("b") + " " + set.ceiling("bb") + " " + set.higher("d") + " " + set.descendingSet() + " " + set.headSet("c") + " " + set.tailSet("c") + " " + set.subSet("a", false, "c", true));
        for (Iterator<String> it = set.descendingIterator(); it.hasNext(); ) if (it.next().equals("C")) it.remove();
        System.out.println(set.pollFirst() + " " + set.pollLast() + " " + set + " " + set.remove("B") + " " + set.pollFirst() + " " + set.equals(Set.of()));
        message(() -> set.first());
        message(() -> set.iterator().next());
        message(() -> set.add(null));
        message(() -> new TreeSet<Object>().add(new int[0]));
        message(() -> new TreeSet<Object>(List.of("a", 1)));
        message(() -> new TreeSet<Integer>().contains(null));
        TreeSet<Integer> numbers = new TreeSet<>(List.of(5, 1, 4, 2, 3));
        SortedSet<Integer> view = numbers.headSet(4);
        message(() -> view.add(4));
        view.add(0);
        numbers.removeAll(List.of(1, 5));
        System.out.println(numbers + " " + view + " " + numbers.hashCode() + " " + numbers.containsAll(view) + " " + Arrays.toString(numbers.toArray(new Integer[0])));
        TreeSet<List<Integer>> lists = new TreeSet<>(Comparator.comparing(List::size));
        lists.add(List.of(1, 2));
        lists.add(new ArrayList<>());
        lists.add(List.of(3, 4));
        System.out.println(lists);
        PriorityQueue<Integer> queue = new PriorityQueue<>(numbers.descendingSet());
        queue.add(9);
        System.out.println(queue + " " + new PriorityQueue<>((Collection<Integer>) numbers.descendingSet()).poll());
    }

    private static void unmodifiable() {
        NavigableSet<Integer> set = new TreeSet<>(List.of(3, 1, 2));
        NavigableSet<Integer> fixed = Collections.unmodifiableNavigableSet(set);
        SortedSet<Integer> sorted = Collections.unmodifiableSortedSet(set);
        System.out.println(fixed + " " + fixed.first() + " " + fixed.higher(1) + " " + fixed.descendingSet() + " " + sorted.headSet(3) + " " + sorted.last() + " " + sorted.comparator() + " " + (Collections.unmodifiableSortedSet(sorted) == sorted));
        message(() -> fixed.pollFirst());
        message(() -> fixed.descendingSet().add(4));
        message(() -> sorted.subSet(1, 2).clear());
        message(() -> fixed.descendingIterator().remove());
        NavigableMap<Integer, String> map = new TreeMap<>(Map.of(1, "a", 2, "b"));
        NavigableMap<Integer, String> fixedMap = Collections.unmodifiableNavigableMap(map);
        SortedMap<Integer, String> sortedMap = Collections.unmodifiableSortedMap(map);
        System.out.println(fixedMap + " " + fixedMap.firstEntry() + " " + fixedMap.higherEntry(2) + " " + fixedMap.floorKey(5) + " " + fixedMap.descendingMap() + " " + fixedMap.navigableKeySet() + " " + sortedMap.tailMap(2) + " " + sortedMap.firstKey());
        message(() -> fixedMap.pollLastEntry());
        message(() -> fixedMap.lastEntry().setValue("c"));
        message(() -> sortedMap.put(3, "c"));
        message(() -> fixedMap.headMap(2, true).remove(1));
        System.out.println(Collections.emptySortedSet() + " " + Collections.emptyNavigableSet().size() + " " + Collections.emptySortedMap() + " " + Collections.emptyNavigableMap().firstEntry());
        message(() -> Collections.emptySortedSet().add(null));
        message(() -> Collections.<Integer>emptySortedSet().first());
    }

    public static void main(String[] args) {
        maps();
        parts();
        sets();
        unmodifiable();
    }
}
