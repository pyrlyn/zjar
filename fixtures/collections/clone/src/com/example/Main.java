package com.example;

import java.util.*;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.concurrent.ConcurrentSkipListSet;
import java.util.concurrent.CopyOnWriteArrayList;

/** What a copy has, that changes in one of the two do not reach the other, and its class. */
public class Main {
    enum Color { RED, GREEN, BLUE }

    static class Names extends ArrayList<String> {
        String title = "names";

        void grow() {
            modCount += 5;
        }

        int changes() {
            return modCount;
        }
    }

    static class Cache extends LinkedHashMap<Integer, String> {
        final int most;

        Cache(int most) {
            super(4, 0.5f, true);
            this.most = most;
        }

        protected boolean removeEldestEntry(Map.Entry<Integer, String> eldest) {
            return size() > most;
        }
    }

    static class Pairs extends AbstractMap<String, String> implements Cloneable {
        Set<Entry<String, String>> set = new LinkedHashSet<>();

        public Set<Entry<String, String>> entrySet() {
            return set;
        }

        Pairs copy() throws CloneNotSupportedException {
            Pairs copy = (Pairs) clone();
            copy.set = new LinkedHashSet<>(set);
            return copy;
        }
    }

    static String of(Object value) {
        return value.getClass().getName() + " " + value;
    }

    @SuppressWarnings("unchecked")
    static <E> void collection(Collection<E> from, Collection<E> copy, E more) {
        System.out.println(of(copy) + " " + (from == copy) + " " + from.equals(copy) + " " + (from.hashCode() == copy.hashCode()));
        copy.add(more);
        System.out.println(from + " " + copy);
        from.clear();
        System.out.println(from + " " + copy);
        from.add(more);
        copy.remove(more);
        System.out.println(from + " " + copy + " " + from.size() + " " + copy.size());
    }

    static <K, V> void map(Map<K, V> from, Map<K, V> copy, K key, V value) {
        System.out.println(of(copy) + " " + (from == copy) + " " + from.equals(copy));
        copy.put(key, value);
        System.out.println(from + " " + copy);
        if (!(from instanceof ConcurrentSkipListMap)) for (Map.Entry<K, V> entry : from.entrySet()) entry.setValue(value);
        System.out.println(from + " " + copy);
        from.clear();
        System.out.println(from + " " + copy + " " + from.size() + " " + copy.size() + " " + copy.keySet() + " " + copy.values());
    }

