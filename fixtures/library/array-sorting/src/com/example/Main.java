package com.example;

import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;

/** Sorts of objects, with every call of the comparator for short arrays. */
public final class Main {
    private static final class Card implements Comparable<Card> {
        final int value;
        final int number;

        Card(int value, int number) {
            this.value = value;
            this.number = number;
        }

        @Override
        public int compareTo(Card other) {
            System.out.print(this + "?" + other + " ");
            return Integer.compare(value, other.value);
        }

        @Override
        public String toString() {
            return value + "" + (char) ('a' + number % 26);
        }
    }

    private static int random = 42;

    private static int next(int below) {
        random = random * 1103515245 + 12345;
        return (random >>> 16) % below;
    }

    public static void main(String[] args) {
        for (int length = 0; length < 32; length += length < 6 ? 1 : 5) {
            for (int shape = 0; shape < 4; shape++) {
                Card[] cards = new Card[length];
                for (int i = 0; i < length; i++) cards[i] = new Card(shape == 0 ? i : shape == 1 ? length - i : next(shape == 2 ? 4 : 100), i);
                sorts(cards);
            }
        }
        words();
        longOnes();
        contradictory();
    }

    private static void sorts(Card[] cards) {
        Card[] one = cards.clone();
        Arrays.sort(one);
        System.out.println(Arrays.toString(one));
        Card[] two = cards.clone();
        Arrays.sort(two, (a, b) -> {
            System.out.print(a + "<" + b + " ");
            return b.value - a.value;
        });
        System.out.println(Arrays.toString(two));
        Card[] three = cards.clone();
        Arrays.parallelSort(three);
        System.out.println(Arrays.toString(three));
        if (cards.length < 4) return;
        Arrays.sort(cards, 1, cards.length - 1);
        Arrays.sort(cards, 1, cards.length - 2, Comparator.comparingInt((Card c) -> -c.value).thenComparing(c -> c.number));
        Arrays.parallelSort(cards, 0, 3, Collections.reverseOrder());
        Arrays.parallelSort(cards, 1, 4);
        System.out.println(Arrays.toString(cards));
    }

    private static void words() {
        String[] words = {"the", "quick", "brown", "Fox", "jumps", "over", "The", "lazy", "dog", "and", "Runs", "away", "from", "it"};
        Arrays.sort(words);
        System.out.println(Arrays.toString(words));
        Arrays.sort(words, String.CASE_INSENSITIVE_ORDER);
        System.out.println(Arrays.toString(words));
        Arrays.sort(words, Comparator.comparing(String::length).thenComparing(Comparator.reverseOrder()));
        System.out.println(Arrays.toString(words));
        words[3] = null;
        Arrays.sort(words, Comparator.nullsFirst(Comparator.naturalOrder()));
        System.out.println(Arrays.toString(words));
    }

    /** More than Java sorts in one step, so only the results are the same. */
    private static void longOnes() {
        for (int length : new int[] {32, 33, 63, 64, 100, 1000, 5000}) {
            for (int below : new int[] {3, 50, 1 << 15}) {
                Integer[] numbers = new Integer[length];
                int[] keys = new int[length];
                for (int i = 0; i < length; i++) {
                    keys[i] = next(below);
                    numbers[i] = i;
                }
                Arrays.sort(numbers, (a, b) -> Integer.compare(keys[a], keys[b]));
                System.out.print(Arrays.hashCode(numbers) + " ");
                Arrays.parallelSort(numbers, 3, length - 3, Comparator.reverseOrder());
                System.out.print(Arrays.hashCode(numbers) + " ");
                Arrays.sort(numbers);
                System.out.println(numbers[0] + " " + numbers[length - 1]);
            }
        }
    }

    /** Stops in the middle. Everything is still there, and freed once. */
    private static void contradictory() {
        String[] a = {"d", "a", "c", "b", "e"};
        int[] calls = {0};
        try {
            Arrays.sort(a, (x, y) -> {
                if (++calls[0] == 4) throw new IllegalStateException(x + y);
                return x.compareTo(y);
            });
        } catch (IllegalStateException e) {
            System.out.println(e + " " + a.length + Arrays.toString(a));
        }
    }
}
