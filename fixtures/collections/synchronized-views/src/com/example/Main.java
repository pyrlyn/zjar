package com.example;

import java.util.*;

public class Main {
    interface Act { Object run(); }
    static void say(String n, Act a) {
        try { System.out.println(n + " " + a.run()); } catch (RuntimeException e) { System.out.println(n + " " + e); }
    }

    /** What must be locked while a view works. */
    static Object lock;
    static int free, held;

    static void look() {
        if (lock == null) return;
        if (Thread.holdsLock(lock)) held++;
        else free++;
    }

    /** Looks at the lock each time that a view needs it. */
    static final class Key implements Comparable<Key> {
        final int n;
        Key(int n) { this.n = n; }
        public int compareTo(Key o) { look(); return Integer.compare(n, o.n); }
        public boolean equals(Object o) { look(); return o instanceof Key && ((Key) o).n == n; }
        public int hashCode() { look(); return n; }
        public String toString() { look(); return "k" + n; }
    }
    static Key k(int n) { return new Key(n); }
    static List<Key> keys(int... n) {
        List<Key> r = new ArrayList<>();
        for (int i : n) r.add(k(i));
        return r;
    }

    static void locks(String n, Object view, Act a) {
        lock = view;
        free = held = 0;
        String r;
        try {
            Object o = a.run();
            boolean all = free == 0, some = held > 0;
            lock = null;
            r = o + " " + (all ? some ? "locked" : "unseen" : some ? "partly" : "free");
        } catch (RuntimeException e) {
            lock = null;
            r = e.toString();
        }
        System.out.println(n + " " + r);
        lock = null;
    }

    static void collection(String n, Collection<Key> c, Object lock) {
        System.out.println("== " + n + " " + c + " " + c.getClass().getName() + " " + (c instanceof RandomAccess));
        locks("contains", lock, () -> c.contains(k(3)));
        locks("add", lock, () -> c.add(k(9)));
        locks("remove", lock, () -> c.remove(k(9)));
        locks("containsAll", lock, () -> c.containsAll(keys(3, 1)));
        locks("addAll", lock, () -> c.addAll(keys(7, 8)));
        locks("removeAll", lock, () -> c.removeAll(keys(7, 5)));
        locks("retainAll", lock, () -> c.retainAll(keys(1, 2, 3, 4)));
        locks("removeIf", lock, () -> c.removeIf(e -> { look(); return e.n == 4; }));
        locks("forEach", lock, () -> { c.forEach(e -> look()); return ""; });
        locks("text", lock, c::toString);
        locks("equals", lock, () -> c.equals(c instanceof Set ? new HashSet<>(keys(1, 2, 3)) : keys(1, 2, 3)) + "" + c.equals(c));
        locks("array", lock, () -> c.toArray().length + c.toArray(new Key[0]).length + c.toArray(Key[]::new).length + c.size() + "" + c.isEmpty());
        locks("stream", lock, () -> c.stream().peek(e -> look()).count() + c.parallelStream().mapToInt(e -> { look(); return e.n; }).sum());
        locks("iterator", lock, () -> { int s = 0; for (Key e : c) { look(); s += e.n; } return s; });
        System.out.println(c);
    }

    static void sorted(String n, NavigableSet<Key> s, Object lock) {
        collection(n, s, lock);
        locks("ends", lock, () -> s.first().n + " " + s.last().n + " " + s.comparator());
        locks("near", lock, () -> s.lower(k(2)).n + "" + s.floor(k(2)).n + s.ceiling(k(2)).n + s.higher(k(2)).n);
        locks("head", lock, () -> s.headSet(k(3)).size() + "" + s.headSet(k(3), true).size() + s.tailSet(k(2)).size() + s.tailSet(k(2), false).size() + s.subSet(k(1), k(3)).size() + s.subSet(k(1), false, k(3), true).size());
        locks("part", lock, () -> { SortedSet<Key> p = s.headSet(k(5)); p.add(k(0)); return p.contains(k(0)) + p.getClass().getName(); });
        locks("down", lock, () -> { NavigableSet<Key> p = s.descendingSet(); return p.first().n + "" + p.remove(k(0)) + p.descendingIterator().next().n + s.descendingIterator().next().n; });
        locks("poll", lock, () -> s.pollFirst().n + "" + s.pollLast().n + s.size());
    }

    static void map(String n, Map<Key, String> m, Object lock) {
        System.out.println("== " + n + " " + m + " " + m.getClass().getName());
        locks("put", lock, () -> m.put(k(4), "d") + m.put(k(4), "e"));
        locks("get", lock, () -> m.get(k(1)) + m.get(k(7)) + m.getOrDefault(k(7), "?") + m.containsKey(k(2)) + m.containsValue("b"));
        locks("remove", lock, () -> m.remove(k(4)) + m.remove(k(3), "x") + m.remove(k(3), "c"));
        locks("putAll", lock, () -> { m.putAll(Collections.singletonMap(k(5), "f")); return m.size() + "" + m.isEmpty(); });
        locks("absent", lock, () -> m.putIfAbsent(k(5), "g") + m.putIfAbsent(k(6), "h"));
        locks("replace", lock, () -> m.replace(k(5), "f", "F") + m.replace(k(6), "H") + m.replace(k(7), "I"));
        locks("compute", lock, () -> m.compute(k(5), (a, b) -> { look(); return b + 1; }) + m.computeIfAbsent(k(8), a -> { look(); return "n"; }) + m.computeIfPresent(k(8), (a, b) -> null) + m.merge(k(6), "+", (a, b) -> { look(); return a + b; }));
        locks("forEach", lock, () -> { m.forEach((a, b) -> look()); m.replaceAll((a, b) -> { look(); return b + "."; }); return ""; });
        locks("text", lock, m::toString);
        locks("equals", lock, () -> m.equals(new HashMap<>(Map.of(k(1), "a."))) + "" + m.equals(m) + (m.hashCode() == new HashMap<>(m).hashCode()));
        locks("keys", lock, () -> m.keySet().contains(k(1)) + "" + m.keySet().remove(k(1)) + m.keySet());
        locks("entries", lock, () -> m.entrySet().contains(Map.entry(k(2), "b.")) + m.entrySet().toString());
        locks("values", lock, () -> { m.values().remove("b."); return m.values() + m.values().getClass().getName(); });
        locks("clear", lock, () -> { m.keySet().clear(); return m.size(); });
    }

