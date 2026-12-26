package com.example;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The entries stay in the order in which the program puts or uses them. */
public class Main {
    private static final class Cache<K, V> extends LinkedHashMap<K, V> {
        private static final long serialVersionUID = 1;
        private final int most;

        Cache(int most) {
            super(16, 0.75f, true);
            this.most = most;
        }

        @Override
        protected boolean removeEldestEntry(Map.Entry<K, V> eldest) {
            if (size() > most) System.out.println("drops " + eldest);
            return size() > most;
        }
    }

    private static void message(Runnable what) {
        try {
            what.run();
            System.out.println("nothing");
        } catch (RuntimeException e) {
            System.out.println(e);
        }
    }

    public static void main(String[] args) {
        Map<String, Integer> lengths = new LinkedHashMap<>();
        for (String word : "zebra apple mango apple kiwi zebra fig".split(" ")) lengths.merge(word, word.length(), Integer::sum);
        System.out.println(lengths + " " + lengths.keySet() + " " + lengths.values());
        lengths.remove("mango");
        lengths.put("mango", 1);
        lengths.put("apple", 2);
        System.out.println(lengths + " " + new LinkedHashMap<>(lengths).equals(new HashMap<>(lengths)));

        Cache<Integer, String> cache = new Cache<>(3);
        for (int i = 0; i < 5; i++) {
            cache.put(i, "page " + i);
            cache.get(i - 2);
            cache.getOrDefault(1, "none");
        }
        System.out.println(cache + " " + cache.containsValue("page 4"));
        cache.computeIfAbsent(7, key -> "page seven");
        cache.replace(4, "four");
        System.out.println(cache.entrySet());
        message(() -> {
            for (Integer key : cache.keySet()) cache.get(key);
        });
        message(() -> cache.forEach((key, value) -> cache.remove(key)));
        System.out.println(cache);

        Set<String> set = new LinkedHashSet<>(Arrays.asList("c", "a", "b", "a", "c"));
        System.out.println(set + " " + set.add("a") + " " + set.add("d") + " " + set.remove("c") + " " + set.add("c") + " " + set);
        for (Iterator<String> it = set.iterator(); it.hasNext(); ) if (it.next().compareTo("c") < 0) it.remove();
        System.out.println(set + " " + Arrays.toString(set.toArray()) + " " + set.equals(Set.of("c", "d")));
        message(() -> new LinkedHashSet<>((Collection<String>) null));
        message(() -> new LinkedHashMap<>(-1, 1));
        message(() -> new LinkedHashSet<>(-1));

        Map<Character, Map<Integer, List<String>>> index = new LinkedHashMap<>();
        for (String word : List.of("tea", "ten", "to", "a", "an", "tent")) {
            index.computeIfAbsent(word.charAt(0), key -> new LinkedHashMap<>()).computeIfAbsent(word.length(), key -> new ArrayList<>()).add(word);
        }
        System.out.println(index);
    }
}
