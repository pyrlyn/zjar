package com.example;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InvalidObjectException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.io.StreamCorruptedException;
import java.util.*;

/** The collections of java.util in streams of objects, byte by byte. */
public class Main {
    enum Color {
        RED, GREEN, BLUE
    }

    record Pair(String name, List<Integer> numbers) implements Serializable {}

    static class ByLength implements Comparator<String>, Serializable {
        private static final long serialVersionUID = 1;

        public int compare(String a, String b) {
            return a.length() != b.length() ? a.length() - b.length() : a.compareTo(b);
        }
    }

    static byte[] write(Object of) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
            out.writeObject(of);
        }
        return bytes.toByteArray();
    }

    static Object read(byte[] bytes) throws Exception {
        try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(bytes))) {
            return in.readObject();
        }
    }

    static String text(byte[] bytes) {
        StringBuilder out = new StringBuilder();
        for (byte b : bytes) {
            if (b > ' ' && b < 127) out.append((char) b);
            else out.append('<').append(Integer.toHexString(b & 0xFF)).append('>');
        }
        return out.toString();
    }

    /** Writes it, reads it and writes what it has read. */
    static Object show(String name, Object of) throws Exception {
        byte[] first = write(of);
        System.out.println(name + " " + text(first));
        Object back = read(first);
        System.out.println("  " + back + " " + back.getClass().getName() + (back.equals(of) ? " equal" : ""));
        byte[] second = write(back);
        if (!Arrays.equals(first, second)) System.out.println("  again " + text(second));
        return back;
    }

    static <T> List<T> fill(List<T> list, List<T> with) {
        list.addAll(with);
        return list;
    }

    static void plain() throws Exception {
        List<String> words = List.of("one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve", "thirteen");
        show("ArrayList", new ArrayList<>());
        show("ArrayList", fill(new ArrayList<>(20), words));
        show("LinkedList", new LinkedList<>());
        show("LinkedList", new LinkedList<>(words));
        show("ArrayDeque", new ArrayDeque<>());
        ArrayDeque<String> turned = new ArrayDeque<>(4);
        for (String word : words) {
            turned.addFirst(word);
            if (turned.size() > 3) turned.removeLast();
        }
        show("ArrayDeque", turned);
        show("PriorityQueue", new PriorityQueue<>());
        PriorityQueue<String> queue = new PriorityQueue<>(new ByLength());
        queue.addAll(words);
        show("PriorityQueue", queue);
        show("Vector", new Vector<>(2, 3));
        Vector<String> vector = new Vector<>(2, 3);
        vector.addAll(words.subList(0, 4));
        show("Vector", vector);
        Stack<Integer> stack = new Stack<>();
        stack.push(7);
        stack.push(null);
        show("Stack", stack);
        BitSet bits = new BitSet();
        show("BitSet", bits);
        bits.set(3);
        bits.set(200);
        show("BitSet", bits);
        bits.clear(200);
        show("BitSet", bits);
        show("BitSet", new BitSet(130));
        show("BitSet", ((BitSet) read(write(new BitSet(130)))).clone());
    }

    static void maps() throws Exception {
        for (float loadFactor : new float[] {0.75f, 0.1f, 0.5f, 5}) {
            for (int count : new int[] {0, 1, 3, 13}) {
                HashMap<Integer, String> map = new HashMap<>(3, loadFactor);
                LinkedHashMap<String, Integer> linked = new LinkedHashMap<>(16, loadFactor, count == 3);
                HashSet<Integer> set = new HashSet<>(40, loadFactor);
                LinkedHashSet<String> linkedSet = new LinkedHashSet<>(5, loadFactor);
                Hashtable<Integer, String> table = new Hashtable<>(7, loadFactor);
                for (int i = 0; i < count; i++) {
                    int key = i * 37 % 101;
                    map.put(key, "v" + i);
                    linked.put("k" + key, i);
                    set.add(key);
                    linkedSet.add("s" + key);
                    table.put(key, "t" + i);
                }
                if (count == 3) linked.get("k0");
                show("HashMap", map);
                show("LinkedHashMap", linked);
                show("HashSet", set);
                show("LinkedHashSet", linkedSet);
                show("Hashtable", table);
            }
        }
        HashMap<String, Object> nulls = new HashMap<>();
        nulls.put(null, "of null");
        nulls.put("null", null);
        nulls.put("inner", new HashMap<>(Map.of("a", List.of(1, 2))));
        show("HashMap", nulls);
        TreeMap<String, Integer> tree = new TreeMap<>(new ByLength());
        for (String key : List.of("ccc", "a", "bb", "dddd", "aa")) tree.put(key, key.length());
        show("TreeMap", tree);
        show("TreeMap", new TreeMap<>(Map.of(2, "two", 1, "one", 3, "three")));
        show("TreeMap", new TreeMap<>(Comparator.reverseOrder()));
        show("TreeSet", new TreeSet<>(tree.keySet()));
        TreeSet<String> set = new TreeSet<>(Collections.reverseOrder(new ByLength()));
        set.addAll(tree.keySet());
        show("TreeSet", set);
        Properties properties = new Properties();
        show("Properties", properties);
        Properties inner = new Properties(properties);
        properties.setProperty("size", "10");
        inner.setProperty("name", "value");
        Properties back = (Properties) show("Properties", inner);
        System.out.println(back.getProperty("size") + " " + back.getProperty("name") + " " + back.getProperty("none", "other"));
        IdentityHashMap<String, String> same = new IdentityHashMap<>();
        show("IdentityHashMap", same);
        same.put("key", "value");
        System.out.println(((IdentityHashMap<?, ?>) read(write(same))).size() + " " + text(write(same)));
        EnumMap<Color, Object> colors = new EnumMap<>(Color.class);
        show("EnumMap", colors);
        colors.put(Color.BLUE, 1);
        colors.put(Color.RED, null);
        show("EnumMap", colors);
        show("EnumSet", EnumSet.noneOf(Color.class));
        show("EnumSet", EnumSet.of(Color.GREEN, Color.RED));
    }

    static void wrappers() throws Exception {
        show("List.of", List.of());
        show("List.of", List.of("a"));
        show("List.of", List.of("a", "b"));
        show("List.of", List.of(1, 2, 3, 4));
        show("toList", java.util.stream.Stream.of("x", null).toList());
        show("Set.of", Set.of());
        show("Set.of", Set.of(5));
        show("Map.of", Map.of());
        show("Map.of", Map.of("k", 5L));
        show("subList", new ArrayList<>(List.of(1, 2, 3)).subList(0, 2).size());
        show("asList", Arrays.asList("p", null, "q"));
        show("asList", Arrays.asList(1, 2));
        show("emptyList", Collections.emptyList());
        show("emptySet", Collections.emptySet());
        show("emptyMap", Collections.emptyMap());
        System.out.println((read(write(Collections.emptyList())) == Collections.EMPTY_LIST) + " " + (read(write(Collections.emptySet())) == Collections.EMPTY_SET)
                + " " + (read(write(Collections.emptyMap())) == Collections.EMPTY_MAP) + " " + (read(write(Collections.reverseOrder())) == Collections.reverseOrder()));
        show("emptyNavigableSet", Collections.emptyNavigableSet());
        show("emptyNavigableMap", Collections.emptyNavigableMap());
        show("singleton", Collections.singleton("s"));
        show("singletonList", Collections.singletonList(null));
        show("singletonMap", Collections.singletonMap("k", 'v'));
        show("nCopies", Collections.nCopies(3, "x"));
        Set<String> fromMap = Collections.newSetFromMap(new LinkedHashMap<>());
        fromMap.add("m");
        show("newSetFromMap", fromMap);
        show("asLifoQueue", Collections.asLifoQueue(new ArrayDeque<>(List.of(1, 2))));
        List<Integer> list = new ArrayList<>(List.of(1, 2));
        TreeMap<Integer, Integer> tree = new TreeMap<>(Map.of(1, 2));
        show("unmodifiableCollection", Collections.unmodifiableCollection(list).size());
        System.out.println(text(write(Collections.unmodifiableCollection(list))));
        show("unmodifiableList", Collections.unmodifiableList(list));
        show("unmodifiableList", Collections.unmodifiableList(new LinkedList<>(list)));
        show("unmodifiableSet", Collections.unmodifiableSet(new LinkedHashSet<>(list)));
        show("unmodifiableSortedSet", Collections.unmodifiableSortedSet(new TreeSet<>(list)));
        show("unmodifiableNavigableSet", Collections.unmodifiableNavigableSet(new TreeSet<>(list)));
        show("unmodifiableMap", Collections.unmodifiableMap(tree));
        show("unmodifiableSortedMap", Collections.unmodifiableSortedMap(tree));
        show("unmodifiableNavigableMap", Collections.unmodifiableNavigableMap(tree));
        System.out.println(text(write(Collections.synchronizedCollection(list))));
        show("synchronizedList", Collections.synchronizedList(list));
        show("synchronizedList", Collections.synchronizedList(new LinkedList<>(list)));
        show("synchronizedSet", Collections.synchronizedSet(new LinkedHashSet<>(list)));
        show("synchronizedSortedSet", Collections.synchronizedSortedSet(new TreeSet<>(list)));
        show("synchronizedMap", Collections.synchronizedMap(new TreeMap<>(tree)));
        show("synchronizedSortedMap", Collections.synchronizedSortedMap(tree));
        List<String> checked = Collections.checkedList(new ArrayList<>(), String.class);
        checked.add("first");
        show("checkedList", checked);
        checked.addAll(List.of("second"));
        show("checkedList", checked);
        show("checkedSet", Collections.checkedSet(new LinkedHashSet<>(list), Integer.class));
        show("checkedMap", Collections.checkedMap(new TreeMap<>(tree), Integer.class, Integer.class));
    }

    /** What comes back can be changed like any other. */
    @SuppressWarnings("unchecked")
    static void change() throws Exception {
        ArrayList<Object> list = (ArrayList<Object>) read(write(new ArrayList<>(List.of("a"))));
        for (int i = 0; i < 20; i++) list.add(i);
        list.remove("a");
        System.out.println(list);
        Map<String, List<Integer>> groups = new HashMap<>();
        for (int i = 0; i < 9; i++) groups.computeIfAbsent("g" + i % 3, key -> new ArrayList<>()).add(i);
        groups = (Map<String, List<Integer>>) read(write(groups));
        for (int i = 9; i < 60; i++) groups.computeIfAbsent("g" + i % 20, key -> new ArrayList<>()).add(i);
        System.out.println(new TreeMap<>(groups));
        LinkedHashMap<String, Integer> order = (LinkedHashMap<String, Integer>) read(write(new LinkedHashMap<>(Map.of("x", 1))));
        order.put("y", 2);
        order.remove("x");
        order.put("x", 3);
        System.out.println(order);
        TreeMap<Integer, String> tree = (TreeMap<Integer, String>) read(write(new TreeMap<>(Map.of(5, "five", 7, "seven"))));
        for (int i = 0; i < 10; i++) tree.put(i, "n" + i);
        System.out.println(tree.headMap(4) + " " + tree.lastKey());
        LinkedList<Integer> linked = (LinkedList<Integer>) read(write(new LinkedList<>(List.of(1, 2, 3))));
        for (int i = 0; i < 10; i++) linked.addFirst(i);
        linked.removeLast();
        System.out.println(linked);
        ArrayDeque<Integer> deque = (ArrayDeque<Integer>) read(write(new ArrayDeque<>(List.of(1, 2, 3))));
        for (int i = 0; i < 10; i++) deque.addFirst(i);
        System.out.println(deque);
        Pair pair = (Pair) show("record", new Pair("p", new ArrayList<>(List.of(1))));
        pair.numbers().add(2);
        System.out.println(pair);
        Hashtable<String, Integer> table = (Hashtable<String, Integer>) read(write(new Hashtable<>(Map.of("h", 1))));
        for (int i = 0; i < 12; i++) table.merge("h" + i % 5, i, Integer::sum);
        System.out.println(new TreeMap<>(table));
        PriorityQueue<Integer> queue = (PriorityQueue<Integer>) read(write(new PriorityQueue<>(List.of(5, 3, 9))));
        for (int i = 0; i < 9; i++) queue.add(i);
        StringBuilder out = new StringBuilder();
        while (!queue.isEmpty()) out.append(queue.poll()).append(' ');
        System.out.println(out);
        try {
            ((List<String>) read(write(List.of("a", "b", "c")))).add("d");
        } catch (UnsupportedOperationException e) {
            System.out.println(e);
        }
    }

    /** Writes another number in place of the last one that is `from`. */
    static void damage(String name, Object of, int from, int to) throws Exception {
        byte[] bytes = write(of);
        int at = bytes.length - 4;
        while ((bytes[at] << 24 | (bytes[at + 1] & 0xFF) << 16 | (bytes[at + 2] & 0xFF) << 8 | bytes[at + 3] & 0xFF) != from) at--;
        for (int i = 0; i < 4; i++) bytes[at + i] = (byte) (to >>> 24 - 8 * i);
        try {
            System.out.println(name + " " + from + " " + to + " " + read(bytes));
        } catch (Exception e) {
            System.out.println(name + " " + from + " " + to + " " + e + " " + e.getCause());
        }
    }

    static void damaged() throws Exception {
        Map<Integer, Integer> map = new TreeMap<>(Map.of(1, 1, 2, 2, 4, 4));
        List<Integer> list = List.of(1, 2, 4);
        for (int size : new int[] {-1, 0, 2, 4}) {
            damage("HashSet", new HashSet<>(list), 3, size);
            damage("HashMap", new HashMap<>(map), 3, size);
            damage("LinkedHashMap", new LinkedHashMap<>(map), 3, size);
            damage("TreeMap", new TreeMap<>(map), 3, size);
            damage("TreeSet", new TreeSet<>(list), 3, size);
            damage("Hashtable", new Hashtable<>(map), 3, size);
            damage("List.of", list, 3, size);
            if (size >= 0) damage("PriorityQueue", new PriorityQueue<>(list), 3, size);
            if (size >= 0) damage("Vector", new Vector<>(list), 3, size);
        }
        damage("nCopies", Collections.nCopies(2, "x"), 2, 0);
        damage("Set.of", Set.of(7), 2, 9);
        damage("Set.of", Set.of(7), 2, 4);
        for (float loadFactor : new float[] {-1, 0, Float.NaN, 9}) {
            int from = Float.floatToIntBits(0.75f);
            int to = Float.floatToIntBits(loadFactor);
            damage("HashMap", new HashMap<>(map), from, to);
            damage("HashSet", new HashSet<>(list), from, to);
            damage("Hashtable", new Hashtable<>(map), from, to);
        }
        damage("HashSet", new HashSet<>(list), 16, -1);
        damage("Hashtable", new Hashtable<>(map), 11, 0);
    }

    public static void main(String[] args) throws Exception {
        plain();
        maps();
        wrappers();
        change();
        damaged();
    }
}