    static <M extends Map<Key, String>> M fill(M m) {
        m.put(k(1), "a");
        m.put(k(2), "b");
        m.put(k(3), "c");
        return m;
    }

    public static void main(String[] args) throws Exception {
        Collection<Key> c = Collections.synchronizedCollection(keys(1, 2, 3));
        collection("collection", c, c);
        System.out.println(c.equals(keys(1, 2, 3)));
        List<Key> list = Collections.synchronizedList(keys(1, 2, 3));
        collection("list", list, list);
        locks("at", list, () -> list.get(0).n + "" + list.set(1, k(6)).n + list.indexOf(k(6)) + list.lastIndexOf(k(7)));
        locks("add at", list, () -> { list.add(0, k(5)); return list.addAll(1, keys(4, 4)) + "" + list.remove(0).n + list.hashCode(); });
        locks("sort", list, () -> { list.sort(null); return list; });
        locks("replaceAll", list, () -> { list.replaceAll(e -> { look(); return k(e.n * 2); }); return list; });
        locks("part", list, () -> { List<Key> p = list.subList(1, 3); return p + p.getClass().getName() + p.remove(k(6)) + p.size() + p.contains(k(8)); });
        locks("listIterator", list, () -> { ListIterator<Key> i = list.listIterator(1); i.next(); i.set(k(1)); return i.nextIndex() + list.listIterator().next().n; });
        List<Key> linked = Collections.synchronizedList(new LinkedList<>(keys(3, 2)));
        System.out.println(linked + linked.getClass().getName() + linked.subList(0, 1).getClass().getName());
        Set<Key> set = Collections.synchronizedSet(new HashSet<>(keys(1, 2, 3)));
        collection("set", set, set);
        SortedSet<Key> less = Collections.synchronizedSortedSet(new TreeSet<>(keys(1, 2, 3)));
        collection("sorted set", less, less);
        System.out.println(less.headSet(k(2)) + less.headSet(k(2)).getClass().getName() + less.subSet(k(2), k(3)) + less.tailSet(k(3)));
        NavigableSet<Key> tree = Collections.synchronizedNavigableSet(new TreeSet<>(keys(1, 2, 3)));
        sorted("navigable set", tree, tree);
        Map<Key, String> map = Collections.synchronizedMap(fill(new HashMap<>()));
        map("map", map, map);
        SortedMap<Key, String> sm = Collections.synchronizedSortedMap(fill(new TreeMap<>()));
        map("sorted map", sm, sm);
        fill(sm);
        locks("ends", sm, () -> sm.firstKey().n + "" + sm.lastKey().n + sm.headMap(k(2)) + sm.tailMap(k(2)) + sm.subMap(k(1), k(3)) + sm.comparator());
        NavigableMap<Key, String> nm = Collections.synchronizedNavigableMap(fill(new TreeMap<>()));
        map("navigable map", nm, nm);
        fill(nm);
        locks("near", nm, () -> nm.lowerKey(k(2)).n + "" + nm.floorKey(k(2)).n + nm.ceilingKey(k(2)).n + nm.higherKey(k(3)));
        locks("near entries", nm, () -> nm.lowerEntry(k(2)).getValue() + nm.floorEntry(k(2)).getValue() + nm.ceilingEntry(k(2)).getValue() + nm.higherEntry(k(3)));
        locks("parts", nm, () -> nm.headMap(k(2), true).size() + "" + nm.tailMap(k(2), false).size() + nm.subMap(k(1), false, k(3), false).size() + nm.headMap(k(2)).getClass().getName());
        locks("down", nm, () -> nm.descendingMap() + "" + nm.descendingKeySet() + nm.navigableKeySet() + nm.keySet().getClass().getName());
        locks("poll", nm, () -> nm.pollFirstEntry() + "" + nm.pollLastEntry() + nm.firstEntry() + nm.lastEntry());
        say("null", () -> Collections.synchronizedList(null));
        say("null map", () -> Collections.synchronizedMap(null));

        // Threads that add to the same ones.
        List<Integer> all = Collections.synchronizedList(new ArrayList<>());
        Map<Integer, Integer> sums = Collections.synchronizedMap(new TreeMap<>());
        Thread[] threads = new Thread[4];
        for (int i = 0; i < threads.length; i++) {
            threads[i] = new Thread(() -> {
                for (int j = 0; j < 2000; j++) {
                    all.add(j);
                    sums.merge(j % 5, 1, Integer::sum);
                }
            });
            threads[i].start();
        }
        for (Thread t : threads) t.join();
        System.out.println(all.size() + " " + sums);
    }
}
