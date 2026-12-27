package com.example;

import java.util.*;

@SuppressWarnings({"unchecked", "rawtypes"})
public class Main {
    interface Act { Object run(); }
    static void say(String n, Act a) {
        try { System.out.println(n + " " + a.run()); } catch (RuntimeException e) { System.out.println(n + " " + e); }
    }

    static void collection(Collection c) {
        System.out.println("== " + c + " " + c.getClass().getName() + " " + (c instanceof RandomAccess));
        say("add", () -> c.add("d"));
        say("add 1", () -> c.add(1));
        say("addAll", () -> c.addAll(List.of("e", "f")));
        say("addAll 2", () -> c.addAll(Arrays.asList("g", 2)));
        say("addAll array", () -> c.addAll(Arrays.asList(new String[] {"h"})));
        say("contains", () -> c.contains(1) + "" + c.contains("d") + c.containsAll(List.of("a", "e")) + c.size() + c.isEmpty());
        say("remove", () -> c.remove("d") + "" + c.remove(1) + c.removeAll(List.of("e", 5)) + c.removeIf("f"::equals) + c.retainAll(List.of("a", "b", "c")));
        say("array", () -> c.toArray().length + Arrays.toString(c.toArray(new Object[1])));
        say("stream", () -> c.stream().map(Object::toString).toList() + "" + c.parallelStream().count() + c.spliterator().getExactSizeIfKnown());
        say("iterator", () -> { Iterator i = c.iterator(); Object f = i.next(); i.remove(); StringBuilder b = new StringBuilder(); i.forEachRemaining(b::append); return f + "" + b + i.hasNext(); });
        say("end", () -> { StringBuilder b = new StringBuilder(); c.forEach(b::append); return b + "" + c.equals(c) + c; });
    }

    static void map(Map m) {
        System.out.println("== " + m + " " + m.getClass().getName());
        say("put", () -> m.put("c", 3) + "" + m.put("c", 4));
        say("put key", () -> m.put(1, 3));
        say("put value", () -> m.put("x", "y"));
        say("put both", () -> m.put(2L, "y"));
        say("putAll", () -> { m.putAll(Map.of("d", 5)); return m.size(); });
        say("putAll value", () -> { m.putAll(new TreeMap(Map.of("e", 6, "f", 'c'))); return ""; });
        say("after", () -> m + "" + m.containsKey("e") + m.containsValue(5) + m.get(7) + m.get("a") + m.getOrDefault("z", 0));
        say("absent", () -> m.putIfAbsent("g", 7) + "" + m.putIfAbsent("g", 'c'));
        say("replace", () -> m.replace("g", 7, 8) + "" + m.replace("g", 9) + m.replace("g", "no"));
        say("replace old", () -> m.replace("g", 9, "no"));
        say("replaceAll", () -> { m.replaceAll((k, v) -> (Integer) v + 1); return m; });
        say("replaceAll bad", () -> { m.replaceAll((k, v) -> "s" + v); return m; });
        say("compute", () -> m.compute("a", (k, v) -> (Integer) v * 2) + "" + m.computeIfAbsent("h", k -> 1) + m.computeIfPresent("h", (k, v) -> null) + m.merge("a", 5, (v, w) -> (Integer) v + (Integer) w));
        say("compute bad", () -> m.compute("a", (k, v) -> 'x'));
        say("absent bad", () -> m.computeIfAbsent("q", k -> "x"));
        say("present bad", () -> m.computeIfPresent("a", (k, v) -> 1.5));
        say("merge bad", () -> m.merge("a", 5, (v, w) -> 'x'));
        say("remove", () -> m.remove("g") + "" + m.remove("d", 1) + m.remove("d", 6));
        Set<Map.Entry> es = m.entrySet();
        say("entries", () -> es + "" + es.size() + es.contains(Map.entry("b", 3)) + es.contains(4) + es.containsAll(List.of(Map.entry("b", 3))) + es.equals(new HashMap(m).entrySet()) + (es.hashCode() == m.hashCode()));
        say("setValue", () -> { for (Map.Entry e : es) e.setValue(1); return m; });
        say("setValue bad", () -> { for (Map.Entry e : es) e.setValue("1"); return m; });
        say("array bad", () -> ((Map.Entry) es.toArray()[0]).setValue("2"));
        say("array", () -> es.toArray(new Map.Entry[0]).length + Arrays.toString(es.toArray(new Map.Entry[5])));
        say("add", () -> es.add(Map.entry("n", 1)));
        say("entry", () -> { Map.Entry e = es.iterator().next(); return e + "" + e.equals(Map.entry(e.getKey(), e.getValue())) + e.hashCode() + e.equals(1); });
        say("remove entries", () -> es.remove(Map.entry("b", 1)) + "" + es.removeAll(List.of(Map.entry("c", 1))) + es.retainAll(List.of()) + es.isEmpty());
        say("keys", () -> m.keySet() + "" + m.values() + m.isEmpty() + m.equals(Map.of()) + m.hashCode());
    }

