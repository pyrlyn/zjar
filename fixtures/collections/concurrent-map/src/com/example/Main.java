package com.example;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.stream.Collectors;

public class Main {
    static void test(String what, Callable<?> action) {
        try {
            System.out.println(what + ": " + action.call());
        } catch (Exception e) {
            System.out.println(what + ": " + e);
        }
    }

    static ConcurrentHashMap<Integer, Long> memo = new ConcurrentHashMap<>();

    static long fib(int n) {
        return n < 2 ? n : memo.computeIfAbsent(n, k -> fib(k - 1) + fib(k - 2));
    }

    static ConcurrentHashMap<Integer, Integer> of(int... keys) {
        ConcurrentHashMap<Integer, Integer> map = new ConcurrentHashMap<>();
        for (int key : keys) map.put(key, key * 10);
        return map;
    }

    static void order() {
        System.out.println(of(1, 17, 33, 5, 49, 16, 0));
        System.out.println(of(0, 16, 32, 48, 64, 80, 96, 112, 128, 144));
        ConcurrentHashMap<Integer, String> many = new ConcurrentHashMap<>();
        for (int i = 0; i < 60; i++) many.put(i * 7 + 100, "w" + i);
        System.out.println(many);
        for (int capacity : new int[] {0, 1, 2, 12, 16, 33}) {
            Map<Integer, Integer> map = new ConcurrentHashMap<>(capacity);
            for (int i = 0; i < 9; i++) map.put(i * 8, i);
            System.out.println(map);
        }
        System.out.println(new ConcurrentHashMap<>(of(0, 32, 64, 96, 128, 160, 192, 224, 256, 288, 320, 352, 384)));
        ConcurrentHashMap<Integer, Integer> added = of(3);
        added.putAll(new TreeMap<>(of(40, 72, 8, 104, 136, 7, 6, 5, 4, 2, 1, 99, 98, 97, 96)));
        System.out.println(added);
        Map<String, Integer> words = new ConcurrentHashMap<>(4, 0.5f, 8);
        for (String word : "one two three four five six seven eight nine ten eleven twelve".split(" ")) words.merge(word, word.length(), Integer::sum);
        System.out.println(words);
    }

    /** What an iterator sees of the changes while it goes on. */
    static void changes() {
        ConcurrentHashMap<Integer, Integer> map = of(0, 5, 10, 15, 20, 25, 30, 35);
        StringBuilder seen = new StringBuilder();
        for (Map.Entry<Integer, Integer> entry : map.entrySet()) {
            seen.append(entry).append(' ');
            if (map.size() < 200) for (int j = 0; j < 9; j++) map.put(map.size() * 3 + 1, -map.size());
        }
        System.out.println(seen);
        map = of(1, 2, 3);
        seen.setLength(0);
        for (int key : map.keySet()) {
            seen.append(key).append(' ');
            if (key < 14) map.put(key + 4, 0);
            map.remove(key + 1);
        }
        System.out.println(seen + "" + map);
        map = of(1, 17, 33);
        seen.setLength(0);
        for (int key : map.keySet()) {
            seen.append(key).append(' ');
            if (key < 90) map.put(key + 48, 0);
        }
        System.out.println(seen + "" + map);
        Iterator<Integer> keys = map.keySet().iterator();
        map.clear();
        System.out.println(keys.next() + " " + keys.hasNext() + " " + map);
        Iterator<Map.Entry<Integer, Integer>> entries = of(1, 2).entrySet().iterator();
        Map.Entry<Integer, Integer> first = entries.next();
        entries.remove();
        test("remove twice", () -> {
            entries.remove();
            return 0;
        });
        entries.next();
        test("end", entries::next);
        test("null", () -> first.setValue(null));
        System.out.println(first + " " + first.setValue(5) + " " + first.equals(Map.entry(1, 5)) + " " + first.hashCode());
    }

