package com.example;

import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.ConcurrentModificationException;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Random;
import java.util.WeakHashMap;
import java.util.stream.Collectors;

public class Main {
    static final class Key {
        final int number;

        Key(int number) {
            this.number = number;
        }

        public boolean equals(Object o) {
            return o instanceof Key && ((Key) o).number == number;
        }

        public int hashCode() {
            return number * 0x9E3779B1;
        }

        public String toString() {
            return "k" + number;
        }
    }

    static void order(long seed) {
        Random random = new Random(seed);
        int capacity = random.nextInt(40);
        float load = new float[] {0.75f, 0.5f, 1f, 2f, 0.1f}[random.nextInt(5)];
        Map<Key, Integer> map = seed % 3 == 0 ? new WeakHashMap<>() : seed % 3 == 1 ? new WeakHashMap<>(capacity) : new WeakHashMap<>(capacity, load);
        Key[] keys = new Key[100];
        for (int i = 0; i < keys.length; i++) keys[i] = new Key(random.nextInt());
        for (int i = 0; i < 300; i++) {
            Key key = keys[random.nextInt(keys.length)];
            switch (random.nextInt(12)) {
                case 0: System.out.print(map.remove(key) + " "); break;
                case 1: System.out.print(map.get(key) + " "); break;
                case 2: System.out.print(map.containsKey(key) + " "); break;
                case 3: System.out.print(map.putIfAbsent(key, i) + " "); break;
                case 4: System.out.print(map.merge(key, 1000, Integer::sum) + " "); break;
                case 5: System.out.print(map.entrySet().remove(new AbstractMap.SimpleEntry<>(key, map.get(key))) + " "); break;
                case 6: System.out.print(map.keySet().remove(key) + " "); break;
                case 7:
                    if (random.nextInt(4) == 0) {
                        Map<Key, Integer> more = new HashMap<>();
                        for (int j = random.nextInt(80); j > 0; j--) more.put(keys[random.nextInt(keys.length)], -j);
                        map.putAll(more);
                    }
                    break;
                default: System.out.print(map.put(key, i) + " ");
            }
            if (i % 60 == 59) System.out.println(map);
        }
        StringBuilder each = new StringBuilder();
        map.replaceAll((key, value) -> value == null ? 0 : value / 2);
        map.forEach((key, value) -> each.append(key).append(value).append(' '));
        System.out.println(each);
        System.out.println(map.size() + " " + map.hashCode() + " " + map.equals(new HashMap<>(map)) + " " + map.values());
        System.out.println(new WeakHashMap<>(map));
        System.out.println(map.keySet().stream().map(String::valueOf).collect(Collectors.joining(",")));
        System.out.println(Arrays.toString(map.entrySet().toArray(new Map.Entry<?, ?>[0])));
        for (Iterator<Map.Entry<Key, Integer>> it = map.entrySet().iterator(); it.hasNext();) {
            Map.Entry<Key, Integer> entry = it.next();
            if (entry.getValue() % 2 == 0) it.remove();
            else entry.setValue(1);
        }
        System.out.println(map + " " + map.containsValue(1) + " " + map.containsValue(null));
        if (keys[0].number == 1) System.out.println(Arrays.toString(keys));
    }

    static void errors() {
        Map<Object, Object> map = new WeakHashMap<>();
        for (Runnable one : new Runnable[] {
            () -> new WeakHashMap<>(-1),
            () -> new WeakHashMap<>(1, Float.NaN),
            () -> new WeakHashMap<>(null),
            () -> map.forEach(null),
            () -> map.keySet().iterator().next(),
            () -> map.keySet().iterator().remove(),
            () -> {
                map.put("a", 1);
                map.put("b", 2);
                map.put("c", 3);
                for (Object key : map.keySet()) map.remove(key);
            },
            () -> map.forEach((key, value) -> map.put(key + "x", "y".repeat(2))),
            () -> map.keySet().forEach(key -> map.put("text " + key, null)),
        }) {
            try {
                one.run();
                System.out.println("nothing");
            } catch (IllegalArgumentException | NoSuchElementException | IllegalStateException | ConcurrentModificationException e) {
                System.out.println(e);
            } catch (NullPointerException e) {
                System.out.println("null");
            }
        }
        map.clear();
        // The place of null among others is another one in each run of Java.
        System.out.println(map.put(null, 1) + " " + map + " " + map.put(null, null) + " " + map.get(null) + " " + map.containsKey(null) + " " + map.containsValue(null));
        System.out.println(map.keySet().contains(null) + " " + map.entrySet().iterator().next() + " " + map.hashCode() + " " + map.remove(null) + " " + map.size());
        System.out.println(map.values().stream().spliterator().characteristics() + " " + map.keySet().spliterator().characteristics() + " " + map.entrySet().spliterator().estimateSize());
        System.out.println(map + " " + map.isEmpty() + " " + map.size());
    }

    static void gone() throws InterruptedException {
        Map<Key, String> map = new WeakHashMap<>();
        List<Key> kept = new ArrayList<>();
        for (int i = 0; i < 5000; i++) {
            Key key = new Key(i);
            if (i % 100 == 7) kept.add(key);
            map.put(key, "v" + i);
        }
        for (int i = 0; i < 2000 && map.size() > 50; i++) {
            System.gc();
            Thread.sleep(1);
        }
        System.out.println(map.size() + " " + map.get(new Key(107)) + " " + map.get(new Key(108)));
        int sum = 0;
        for (Map.Entry<Key, String> entry : map.entrySet()) sum += entry.getKey().number;
        System.out.println(sum);
        Iterator<Key> it = map.keySet().iterator();
        it.hasNext();
        kept.clear();
        for (int i = 0; i < 2000 && map.size() > 1; i++) {
            System.gc();
            Thread.sleep(1);
        }
        System.out.println(map.size() + " " + (it.next().number % 100) + " " + it.hasNext());
    }

    public static void main(String[] args) throws InterruptedException {
        for (long seed = 0; seed < 60; seed++) order(seed);
        errors();
        gone();
    }
}
