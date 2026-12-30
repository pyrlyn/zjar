package com.example;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.Spliterator;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.Vector;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/** Streams of arrays, texts and collections, and what their spliterators say. */
public class Main {
    enum Color { RED, GREEN, BLUE }

    static void fails(Runnable action) {
        try {
            action.run();
            System.out.println("no exception");
        } catch (RuntimeException e) {
            System.out.println(e);
        }
    }

    static void known(String what, Spliterator<?> s) {
        System.out.println(what + " " + Integer.toHexString(s.characteristics()) + " " + s.estimateSize());
    }

    static void texts() {
        known("chars", "abc".chars().spliterator());
        known("chars", "ab\u1234c".chars().spliterator());
        known("codePoints", "abc".codePoints().spliterator());
        known("codePoints", "ab\ud83d\ude00".codePoints().spliterator());
        known("lines", "a\nb\r\nc".lines().spliterator());
        known("lines", "a\nb\r\nc\u1234".lines().spliterator());
        CharSequence builder = new StringBuilder("hey");
        known("builder", builder.chars().spliterator());
        known("builder", builder.codePoints().spliterator());
        CharSequence own = new CharSequence() {
            public int length() {
                return 2;
            }

            public char charAt(int i) {
                return 'x';
            }

            public CharSequence subSequence(int from, int to) {
                return this;
            }
        };
        known("own", own.chars().spliterator());
        known("own", own.codePoints().spliterator());
        System.out.println(own.chars().sum() + " " + own.codePoints().count());
        System.out.println("a\n\nb\r\nc\r".lines().toList() + " " + "".lines().count() + " " + "\n".lines().toList() + " " + "\ud83d".codePoints().boxed().toList() + " " + "\ude00\ud83dx\ud83d\ude00".codePoints().boxed().toList());
        System.out.println("hello world".chars().filter(c -> c == 'o').count() + " " + "hello".chars().mapToObj(c -> String.valueOf((char) c)).collect(Collectors.joining("-")));
        StringBuilder late = new StringBuilder("ab");
        IntStream chars = late.chars();
        late.append("cd");
        System.out.println(chars.count() + " " + new StringBuffer("xyz").chars().max());
    }

    static void arrays() {
        int[] numbers = {1, 2, 3};
        known("ints", Arrays.stream(numbers).spliterator());
        known("part", Arrays.stream(numbers, 1, 2).spliterator());
        known("strings", Arrays.stream(new String[] {"a"}).spliterator());
        known("longs", Arrays.spliterator(new long[] {1}));
        known("doubles", Arrays.spliterator(new double[] {1}, 0, 0));
        System.out.println(Arrays.stream(new double[] {1, 2, 4}, 1, 3).sum() + " " + Arrays.stream(new long[] {5, 6}).max() + " " + Arrays.stream(new String[] {"b", "a", "c"}, 0, 2).sorted().toList());
        fails(() -> Arrays.stream(numbers, 2, 1));
        fails(() -> Arrays.stream(numbers, -1, 1));
        fails(() -> Arrays.stream(numbers, 0, 4));
        fails(() -> Arrays.stream((int[]) null));
        fails(() -> Arrays.stream((Object[]) null));
        fails(() -> Arrays.stream((int[]) null, 0, 1));
        fails(() -> Arrays.spliterator((int[]) null));
        fails(() -> Arrays.spliterator(new Object[1], 1, 0));
        fails(() -> Arrays.spliterator((Object[]) null));
        fails(() -> Arrays.spliterator((Object[]) null, 0, 1));
        fails(() -> Stream.of((Object[]) null));
    }

    static void collection(String what, Collection<String> all) {
        known(what, all.spliterator());
        known(" stream", all.stream().spliterator());
        System.out.println(" " + all.stream().map(s -> s + s.length()).toList() + " " + all.parallelStream().filter(s -> s.length() > 1).count() + " " + all.stream().skip(1).findFirst());
        StringBuilder text = new StringBuilder();
        Spliterator<String> rest = all.spliterator();
        rest.tryAdvance(text::append);
        rest.forEachRemaining(s -> text.append(",").append(s));
        System.out.println(" " + text + " " + rest.tryAdvance(System.out::println) + " " + rest.estimateSize());
        System.out.println(" " + order(all.spliterator()));
    }

    static String order(Spliterator<?> s) {
        try {
            return String.valueOf(s.getComparator());
        } catch (IllegalStateException e) {
            return "unsorted";
        }
    }