    @SuppressWarnings("unchecked")
    public static void main(String[] args) throws Exception {
        List<String> words = List.of("one", "two", "three", "four", "five");
        ArrayList<String> list = new ArrayList<>(words);
        collection(list, (ArrayList<String>) list.clone(), "six");
        Vector<String> vector = new Vector<>(words);
        collection(vector, (Vector<String>) vector.clone(), "six");
        Stack<String> stack = new Stack<>();
        stack.addAll(words);
        stack.push("top");
        collection(stack, (Stack<String>) stack.clone(), "six");
        System.out.println(((Vector<String>) new Vector<String>(50, 3).clone()).capacity());
        ArrayDeque<String> deque = new ArrayDeque<>(words);
        deque.addFirst("zero");
        ArrayDeque<String> turned = deque.clone();
        turned.addFirst("minus");
        System.out.println(of(turned) + " " + deque);
        collection(deque, deque.clone(), "six");
        LinkedList<String> linked = new LinkedList<>(words);
        linked.remove(2);
        collection(linked, (LinkedList<String>) linked.clone(), "six");
        HashSet<String> set = new HashSet<>(words);
        collection(set, (HashSet<String>) set.clone(), "six");
        LinkedHashSet<String> ordered = new LinkedHashSet<>(words);
        collection(ordered, (LinkedHashSet<String>) ordered.clone(), "six");
        TreeSet<String> tree = new TreeSet<>(Comparator.reverseOrder());
        tree.addAll(words);
        collection(tree, (TreeSet<String>) tree.clone(), "six");
        EnumSet<Color> colors = EnumSet.of(Color.RED, Color.BLUE);
        EnumSet<Color> two = colors.clone();
        two.add(Color.GREEN);
        System.out.println(colors + " " + two + " " + colors.equals(two));
        CopyOnWriteArrayList<String> writes = new CopyOnWriteArrayList<>(words);
        collection(writes, (CopyOnWriteArrayList<String>) writes.clone(), "six");
        ConcurrentSkipListSet<String> skip = new ConcurrentSkipListSet<>(words);
        collection(skip, skip.clone(), "six");

        HashMap<String, Integer> map = new HashMap<>();
        for (String word : words) map.put(word, word.length());
        map(map, (HashMap<String, Integer>) map.clone(), "six", 6);
        LinkedHashMap<String, Integer> linkedMap = new LinkedHashMap<>();
        for (String word : words) linkedMap.put(word, word.length());
        map(linkedMap, (LinkedHashMap<String, Integer>) linkedMap.clone(), "six", 6);
        TreeMap<String, Integer> treeMap = new TreeMap<>(Comparator.comparing(String::length).thenComparing(Comparator.reverseOrder()));
        for (String word : words) treeMap.put(word, word.length());
        TreeMap<String, Integer> ofTree = (TreeMap<String, Integer>) treeMap.clone();
        System.out.println((ofTree.comparator() == treeMap.comparator()) + " " + ofTree.headMap("four") + " " + ofTree.firstEntry());
        map(treeMap, ofTree, "six", 6);
        EnumMap<Color, Integer> enumMap = new EnumMap<>(Map.of(Color.BLUE, 3, Color.RED, 1));
        map(enumMap, enumMap.clone(), Color.GREEN, 2);
        Hashtable<String, Integer> table = new Hashtable<>();
        for (String word : words) table.put(word, word.length());
        table.remove("two");
        map(table, (Hashtable<String, Integer>) table.clone(), "six", 6);
        System.out.println(of(new Hashtable<String, String>().clone()));
        ConcurrentSkipListMap<String, Integer> skipMap = new ConcurrentSkipListMap<>(ofTree);
        map(skipMap, skipMap.clone(), "seven", 7);
        IdentityHashMap<Object, Integer> identity = new IdentityHashMap<>();
        Object key = new String("k");
        identity.put(key, 1);
        IdentityHashMap<Object, Integer> same = (IdentityHashMap<Object, Integer>) identity.clone();
        identity.clear();
        System.out.println(same.get(key) + " " + same.get(new String("k")) + " " + same.size() + " " + identity.size());
        Properties defaults = new Properties();
        defaults.setProperty("d", "0");
        Properties properties = new Properties(defaults);
        properties.setProperty("p", "1");
        Properties copied = (Properties) properties.clone();
        copied.setProperty("q", "2");
        System.out.println(copied.getClass().getName() + " " + copied.getProperty("d") + copied.getProperty("p") + copied.getProperty("q") + " " + properties.getProperty("q") + " " + properties + " " + copied.size());

        BitSet bits = new BitSet(200);
        bits.set(3);
        BitSet others = (BitSet) bits.clone();
        others.set(700);
        System.out.println(bits + " " + others + " " + bits.size() + " " + ((BitSet) bits.clone()).size() + " " + others.size() + " " + ((BitSet) others.clone()).size());
        BitSet grown = new BitSet();
        grown.set(500);
        grown.set(500, false);
        grown.set(1);
        System.out.print(grown.size() + " ");
        System.out.println(((BitSet) grown.clone()).size() + " " + grown.size());

        // The table of the copy can have another size, and so another order.
        for (int size = 1; size < 200; size += 13) {
            HashMap<Integer, Integer> wide = new HashMap<>(size * 7, 0.3f + size / 100f);
            for (int i = 0; i < size; i++) wide.put(i * 7919 ^ i << 20, i);
            for (int i = 0; i < size; i += 3) wide.remove(i * 7919 ^ i << 20);
            HashMap<Integer, Integer> narrow = (HashMap<Integer, Integer>) wide.clone();
            System.out.println(wide.keySet() + " " + narrow.keySet());
            for (int i = 0; i < size; i++) narrow.put(i * 104729, i);
            System.out.println(narrow.keySet());
        }

        Names names = new Names();
        names.add("x");
        names.grow();
        Names more = (Names) names.clone();
        more.title = "more";
        more.add("y");
        System.out.println(names + names.title + names.changes() + " " + more + more.title + more.changes());
        Cache cache = new Cache(3);
        for (int i = 0; i < 5; i++) cache.put(i, "v" + i);
        cache.get(2);
        Cache second = (Cache) cache.clone();
        second.get(3);
        second.put(9, "v9");
        System.out.println(cache + " " + second + " " + second.most + " " + second.getClass().getSimpleName());
        Pairs pairs = new Pairs();
        pairs.set.add(Map.entry("a", "b"));
        Pairs again = pairs.copy();
        again.set.clear();
        System.out.println(pairs + " " + again);
    }
}