    static void computed() {
        System.out.println(fib(10) + " " + memo);
        memo = new ConcurrentHashMap<>();
        test("fib", () -> fib(40));
        System.out.println(memo);
        memo = new ConcurrentHashMap<>(200);
        test("fib", () -> fib(80));
        ConcurrentHashMap<Integer, Integer> map = of();
        test("same bucket", () -> map.computeIfAbsent(1, k -> map.computeIfAbsent(17, q -> 3)));
        test("same key", () -> map.computeIfAbsent(1, k -> map.put(1, 3)));
        test("removed", () -> map.computeIfAbsent(1, k -> map.remove(1)));
        test("asked", () -> map.computeIfAbsent(1, k -> Objects.hash(map.get(1), map.size(), map.toString())));
        test("full", () -> {
            ConcurrentHashMap<Integer, Integer> other = of();
            return other.computeIfAbsent(1, k -> {
                for (int i = 2; i < 16; i++) other.put(i, i);
                return 1;
            });
        });
        test("changed bucket", () -> map.computeIfAbsent(33, k -> map.put(17, 4)));
        System.out.println(map);
        test("compute", () -> map.compute(1, (k, v) -> v + 1) + " " + map.compute(2, (k, v) -> v == null ? 7 : 8) + " " + map.compute(1, (k, v) -> null) + " " + map.compute(50, (k, v) -> null));
        test("present", () -> map.computeIfPresent(2, (k, v) -> v * 2) + " " + map.computeIfPresent(3, (k, v) -> 1) + " " + map.computeIfPresent(2, (k, v) -> null) + " " + map);
        test("merge", () -> map.merge(1, 5, Integer::sum) + " " + map.merge(1, 5, (a, b) -> map.merge(1, 7, Integer::sum) + b) + " " + map.merge(1, 5, (a, b) -> null) + " " + map);
        test("thrown", () -> map.computeIfAbsent(9, k -> 1 / 0));
        test("after", () -> map.computeIfAbsent(9, k -> 90) + " " + map.computeIfAbsent(9, k -> 91) + " " + map.computeIfAbsent(10, k -> null) + " " + map);
        map.replaceAll((k, v) -> k + v);
        System.out.println(map.replace(9, 1) + " " + map.replace(8, 1) + " " + map.replace(9, 1, 2) + " " + map.replace(9, 1, 3) + " " + map.remove(9, 1) + " " + map.remove(9, 2) + " " + map.putIfAbsent(9, 3) + " " + map.putIfAbsent(9, 4) + " " + map);
    }

    static void errors() {
        ConcurrentHashMap<Integer, String> map = new ConcurrentHashMap<>(Map.of(1, "a"));
        test("key", () -> map.put(null, ""));
        test("value", () -> map.put(1, null));
        test("get", () -> map.get(null));
        test("getOrDefault", () -> map.getOrDefault(null, "x"));
        test("containsKey", () -> map.containsKey(null));
        test("containsValue", () -> map.containsValue(null));
        test("remove", () -> map.remove(null));
        test("remove", () -> map.remove(null, 1));
        test("remove", () -> map.remove(1, null));
        test("replace", () -> map.replace(1, null));
        test("merge", () -> map.merge(1, null, (a, b) -> a));
        test("compute", () -> map.compute(1, null));
        test("capacity", () -> new ConcurrentHashMap<>(-1));
        test("load", () -> new ConcurrentHashMap<>(1, 0f));
        test("level", () -> new ConcurrentHashMap<>(1, 1f, 0));
        test("map", () -> new ConcurrentHashMap<>((Map<Integer, Integer>) null));
        test("map", () -> new ConcurrentHashMap<>(Collections.singletonMap(1, null)));
        test("add", () -> map.keySet().add(3));
        test("add", () -> map.values().add("b"));
        test("keySet", () -> map.keySet(null));
    }

