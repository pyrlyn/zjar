package com.example;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.ListIterator;
import java.util.Random;

/** Long random sequences of calls on a list, a part of it and a part of that. */
public class Main {
    static int step(Random random, List<Integer> list) {
        int size = list.size();
        int some = random.nextInt(12);
        int at = random.nextInt(size + 2) - (size > 20 ? 0 : random.nextInt(2));
        switch (random.nextInt(18)) {
            case 0:
                return list.remove(at);
            case 1:
                return list.set(at, some);
            case 2:
                return list.get(at);
            case 3:
                return list.remove((Object) some) ? 1 : 0;
            case 4:
                list.add(at, some);
                return 0;
            case 5:
                return list.indexOf(some) * 100 + list.lastIndexOf(some);
            case 6:
                return list.addAll(at, new ArrayList<>(list.subList(0, Math.min(size, some)))) ? 1 : 0;
            case 7:
                return list.removeIf(i -> i == some) ? 1 : 0;
            case 8:
                return list.removeAll(two(some, some + 1)) ? 1 : 0;
            case 9:
                if (size > 30) list.subList(5, size - 5).clear();
                return 0;
            case 10:
                list.replaceAll(i -> (i * 5 + some) % 12);
                return 0;
            case 11:
                if (some == 0) list.sort((a, b) -> b - a);
                return 0;
            case 12:
                ListIterator<Integer> it = list.listIterator(at);
                int sum = 0;
                while (it.hasPrevious()) {
                    int i = it.previous();
                    if (i == some) it.remove();
                    else if (i == some + 1) it.add(some);
                    else if (i == some + 2) it.set(some);
                    sum += i;
                    if (random.nextInt(8) == 0) break;
                }
                return sum;
            case 13:
                Iterator<Integer> each = list.iterator();
                while (each.hasNext()) if (each.next() == some) each.remove();
                return list.size();
            default:
                list.add(some);
                return list.hashCode();
        }
    }

    static List<Integer> two(int a, int b) {
        List<Integer> list = new ArrayList<>(2);
        list.add(a);
        list.add(b);
        return list;
    }

    static String tried(Random random, List<Integer> list) {
        try {
            return "" + step(random, list);
        } catch (IndexOutOfBoundsException e) {
            return e.getMessage();
        }
    }

    public static void main(String[] args) {
        for (int seed = 0; seed < 40; seed++) {
            Random random = new Random(seed);
            List<Integer> list = new ArrayList<>(seed % 3);
            int hash = 0;
            for (int round = 0; round < 25; round++) {
                for (int i = 0; i < 12; i++) hash = hash * 31 + tried(random, list).hashCode();
                int from = random.nextInt(list.size() + 1);
                List<Integer> part = list.subList(from, from + random.nextInt(list.size() - from + 1));
                for (int i = 0; i < 6; i++) hash = hash * 31 + tried(random, part).hashCode();
                from = random.nextInt(part.size() + 1);
                List<Integer> inner = part.subList(from, from + random.nextInt(part.size() - from + 1));
                for (int i = 0; i < 6; i++) hash = hash * 31 + tried(random, inner).hashCode();
                hash = hash * 31 + (inner + "" + part + list).hashCode();
            }
            System.out.println(seed + " " + hash + " " + list);
        }
    }
}