    static void collections() {
        List<String> words = List.of("one", "to", "three", "four", "x");
        collection("ArrayList", new ArrayList<>(words));
        collection("LinkedList", new LinkedList<>(words));
        collection("Vector", new Vector<>(words));
        collection("ArrayDeque", new ArrayDeque<>(words));
        collection("PriorityQueue", new PriorityQueue<>(words));
        collection("HashSet", new HashSet<>(words));
        collection("LinkedHashSet", new LinkedHashSet<>(words));
        collection("TreeSet", new TreeSet<>(words));
        collection("subSet", new TreeSet<>(words).subSet("o", "tz"));
        collection("descending", new TreeSet<>(words).descendingSet().tailSet("to", false));
        collection("List.of", words);
        collection("List.of", List.of("aa", "b"));
        collection("asList", Arrays.asList("p", "qq"));
        collection("subList", new ArrayList<>(words).subList(1, 4));
        collection("unmodifiable", Collections.unmodifiableList(new ArrayList<>(words)));
        collection("synchronized", Collections.unmodifiableCollection(new LinkedList<>(words)));
        collection("nCopies", Collections.nCopies(3, "zz"));
        collection("singleton", Collections.singletonList("only"));
        collection("empty", Collections.emptyList());
        Map<String, String> map = new LinkedHashMap<>();
        for (String word : words) map.put(word, word.toUpperCase());
        collection("keys", map.keySet());
        collection("values", map.values());
        collection("keys", new HashMap<>(map).keySet());
        collection("values", new HashMap<>(map).values());
        collection("keys", new TreeMap<>(map).keySet());
        collection("values", new TreeMap<>(map).values());
        System.out.println(map.entrySet().stream().map(e -> e.getKey() + "=" + e.getValue()).toList());
        System.out.println(new TreeMap<>(map).entrySet().stream().sorted(Map.Entry.comparingByValue(Comparator.reverseOrder())).map(Map.Entry::getKey).toList());
        known("entries", new HashMap<>(map).entrySet().spliterator());
        known("entries", new TreeMap<>(map).entrySet().spliterator());
        known("entries", Map.of("a", 1).entrySet().spliterator());
        System.out.println(EnumSet.of(Color.BLUE, Color.RED).stream().map(Color::name).toList() + " " + Integer.toHexString(EnumSet.allOf(Color.class).spliterator().characteristics()));
        Set<Integer> squares = Stream.of(3, 1, 2).map(n -> n * n).collect(Collectors.toCollection(TreeSet::new));
        System.out.println(squares);
    }

    static void changed() {
        List<Integer> list = new ArrayList<>(List.of(1, 2, 3));
        Spliterator<Integer> late = list.spliterator();
        list.add(4);
        System.out.println(late.estimateSize());
        list.add(5);
        fails(() -> late.forEachRemaining(n -> {}));
        List<Integer> linked = new LinkedList<>(List.of(1, 2, 3));
        fails(() -> linked.stream().forEach(n -> linked.add(n)));
        Map<Integer, Integer> map = new HashMap<>(Map.of(1, 2));
        fails(() -> map.keySet().stream().forEach(n -> map.put(n + 1, n)));
        TreeMap<Integer, Integer> tree = new TreeMap<>(Map.of(1, 2, 3, 4));
        fails(() -> tree.values().stream().forEach(n -> tree.remove(3)));
        System.out.println(list + " " + linked + " " + map + " " + tree);
        fails(() -> new ArrayList<>(List.of(1)).stream().forEach(null));
        fails(() -> new HashSet<>(List.of(1)).spliterator().tryAdvance(null));
    }

    static void split() {
        for (Collection<Integer> all : List.<Collection<Integer>>of(new ArrayList<>(List.of(1, 2, 3, 4, 5, 6, 7)), Arrays.asList(1, 2, 3, 4, 5), new Vector<>(List.of(1, 2, 3)), new ArrayDeque<>(List.of(1, 2, 3, 4)))) {
            Spliterator<Integer> rest = all.spliterator();
            Spliterator<Integer> part = rest.trySplit();
            List<Integer> first = new ArrayList<>();
            List<Integer> second = new ArrayList<>();
            part.forEachRemaining(first::add);
            rest.forEachRemaining(second::add);
            System.out.println(first + " " + second + " " + rest.trySplit());
        }
    }

    public static void main(String[] args) {
        texts();
        arrays();
        collections();
        changed();
        split();
    }
}