    static <M extends Map<String, Integer>> M fill(M m) {
        m.put("a", 1);
        m.put("b", 2);
        return m;
    }

    public static void main(String[] args) {
        List<String> abc = List.of("a", "b", "c");
        collection(Collections.checkedCollection(new ArrayList<>(abc), String.class));
        List list = Collections.checkedList(new ArrayList<>(abc), String.class);
        collection(list);
        say("set", () -> list.set(0, "z") + "" + list.set(0, 5));
        say("add at", () -> { list.add(0, "y"); list.add(0, 6); return ""; });
        say("addAll at", () -> list.addAll(1, List.of("p", "q")) + "" + list + list.addAll(1, List.of("p", 7)));
        say("find", () -> list.indexOf("q") + "" + list.lastIndexOf(3) + list.get(1) + list.remove(1) + list.hashCode() + list.equals(new ArrayList(list)));
        say("replaceAll", () -> { list.replaceAll(e -> e + "!"); list.sort(null); return list; });
        say("replaceAll bad", () -> { list.replaceAll(e -> e.equals("y!") ? 1 : e + "?"); return list; });
        say("left", () -> list);
        say("listIterator", () -> { ListIterator i = list.listIterator(1); i.next(); i.set("m"); i.add("n"); return i.previousIndex() + "" + i.nextIndex() + i.previous() + i.hasPrevious() + list; });
        say("listIterator set", () -> { ListIterator i = list.listIterator(); i.next(); i.set(1); return ""; });
        say("listIterator add", () -> { list.listIterator().add('c'); return ""; });
        say("part", () -> { List p = list.subList(0, 2); p.add("w"); return p + p.getClass().getName() + list + p.add(8); });
        List linked = Collections.checkedList(new LinkedList<>(abc), String.class);
        System.out.println(linked.getClass().getName() + linked.subList(1, 2).getClass().getName() + linked.add(null) + linked);
        Queue queue = Collections.checkedQueue(new ArrayDeque<>(abc), String.class);
        collection(queue);
        say("queue", () -> queue.offer("s") + "" + queue.peek() + queue.element() + queue.poll() + queue.remove() + queue.poll() + queue.peek() + queue.offer(1));
        say("empty", () -> queue.remove());
        collection(Collections.checkedSet(new LinkedHashSet<>(abc), String.class));
        collection(Collections.checkedSortedSet(new TreeSet<>(abc), String.class));
        NavigableSet tree = Collections.checkedNavigableSet(new TreeSet<>(abc), String.class);
        collection(tree);
        say("near", () -> tree.add("a") + "" + tree.lower("b") + tree.floor("b") + tree.ceiling("b") + tree.higher("b") + tree.first() + tree.last() + tree.comparator() + tree.hashCode());
        say("parts", () -> tree.headSet("b") + "" + tree.headSet("b", true) + tree.tailSet("b") + tree.tailSet("b", false) + tree.subSet("a", "c") + tree.subSet("a", false, "c", true) + tree.descendingSet() + tree.descendingIterator().next());
        say("part bad", () -> tree.headSet("c").add(1));
        say("down bad", () -> tree.descendingSet().add(1));
        say("poll", () -> tree.pollFirst() + "" + tree.pollLast() + tree);
        map(Collections.checkedMap(fill(new LinkedHashMap<>()), String.class, Integer.class));
        map(Collections.checkedSortedMap(fill(new TreeMap<>()), String.class, Integer.class));
        NavigableMap nm = Collections.checkedNavigableMap(fill(new TreeMap<>()), String.class, Integer.class);
        map(nm);
        fill(nm);
        say("map near", () -> nm.lowerKey("b") + "" + nm.floorKey("b") + nm.ceilingKey("b") + nm.higherKey("b") + nm.lowerEntry("b") + nm.floorEntry("b") + nm.ceilingEntry("b") + nm.higherEntry("b") + nm.firstKey() + nm.lastKey());
        say("map parts", () -> nm.headMap("b") + "" + nm.headMap("b", true) + nm.tailMap("b") + nm.tailMap("a", false) + nm.subMap("a", "b") + nm.subMap("a", true, "b", true) + nm.descendingMap() + nm.navigableKeySet() + nm.descendingKeySet() + nm.keySet());
        say("map part bad", () -> nm.headMap("c").put("b", 'x'));
        say("map keys bad", () -> nm.navigableKeySet().add(1));
        say("map first", () -> nm.firstEntry().setValue("x"));
        say("map poll", () -> nm.pollFirstEntry() + "" + nm.pollLastEntry() + nm.lastEntry());
        say("no type", () -> Collections.checkedList(new ArrayList<>(), null));
        say("no list", () -> Collections.checkedCollection(null, String.class));
        say("no key type", () -> Collections.checkedMap(new HashMap<>(), null, String.class));
    }
}