    static void views() {
        ConcurrentHashMap<Integer, Integer> map = of(3, 1, 2, 20);
        System.out.println(map.keySet() + " " + map.values() + " " + map.entrySet() + " " + Collections.list(map.keys()) + " " + Collections.list(map.elements()) + " " + map.mappingCount() + " " + map.contains(30) + " " + map.hashCode());
        System.out.println(map.keySet().equals(Set.of(1, 2, 3, 20)) + " " + map.keySet().hashCode() + " " + map.entrySet().equals(new HashMap<>(map).entrySet()) + " " + map.equals(new HashMap<>(map)) + " " + new HashMap<>(map).equals(map) + " " + map.equals(Map.of(3, 30)));
        System.out.println(map.keySet().remove(1) + " " + map.values().remove(20) + " " + map.entrySet().remove(Map.entry(3, 31)) + " " + map.entrySet().contains(Map.entry(3, 30)) + " " + map.values().contains(30) + " " + map);
        map.entrySet().add(Map.entry(7, 70));
        map.keySet(8).add(9);
        map.values().removeIf(v -> v == 30);
        map.keySet().retainAll(List.of(7, 9, 20, 5));
        System.out.println(map + " " + map.keySet(8).getMappedValue() + " " + new ArrayList<>(map.values()));
        Collection<String> set = ConcurrentHashMap.newKeySet();
        System.out.println(set.add("a") + " " + set.add("a") + " " + set.addAll(List.of("a", "b", "c")) + " " + set + " " + set.contains("b") + " " + set.size());
        System.out.println(map.reduce(100, (k, v) -> k + v, Integer::sum) + " " + map.search(100, (k, v) -> v > 50 ? k : null) + " " + map.reduceValuesToInt(100, v -> v, 0, Integer::sum) + " " + map.reduceKeys(100, Math::max) + " " + map.reduceEntries(100, (a, b) -> a.getValue() > b.getValue() ? a : b) + " " + map.reduceKeysToLong(9, k -> k, 100, Long::sum) + " " + map.reduceToDouble(9, (k, v) -> k / 2.0, 0, Double::sum) + " " + map.searchKeys(100, k -> k > 100 ? k : null));
        map.forEach(100, (k, v) -> System.out.print(k + ":" + v + " "));
        map.forEachKey(100, k -> k > 7 ? "k" + k : null, System.out::print);
        map.forEachValue(100, System.out::print);
        map.forEachEntry(100, System.out::print);
        System.out.println();
        System.out.println(map.keySet().stream().map(k -> k + 1).collect(Collectors.toList()) + " " + map.entrySet().stream().mapToInt(Map.Entry::getValue).sum() + " " + Integer.toHexString(map.values().spliterator().characteristics()) + " " + Integer.toHexString(map.keySet().spliterator().characteristics()));
        ConcurrentMap<Boolean, List<Integer>> parts = new ConcurrentHashMap<>();
        for (int i = 0; i < 6; i++) parts.computeIfAbsent(i % 2 == 0, k -> new ArrayList<>()).add(i);
        System.out.println(parts);
    }

    static void random() {
        Random random = new Random(11);
        ConcurrentHashMap<Integer, Integer> map = new ConcurrentHashMap<>();
        Map<Integer, Integer> model = new HashMap<>();
        for (int i = 0; i < 5000; i++) {
            int key = random.nextInt(700) * 9;
            boolean same = switch (random.nextInt(5)) {
                case 0 -> Objects.equals(map.remove(key), model.remove(key));
                case 1 -> Objects.equals(map.merge(key, i, Integer::sum), model.merge(key, i, Integer::sum));
                case 2 -> Objects.equals(map.computeIfPresent(key, (k, v) -> v % 2 == 0 ? null : v + 1), model.computeIfPresent(key, (k, v) -> v % 2 == 0 ? null : v + 1));
                default -> Objects.equals(map.put(key, i), model.put(key, i));
            };
            if (!same) System.out.println("wrong");
        }
        System.out.println(map.equals(model) + " " + map.size() + " " + map.toString().hashCode());
        try {
            Iterator<Integer> each = map.values().iterator();
            for (int i = 0; ; i++) {
                each.next();
                if (i % 3 != 0) each.remove();
            }
        } catch (NoSuchElementException e) {
            System.out.println(map.size() + " " + map.toString().hashCode());
        }
    }

    public static void main(String[] args) {
        order();
        changes();
        computed();
        errors();
        views();
        random();
    }
}
