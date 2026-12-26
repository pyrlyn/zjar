package com.example;

import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.Hashtable;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;

public class Main {
    static void fails(String what, Runnable action) {
        try {
            action.run();
            System.out.println(what + ": no exception");
        } catch (RuntimeException e) {
            System.out.println(what + ": " + e);
        }
    }

    static void table() {
        Hashtable<String, Integer> table = new Hashtable<>();
        for (String word : "the quick brown fox jumps over the lazy dog and runs away from its own shadow".split(" ")) table.merge(word, 1, Integer::sum);
        System.out.println(table + " " + table.size() + " " + table.hashCode());
        for (Enumeration<String> keys = table.keys(); keys.hasMoreElements(); ) System.out.print(keys.nextElement() + " ");
        for (Enumeration<Integer> values = table.elements(); values.hasMoreElements(); ) System.out.print(values.nextElement() + " ");
        System.out.println();
        System.out.println(table.keySet() + " " + table.values() + " " + table.entrySet());
        table.forEach((key, value) -> System.out.print(key + value + " "));
        System.out.println();
        System.out.println(table.contains(2) + " " + table.containsValue(3) + " " + table.containsKey("fox") + " " + table.get("cat") + " " + table.getOrDefault("cat", 9));
        System.out.println(table.remove("fox") + " " + table.remove("cat") + " " + table.remove("dog", 2) + " " + table.remove("dog", 1) + " " + table.put("own", 5) + " " + table.putIfAbsent("own", 6) + " " + table.putIfAbsent("new", 7));
        System.out.println(table.replace("new", 8) + " " + table.replace("none", 8) + " " + table.replace("new", 8, 9) + " " + table.replace("new", 8, 10));
        System.out.println(table.computeIfAbsent("a", String::length) + " " + table.computeIfAbsent("b", k -> null) + " " + table.computeIfPresent("a", (k, v) -> v + 1) + " " + table.computeIfPresent("a", (k, v) -> null) + " " + table.compute("c", (k, v) -> v == null ? 1 : 2) + " " + table.compute("c", (k, v) -> null) + " " + table.merge("the", 1, (a, b) -> null));
        table.replaceAll((k, v) -> v * k.length());
        System.out.println(table);
        System.out.println(table.equals(new HashMap<>(table)) + " " + table.equals(Map.of()) + " " + new HashMap<>(table).equals(table) + " " + table.equals(3));
        Iterator<Map.Entry<String, Integer>> each = table.entrySet().iterator();
        Map.Entry<String, Integer> first = each.next();
        first.setValue(77);
        each.next();
        each.remove();
        fails("twice", each::remove);
        System.out.println(first + " " + table.entrySet().contains(first) + " " + table.entrySet().remove(first) + " " + table.keySet().remove("own") + " " + table.values().remove(4) + " " + table);
        table.keySet().retainAll(Set.of("jumps", "over"));
        System.out.println(table);
        table.clear();
        System.out.println(table + " " + table.isEmpty() + " " + table.keys().hasMoreElements());
    }

    static void errors() {
        Hashtable<Object, Object> table = new Hashtable<>(Map.of("a", 1));
        fails("capacity", () -> new Hashtable<>(-1));
        fails("load", () -> new Hashtable<>(1, 0f));
        fails("load", () -> new Hashtable<>(1, Float.NaN));
        fails("null key", () -> table.put(null, 1));
        fails("null value", () -> table.put("a", null));
        fails("get", () -> table.get(null));
        fails("contains", () -> table.contains(null));
        fails("containsKey", () -> table.containsKey(null));
        fails("map", () -> new Hashtable<>((Map<Object, Object>) null));
        fails("map", () -> new Hashtable<>(Collections.singletonMap("a", null)));
        fails("remove", () -> table.remove(null));
        fails("remove", () -> table.remove("a", null));
        fails("putIfAbsent", () -> table.putIfAbsent("a", null));
        fails("replace", () -> table.replace("a", null));
        fails("computed", () -> table.computeIfAbsent("q", k -> table.put("r", 1)));
        fails("changed", () -> table.forEach((k, v) -> table.put(k + "x", v)));
        fails("changed", () -> {
            for (Object key : table.keySet()) table.put(key + "y", 1);
        });
        Enumeration<Object> keys = table.keys();
        while (keys.hasMoreElements()) table.remove(keys.nextElement());
        fails("end", keys::nextElement);
        fails("end", () -> table.values().iterator().next());
        fails("asIterator", () -> new Hashtable<>(Map.of(1, 2)).keys().asIterator().remove());
        System.out.println(table);
        Hashtable<String, Object> self = new Hashtable<>();
        self.put("a", 1);
        System.out.println(self.keySet().getClass().getSuperclass() == null);
    }

    static void random() {
        Random random = new Random(3);
        for (int capacity : new int[] {0, 1, 11, 100}) {
            Hashtable<Integer, Integer> table = new Hashtable<>(capacity, capacity == 1 ? 2f : 0.75f);
            Map<Integer, Integer> model = new TreeMap<>();
            for (int i = 0; i < 2000; i++) {
                int key = random.nextInt(200) * 37 - 900;
                if (random.nextInt(3) == 0) {
                    if (!java.util.Objects.equals(table.remove(key), model.remove(key))) System.out.println("wrong");
                } else if (!java.util.Objects.equals(table.put(key, i), model.put(key, i))) {
                    System.out.println("wrong");
                }
            }
            System.out.println(table.equals(model) + " " + table.toString().hashCode() + " " + table.keySet());
        }
    }

    static void identity() {
        IdentityHashMap<String, Integer> map = new IdentityHashMap<>();
        String one = new String("a");
        String two = new String("a");
        System.out.println(map.put(one, 1) + " " + map.put(two, 2) + " " + map.put(one, 3) + " " + map.size() + " " + map.get(one) + " " + map.get(two) + " " + map.get("a") + " " + map.containsKey(new String("a")));
        System.out.println(map.toString().length() + " " + map.keySet().contains(one) + " " + map.keySet().contains("a") + " " + map.keySet().size());
        System.out.println(map.put(null, null) + " " + map.containsKey(null) + " " + map.get(null) + " " + map.containsValue(null) + " " + map.remove(null) + " " + map.size());
        Map<String, Integer> equal = new IdentityHashMap<>(map);
        System.out.println(equal.equals(map) + " " + (equal.hashCode() == map.hashCode()) + " " + equal.entrySet().equals(map.entrySet()) + " " + map.equals(Map.of("a", 3)));
        System.out.println(map.keySet().removeAll(List.of("a")) + " " + map.values().remove(3) + " " + map.size());
        int sum = 0;
        for (Map.Entry<String, Integer> entry : equal.entrySet()) {
            sum += entry.getValue();
            entry.setValue(10);
        }
        equal.replaceAll((k, v) -> v + k.length());
        int[] total = {sum};
        equal.forEach((k, v) -> total[0] += v);
        System.out.println(total[0] + " " + equal.computeIfAbsent(new String("a"), k -> 100) + " " + equal.size());
        fails("negative", () -> new IdentityHashMap<>(-1));
        Collection<Integer> values = equal.values();
        values.clear();
        System.out.println(equal + " " + Arrays.toString(values.toArray()));
        Map<Object, String> kinds = new IdentityHashMap<>();
        kinds.put(int.class, "int");
        kinds.put(String.class, "text");
        System.out.println(kinds.get(int.class) + " " + kinds.get(String.class) + " " + kinds.get(long.class));
    }

    public static void main(String[] args) {
        table();
        errors();
        random();
        identity();
    }
}
