package com.example;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.stream.*;

public class Main {
    interface Act {
        Object run() throws Exception;
    }
    static void say(String n, Act a) {
        try {
            System.out.println(n + " " + a.run());
        } catch (Throwable e) {
            System.out.println(n + " " + e);
        }
    }
    static void nav(String n, NavigableMap<Integer, String> m) {
        StringBuilder b = new StringBuilder(m + " " + m.size() + m.isEmpty());
        for (int i = -1; i < 12; i += 2) for (int k = i; k < i + 2; k++) {
            b.append(' ').append(m.lowerKey(k)).append(m.floorEntry(k)).append(m.ceilingEntry(k)).append(m.higherKey(k)).append(m.get(k));
        }
        say(n, () -> b + " " + m.firstEntry() + m.lastEntry() + m.keySet() + m.values() + m.descendingKeySet() + m.descendingMap() + (m.comparator() == null));
        say(n + "f", m::firstKey);
    }
    public static void main(String[] a) throws Exception {
        ConcurrentSkipListMap<Integer, String> m = new ConcurrentSkipListMap<>();
        for (int i : new int[] {5, 3, 9, 1, 7}) m.put(i, "v" + i);
        nav("all", m);
        nav("sub", m.subMap(3, 7));
        nav("sub2", m.subMap(3, false, 7, true));
        nav("head", m.headMap(5));
        nav("tail", m.tailMap(5, false));
        nav("desc", m.descendingMap());
        nav("descsub", m.descendingMap().subMap(9, false, 3, true));
        nav("deschead", m.descendingMap().headMap(5));
        nav("empty", m.subMap(4, 4));
        nav("subsub", m.subMap(1, 9).subMap(3, 7).descendingMap());
        say("bad", () -> m.subMap(7, 3));
        say("bad2", () -> m.subMap(3, 7).subMap(1, 5));
        say("bad3", () -> m.subMap(3, 7).put(9, "x"));
        say("bad4", () -> m.headMap(5).headMap(5, true));
        say("n1", () -> m.put(null, "x"));
        say("n2", () -> m.put(1, null));
        say("n3", () -> m.get(null));
        say("n4", () -> m.containsValue(null));
        say("n5", () -> m.subMap(null, 3));
        say("cce", () -> new ConcurrentSkipListMap<Object, String>().put(new Object() {
            public String toString() { return "o"; }
        }, "x").length());
        say("cce2", () -> ((Map) m).get("s"));
        say("ops", () -> m.putIfAbsent(5, "z") + m.putIfAbsent(6, "z") + m.remove(6, "q") + m.remove(6, "z") + m.replace(5, "v5", "w") + m.replace(5, "v5", "w") + m.replace(4, "x") + m.replace(3, "x") + m.getOrDefault(4, "d") + m.computeIfAbsent(4, k -> "c" + k) + m.computeIfPresent(4, (k, v) -> null) + m.compute(4, (k, v) -> k + v) + m.merge(4, "+", String::concat) + m.merge(4, "+", (x, y) -> null) + m);
        say("poll", () -> m.pollFirstEntry() + "" + m.pollLastEntry() + m.descendingMap().pollFirstEntry() + m + m.subMap(3, 4).pollLastEntry() + m);
        say("set", () -> m.firstEntry().setValue("q"));
        say("setit", () -> m.entrySet().iterator().next().setValue("q"));
        for (int i = 0; i < 10; i++) m.put(i, "" + i);
        StringBuilder b = new StringBuilder();
        for (Integer k : m.keySet()) {
            b.append(k);
            if (k == 2) { m.remove(3); m.remove(4); m.put(20, "n"); }
            if (k == 6) m.remove(8);
        }
        System.out.println(b + " " + m);
        Iterator<String> it = m.values().iterator();
        it.next();
        it.next();
        it.remove();
        say("again", () -> { it.remove(); return 0; });
        System.out.println(m + " " + m.equals(new TreeMap<>(m)) + m.hashCode() + m.clone() + new ConcurrentSkipListMap<>(new TreeMap<>(m).descendingMap()) + m.entrySet().contains(Map.entry(5, "5")) + m.entrySet().remove(Map.entry(5, "6")) + m.keySet().remove(5) + m.values().remove("6"));
        m.replaceAll((k, v) -> v + k);
        m.forEach((k, v) -> System.out.print(k + v + ","));
        m.headMap(7).clear();
        System.out.println(m + " " + m.keySet().stream().map(String::valueOf).collect(Collectors.joining("|")) + m.values().removeIf(v -> v.startsWith("9")) + m.size());
        m.clear();
        System.out.println(m + "" + m.pollFirstEntry() + m.firstEntry());
        say("nse", m::firstKey);
        ConcurrentSkipListSet<String> s = new ConcurrentSkipListSet<>(List.of("d", "b", "a", "c"));
        System.out.println(s + " " + s.add("a") + s.add("e") + s.lower("c") + s.ceiling("ca") + s.headSet("c") + s.tailSet("c", false) + s.descendingSet() + s.subSet("b", "d").add("bb") + s + s.first() + s.last() + s.pollFirst() + s.pollLast() + s.contains("b") + s.remove("b") + s.removeAll(List.of("c", "x")) + s.clone() + s.equals(Set.of("bb", "d")) + s.size());
        say("sn", () -> s.add(null));
        say("snc", () -> new ConcurrentSkipListSet<>(String.CASE_INSENSITIVE_ORDER).addAll(List.of("a", "A", "b")));
        Iterator<String> di = s.descendingIterator();
        System.out.print(di.next());
        di.remove();
        System.out.println(s);
        System.out.println(s.stream().sorted(Comparator.reverseOrder()).toList() + "" + new ConcurrentSkipListSet<String>((SortedSet<String>) new TreeSet<String>(Comparator.reverseOrder())).comparator().compare("a", "b"));
        ConcurrentSkipListMap<Integer, Integer> c = new ConcurrentSkipListMap<>((x, y) -> {
            int r = 0;
            for (int i = 0; i < 3; i++) r = Integer.compare(x, y);
            return r;
        });
        Thread[] t = new Thread[4];
        AtomicInteger seen = new AtomicInteger();
        for (int i = 0; i < 4; i++) {
            int k = i;
            t[i] = new Thread(() -> {
                for (int j = 0; j < 2000; j++) {
                    c.merge(j % 100, 1, Integer::sum);
                    c.put(1000 + k * 2000 + j, j);
                    if (j % 3 == 0) c.remove(1000 + k * 2000 + j);
                    if (j % 500 == 0) {
                        int last = -1;
                        for (int x : c.keySet()) { if (x <= last) throw new Error(); last = x; }
                        seen.incrementAndGet();
                    }
                }
            });
            t[i].start();
        }
        for (Thread x : t) x.join();
        System.out.println(c.size() + " " + c.headMap(100).values().stream().mapToInt(x -> x).sum() + " " + c.tailMap(1000).size() + seen);
    }
}
