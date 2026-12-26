package com.example;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The order of these sets and maps is another one in each run of Java, so all is sorted here. */
public class Main {
    private static <T extends Comparable<T>> List<T> sorted(Iterable<T> all) {
        List<T> list = new ArrayList<>();
        for (T one : all) list.add(one);
        list.sort(null);
        return list;
    }

    private static void message(Runnable what) {
        try {
            what.run();
            System.out.println("nothing");
        } catch (RuntimeException e) {
            System.out.println(e);
        }
    }

    private static void sets() {
        Set<String> set = Set.of("one", "two", "three", "four");
        System.out.println(sorted(set) + " " + set.size() + " " + set.hashCode() + " " + set.contains("two") + " " + set.contains("five"));
        System.out.println(set.equals(new HashSet<>(set)) + " " + new HashSet<>(set).equals(set) + " " + set.equals(Set.of("one")));
        System.out.println(Set.of() + " " + Set.of(1) + " " + Set.of().isEmpty() + " " + sorted(Set.of(5, 3, 9, 1, 7, 2, 8, 4, 6, 0)));
        System.out.println(sorted(Set.of(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12)));
        System.out.println(sorted(Set.copyOf(Arrays.asList(3, 1, 3, 2))) + " " + (Set.copyOf(set) == set));
        System.out.println(Set.of(Set.of(1), Set.of(2)).contains(Set.of(2)) + " " + set.containsAll(List.of("one", "two")));
        message(() -> Set.of(1, 1));
        message(() -> Set.of(1, 2, 3, 2));
        message(() -> Set.of("a", null, "b"));
        message(() -> Set.of(1, 2, 3).contains(null));
        message(() -> set.add("x"));
        message(() -> set.remove("one"));
        message(() -> set.clear());
        message(() -> set.iterator().remove());
        message(() -> set.removeIf(word -> true));
        message(() -> set.retainAll(set));
        message(() -> Set.copyOf(Arrays.asList(1, null)));
        message(() -> {
            Iterator<Integer> it = Set.of(1).iterator();
            it.next();
            it.next();
        });
    }

    private static void maps() {
        Map<String, Integer> map = Map.of("one", 1, "two", 2, "three", 3);
        System.out.println(sorted(map.keySet()) + " " + sorted(map.values()) + " " + map.hashCode() + " " + map.get("two") + " " + map.get("ten"));
        System.out.println(map.containsKey("one") + " " + map.containsValue(4) + " " + map.getOrDefault("x", 0) + " " + map.equals(new HashMap<>(map)));
        System.out.println(Map.of() + " " + Map.of("k", "v") + " " + Map.of().isEmpty() + " " + new HashMap<>(map).size());
        System.out.println(Map.entry("k", 2) + " " + Map.entry("k", 2).equals(Map.ofEntries(Map.entry("k", 2)).entrySet().iterator().next()));
        System.out.println(sorted(Map.ofEntries(Map.entry(3, "c"), Map.entry(1, "a"), Map.entry(2, "b")).values()) + " " + (Map.copyOf(map) == map));
        int sum = 0;
        for (Map.Entry<String, Integer> entry : map.entrySet()) sum += entry.getKey().length() * entry.getValue();
        System.out.println(sum + " " + map.entrySet().contains(Map.entry("one", 1)));
        Map<String, Map<String, Integer>> nested = Map.of("outer", Map.of("inner", 1));
        System.out.println(nested + " " + nested.get("outer").get("inner"));
        message(() -> Map.of("a", 1, "a", 2));
        message(() -> Map.of("a", null));
        message(() -> Map.of(1, 1, null, 2));
        message(() -> Map.entry(null, 1));
        message(() -> Map.entry(1, 1).setValue(2));
        message(() -> map.put("x", 1));
        message(() -> map.remove("one"));
        message(() -> map.clear());
        message(() -> map.merge("one", 1, Integer::sum));
        message(() -> map.keySet().remove("one"));
        message(() -> map.values().clear());
        message(() -> map.containsKey(null));
        message(() -> map.get(null));
        message(() -> map.containsValue(null));
        message(() -> map.entrySet().iterator().next().setValue(3));
    }

    public static void main(String[] args) {
        sets();
        maps();
    }
}
