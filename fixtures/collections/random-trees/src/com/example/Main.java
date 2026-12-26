package com.example;

import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.NavigableSet;
import java.util.Random;
import java.util.TreeMap;
import java.util.TreeSet;

/** Random calls on trees and on parts of them. The comparator notes what it is asked, so the trees need the shape of Java's. */
public class Main {
    private static int hash;
    private static int asked;

    private static void note(Object value) {
        hash = hash * 31 + (value == null ? 7 : value.hashCode());
    }

    private static final class Noting implements Comparator<Integer> {
        public int compare(Integer a, Integer b) {
            asked = asked * 31 + a * 64 + b;
            return Integer.compare(a, b);
        }
    }

    private static NavigableMap<Integer, Integer> part(NavigableMap<Integer, Integer> map, Random random) {
        int from = random.nextInt(64);
        int to = random.nextInt(64);
        boolean first = random.nextBoolean();
        boolean second = random.nextBoolean();
        try {
            return switch (random.nextInt(5)) {
                case 0 -> map.subMap(from, first, to, second);
                case 1 -> map.headMap(to, first);
                case 2 -> map.tailMap(from, first);
                case 3 -> map.descendingMap();
                default -> map;
            };
        } catch (IllegalArgumentException e) {
            note(e.getMessage());
            return map;
        }
    }

    private static void step(NavigableMap<Integer, Integer> map, Random random) {
        int key = random.nextInt(64);
        int value = random.nextInt(1000);
        switch (random.nextInt(24)) {
            case 0, 1, 2, 3 -> note(map.put(key, value));
            case 4 -> note(map.remove(key));
            case 5 -> note(map.get(key));
            case 6 -> note(map.floorEntry(key));
            case 7 -> note(map.lowerKey(key));
            case 8 -> note(map.ceilingKey(key));
            case 9 -> note(map.higherEntry(key));
            case 10 -> note(random.nextInt(3) == 0 ? map.pollFirstEntry() : map.firstEntry());
            case 11 -> note(random.nextInt(3) == 0 ? map.pollLastEntry() : map.lastEntry());
            case 12 -> note(map.merge(key, value, (a, b) -> (a + b) % 5 == 0 ? null : a + b));
            case 13 -> note(map.compute(key, (k, v) -> v == null ? k : v % 3 == 0 ? null : v + 1));
            case 14 -> note(map.computeIfAbsent(key, k -> k % 4 == 0 ? null : k));
            case 15 -> note(map.computeIfPresent(key, (k, v) -> v % 2 == 0 ? null : v * 2));
            case 16 -> note(map.putIfAbsent(key, value));
            case 17 -> {
                for (Iterator<Map.Entry<Integer, Integer>> it = map.entrySet().iterator(); it.hasNext(); ) {
                    Map.Entry<Integer, Integer> entry = it.next();
                    note(entry);
                    if (random.nextInt(6) == 0) it.remove();
                    else if (random.nextInt(6) == 0) note(entry.setValue(value));
                }
            }
            case 18 -> {
                NavigableSet<Integer> keys = random.nextBoolean() ? map.navigableKeySet() : map.descendingKeySet();
                for (Iterator<Integer> it = keys.descendingIterator(); it.hasNext(); ) {
                    note(it.next());
                    if (random.nextInt(6) == 0) it.remove();
                }
                note(keys.remove(key));
            }
            case 19 -> note(map.values().remove(value % 64));
            case 20 -> note(map.entrySet().remove(Map.entry(key, key)));
            case 21 -> {
                map.replaceAll((k, v) -> v + k);
                map.forEach((k, v) -> note(k * v));
            }
            case 22 -> note(map.size() * 2 + (map.containsKey(key) ? 1 : 0));
            default -> {
                if (random.nextInt(12) == 0) map.clear();
            }
        }
    }

    private static void run(int seed, Comparator<Integer> comparator) {
        Random random = new Random(seed);
        NavigableMap<Integer, Integer> map = new TreeMap<>(comparator);
        hash = 1;
        asked = 1;
        for (int i = 1; i <= 6000; i++) {
            NavigableMap<Integer, Integer> part = map;
            for (int depth = random.nextInt(4); depth > 0; depth--) part = part(part, random);
            try {
                step(part, random);
            } catch (IllegalArgumentException e) {
                note(e.getMessage());
            }
            if (i % 1000 == 0) System.out.println(map.size() + " " + hash + " " + asked + " " + map);
        }
    }

    /** Trees out of what is sorted already are made without the comparator. */
    private static void sorted() {
        asked = 1;
        TreeMap<Integer, Integer> grown = new TreeMap<>(new Noting());
        for (int count = 0; count < 40; count++) {
            TreeMap<Integer, Integer> copy = new TreeMap<>(grown);
            TreeSet<Integer> set = new TreeSet<>(grown.navigableKeySet());
            int before = asked;
            for (int i = 0; i < count; i += 3) {
                copy.remove(i);
                set.remove(i + 1);
                set.add(100 - i);
            }
            System.out.print(copy.size() + set.size() + " " + (asked - before) + " ");
            grown.put(count, -count);
        }
        System.out.println();
    }

    public static void main(String[] args) {
        run(1, null);
        run(2, new Noting());
        run(3, new Noting().reversed());
        run(4, Collections.reverseOrder());
        sorted();
        Map<String, Integer> words = new HashMap<>();
        for (String word : List.of("one", "two", "three", "four", "five", "six", "seven")) words.put(word, word.length());
        System.out.println(new TreeMap<>(words) + " " + new TreeSet<>(words.values()));
    }
}
