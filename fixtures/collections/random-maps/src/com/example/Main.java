package com.example;

import java.util.ArrayList;
import java.util.ConcurrentModificationException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/** Any order of operations leaves the entries in the order of Java, also when keys share a bucket. */
public class Main {
    /** Many of them have the same hash code. */
    private record Key(int id, int hash) {
        public int hashCode() {
            return hash;
        }
    }

    private static final Random RANDOM = new Random(17);

    private static Key key(int range, int spread) {
        int id = RANDOM.nextInt(range);
        return id == 0 ? null : new Key(id, id * 31 % spread * 0x100001);
    }

    private static String step(Map<Key, Integer> map, int range, int spread) {
        Key key = key(range, spread);
        int value = RANDOM.nextInt(6);
        switch (RANDOM.nextInt(16)) {
            case 0: case 1: case 2: case 3:
                return "put " + map.put(key, value == 0 ? null : value);
            case 4:
                return "remove " + map.remove(key);
            case 5:
                return "remove both " + map.remove(key, value);
            case 6:
                return "if absent " + map.putIfAbsent(key, value);
            case 7:
                return "replace " + map.replace(key, value) + " " + map.replace(key, value, value + 1);
            case 8:
                return "compute " + map.compute(key, (k, v) -> v == null ? (Integer) value : v > 3 ? null : (Integer) (v + 1));
            case 9:
                return "absent " + map.computeIfAbsent(key, k -> value == 1 ? null : (Integer) value);
            case 10:
                return "present " + map.computeIfPresent(key, (k, v) -> v == value ? null : (Integer) (v + value));
            case 11: case 12:
                return "merge " + map.merge(key, value, (a, b) -> a + b > 7 ? null : (Integer) (a + b));
            case 13:
                return "get " + map.get(key) + " " + map.getOrDefault(key, -1) + " " + map.containsKey(key) + " " + map.containsValue(value);
            case 14: {
                int removed = 0;
                for (Iterator<Map.Entry<Key, Integer>> it = map.entrySet().iterator(); it.hasNext(); ) {
                    Map.Entry<Key, Integer> entry = it.next();
                    if (entry.getValue() == null) entry.setValue(value);
                    else if (RANDOM.nextInt(12) == 0) {
                        it.remove();
                        removed++;
                    }
                }
                return "iterate " + removed;
            }
            default: {
                Map<Key, Integer> other = new HashMap<>();
                for (int i = RANDOM.nextInt(20); i > 0; i--) other.put(key(range, spread), i);
                if (RANDOM.nextInt(4) == 0) return "remove all " + map.keySet().removeAll(new ArrayList<>(other.keySet()));
                map.putAll(other);
                return "put all " + other.size();
            }
        }
    }

    private static void show(Map<Key, Integer> map) {
        StringBuilder text = new StringBuilder().append(map.size()).append(':');
        map.forEach((key, value) -> text.append(' ').append(key == null ? "null" : key.id()).append('=').append(value));
        System.out.println(text);
    }

    private static void maps(int range, int spread, Map<Key, Integer> map, int steps) {
        System.out.println("range " + range + ", spread " + spread);
        for (int i = 0; i < steps; i++) {
            String did = step(map, range, spread);
            if (i % 7 == 0) {
                System.out.println(did + " " + map.hashCode());
                show(map);
            }
        }
        System.out.println(new HashMap<>(map).equals(map) + " " + map.equals(new HashMap<>()));
        show(new HashMap<>(map));
        map.clear();
        System.out.println(map + " " + step(map, range, spread));
        show(map);
    }

    private static void sets(Set<String> set) {
        List<String> words = new ArrayList<>();
        for (int i = 0; i < 300; i++) {
            String word = Integer.toString(RANDOM.nextInt(1 << RANDOM.nextInt(12)), 36);
            words.add(word);
            boolean done = RANDOM.nextInt(3) == 0 ? set.remove(word) : set.add(word);
            if (i % 30 == 0) System.out.println(word + " " + done + " " + set.contains(words.get(RANDOM.nextInt(words.size()))) + " " + set);
        }
        System.out.println(new HashSet<>(words));
        System.out.println(set.hashCode() + " " + set.containsAll(words) + " " + new HashSet<>(words).containsAll(set));
        System.out.println(set.retainAll(words.subList(0, 100)) + " " + set);
        System.out.println(set.removeAll(new HashSet<>(words.subList(50, 300))) + " " + set);
    }

    public static void main(String[] args) {
        maps(12, 100, new HashMap<>(), 300);
        maps(200, 1000, new HashMap<>(), 1500);
        maps(60, 11, new HashMap<>(4), 600);
        // More in a bucket than Java leaves there, in a table that is still small.
        for (int i = 0; i < 8; i++) maps(14, 1, new HashMap<>(1 << i % 3, 9f), 20);
        maps(35, 5, new HashMap<>(1, 0.3f), 500);
        maps(100, 200, new HashMap<>(0, 100f), 700);
        maps(40, 100, new LinkedHashMap<>(), 500);
        maps(40, 100, new LinkedHashMap<>(4, 0.75f, true), 700);
        maps(30, 90, new LinkedHashMap<>(16, 0.75f, true) {
            protected boolean removeEldestEntry(Map.Entry<Key, Integer> eldest) {
                return size() > 12;
            }
        }, 700);
        sets(new HashSet<>());
        sets(new LinkedHashSet<>());
        Map<Key, Integer> map = new HashMap<>();
        for (int i = 1; i < 12; i++) map.put(new Key(i, i % 7), i);
        int[] seen = {0};
        try {
            map.forEach((key, value) -> {
                seen[0]++;
                map.put(new Key(value + 100, value), value);
            });
        } catch (ConcurrentModificationException changed) {
            System.out.println("changed after " + seen[0]);
        }
        try {
            for (Key key : map.keySet()) if (key.id() > 3) map.remove(key);
        } catch (ConcurrentModificationException changed) {
            show(map);
        }
        try {
            map.computeIfAbsent(new Key(1000, 3), key -> map.size() + map.put(key, 1));
        } catch (ConcurrentModificationException | NullPointerException changed) {
            System.out.println(changed.getClass().getName());
        }
    }
}
