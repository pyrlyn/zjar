package com.example;

import java.util.AbstractMap;
import java.util.AbstractSet;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.ConcurrentModificationException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;

public class Main {
    enum Color { RED, GREEN, BLUE }

    record Point(int x, int y) {}

    private static Map<String, Integer> count(String text) {
        Map<String, Integer> counts = new HashMap<>();
        for (String word : text.split(" ")) counts.merge(word, 1, Integer::sum);
        return counts;
    }

    private static void words() {
        Map<String, Integer> counts = count("the cat and the dog and the bird sat on the mat");
        System.out.println(counts + " " + counts.size() + " " + counts.hashCode());
        List<Map.Entry<String, Integer>> entries = new ArrayList<>(counts.entrySet());
        entries.sort(Map.Entry.<String, Integer>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()));
        System.out.println(entries);
        for (Map.Entry<String, Integer> entry : counts.entrySet()) if (entry.getKey().length() == 3) entry.setValue(entry.getValue() * 10);
        System.out.println(counts.keySet() + " " + counts.values());
        System.out.println(counts.equals(count("the cat")) + " " + counts.entrySet().contains(new AbstractMap.SimpleEntry<>("cat", 10)));
        counts.replaceAll((word, number) -> number + word.length());
        System.out.println(counts);
        counts.values().removeIf(number -> number > 20);
        counts.keySet().remove("on");
        System.out.println(counts);
    }

    /** The map in a map is not the map itself, nor is the set in a set. */
    private static void nested() {
        Map<Integer, Map<Integer, String>> table = new HashMap<>();
        for (int i = 0; i < 5; i++) table.computeIfAbsent(i % 2, key -> new HashMap<>()).put(i, "cell " + i);
        System.out.println(table);
        Map<Integer, List<String>> groups = new HashMap<>();
        for (String word : List.of("one", "two", "three", "four", "five")) groups.computeIfAbsent(word.length(), key -> new ArrayList<>()).add(word);
        System.out.println(groups);
        Set<Set<String>> sets = new HashSet<>();
        sets.add(new HashSet<>(List.of("a", "b")));
        System.out.println(sets.add(new HashSet<>(Arrays.asList("b", "a", "b"))) + " " + sets);
        List<Map<String, Set<Integer>>> deep = new ArrayList<>();
        deep.add(new HashMap<>());
        deep.get(0).put("x", new HashSet<>(List.of(3, 1, 2)));
        System.out.println(deep);
    }

    private static void keys() {
        Map<Object, Object> map = new HashMap<>();
        map.put(null, "nothing");
        map.put(1, "int");
        map.put(1L, "long");
        map.put('1', "char");
        map.put("1", "string");
        map.put(1.0, "double");
        map.put(new Point(1, 1), "point");
        map.put(List.of(1), "list");
        System.out.println(map.size() + " " + map.get(null) + " " + map.get(1) + " " + map.get(1L) + " " + map.get('1') + " " + map.get("1"));
        System.out.println(map.get(1.0) + " " + map.get(new Point(1, 1)) + " " + map.get(List.of(1)) + " " + map.get(new Point(1, 2)));
        System.out.println(map.remove(null) + " " + map.remove(null) + " " + map.containsKey(null));
        Map<Color, Integer> colors = new HashMap<>();
        for (Color color : Color.values()) colors.put(color, color.ordinal());
        System.out.println(colors.get(Color.BLUE) + " " + colors.containsKey(Color.RED) + " " + colors.size());
    }

    private static void message(Runnable what) {
        try {
            what.run();
            System.out.println("nothing");
        } catch (RuntimeException e) {
            System.out.println(e);
        }
    }

    private static void failures() {
        Map<String, Integer> map = new HashMap<>(Map.of("a", 1));
        message(() -> new HashMap<>(-1));
        message(() -> new HashMap<>(1, 0));
        message(() -> new HashMap<>(1, Float.NaN));
        message(() -> new HashSet<>(-5));
        message(() -> new HashMap<String, String>((Map<String, String>) null));
        message(() -> new HashSet<String>((Collection<String>) null));
        message(() -> map.merge("b", null, Integer::sum));
        message(() -> map.compute("b", null));
        message(() -> map.keySet().add("c"));
        message(() -> map.values().add(3));
        message(() -> map.entrySet().iterator().remove());
        message(() -> map.computeIfAbsent("b", key -> map.put("c", 2) == null ? 1 : 2));
        message(() -> {
            Iterator<String> it = map.keySet().iterator();
            while (it.hasNext()) it.next();
            it.next();
        });
        message(() -> {
            for (String key : map.keySet()) map.put(key + key, 1);
        });
        System.out.println(map);
        try {
            new HashSet<>().iterator().next();
        } catch (NoSuchElementException e) {
            System.out.println(e.getMessage());
        }
    }

    /** What a class of the program gets from the abstract ones. */
    private static final class Squares extends AbstractMap<Integer, Integer> {
        private final int count;

        Squares(int count) {
            this.count = count;
        }

        public Set<Map.Entry<Integer, Integer>> entrySet() {
            return new AbstractSet<>() {
                public int size() {
                    return count;
                }

                public Iterator<Map.Entry<Integer, Integer>> iterator() {
                    return new Iterator<>() {
                        private int i;

                        public boolean hasNext() {
                            return i < count;
                        }

                        public Map.Entry<Integer, Integer> next() {
                            return new SimpleImmutableEntry<>(i, i * i++);
                        }
                    };
                }
            };
        }
    }

    private static void own() {
        Map<Integer, Integer> squares = new Squares(6);
        System.out.println(squares + " " + squares.get(4) + " " + squares.get(9) + " " + squares.containsKey(5) + " " + squares.containsValue(16));
        System.out.println(squares.keySet() + " " + squares.values() + " " + squares.getOrDefault(7, -1));
        System.out.println(squares.equals(new HashMap<>(squares)) + " " + new HashMap<>(squares).equals(squares) + " " + squares.hashCode());
        message(() -> squares.put(1, 2));
        message(() -> squares.remove(3));
        message(() -> squares.entrySet().iterator().next().setValue(3));
    }

    public static void main(String[] args) {
        words();
        nested();
        keys();
        failures();
        own();
    }
}
