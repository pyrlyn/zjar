package com.example;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

public class Main {
    static final class K implements Comparable<K> {
        final int n;
        K(int n) { this.n = n; }
        public int hashCode() { return n % 7 * 16; }
        public boolean equals(Object o) {
            if ((n & 3) == 0) Thread.yield();
            return o instanceof K && ((K) o).n == n;
        }
        public int compareTo(K o) { return Integer.compare(n, o.n); }
    }
    static volatile Throwable bad;
    static void all(int n, java.util.function.IntConsumer r) throws Exception {
        Thread[] t = new Thread[n];
        for (int i = 0; i < n; i++) {
            int k = i;
            t[i] = new Thread(() -> { try { r.accept(k); } catch (Throwable e) { bad = e; } });
            t[i].start();
        }
        for (Thread x : t) x.join();
        if (bad != null) { bad.printStackTrace(); bad = null; }
    }
    static void nap() { try { Thread.sleep(0, 1); } catch (InterruptedException e) {} }
    public static void main(String[] a) throws Exception {
        ConcurrentHashMap<K, Integer> m = new ConcurrentHashMap<>();
        all(6, k -> { for (int i = 0; i < 600; i++) m.merge(new K(i % 50), 1, Integer::sum); });
        int s = 0;
        for (int v : m.values()) s += v;
        System.out.println(s + " " + m.size());
        all(6, k -> {
            for (int i = 0; i < 400; i++) {
                K x = new K(1000 * (k + 1) + i % 40);
                if (m.put(x, i) != null) throw new Error("there");
                Integer g = m.get(x);
                if (g == null || g != i) throw new Error("get " + g);
                if (m.remove(x) != i) throw new Error("remove");
                if (m.get(new K(i % 50)) == null) throw new Error("lost");
            }
        });
        System.out.println(m.size());
        AtomicInteger calls = new AtomicInteger();
        ConcurrentHashMap<K, String> once = new ConcurrentHashMap<>(2);
        all(8, k -> {
            for (int i = 0; i < 100; i++) {
                String v = once.computeIfAbsent(new K(i), q -> {
                    calls.incrementAndGet();
                    if (q.n % 10 == 0) nap();
                    return "v" + q.n;
                });
                if (!v.equals("v" + i)) throw new Error(v);
            }
        });
        System.out.println(calls + " " + once.size() + " " + new TreeMap<>(once).values());
        ConcurrentHashMap<Integer, Integer> c = new ConcurrentHashMap<>();
        all(8, k -> {
            for (int i = 0; i < 100; i++) c.compute(i % 5, (q, v) -> {
                int r = v == null ? 0 : v;
                Thread.yield();
                return r + 1;
            });
        });
        System.out.println(c);
        all(8, k -> {
            for (int i = 0; i < 700; i++) {
                c.put(k * 100000 + i, i);
                if (i % 200 == 0) nap();
                if (i % 50 == 0) c.computeIfPresent(k * 100000 + i / 2, (q, v) -> {
                    nap();
                    return null;
                });
            }
        });
        int h = 0;
        for (int k : c.keySet()) h++;
        System.out.println(h == c.size() ? "same " + h : h + " " + c.size());
        all(4, k -> {
            for (int i = 0; i < 30; i++) {
                if (k == 0) c.clear();
                else for (int j = 0; j < 60; j++) c.merge(j, 1, (x, y) -> {
                    Thread.yield();
                    return x + y;
                });
            }
        });
        h = 0;
        for (int k : c.keySet()) h++;
        System.out.println(h == c.size());
        ConcurrentHashMap<String, Integer> r = new ConcurrentHashMap<>();
        try {
            r.computeIfAbsent("AaAa", k -> r.computeIfAbsent("BBBB", q -> 1));
        } catch (IllegalStateException e) {
            System.out.println(e);
        }
        r.put("AaAa", 1);
        try {
            r.compute("AaAa", (k, v) -> { r.put("BBBB", 5); return 2; });
        } catch (IllegalStateException e) {
            System.out.println(e);
        }
        System.out.println(r);
        Set<Integer> ks = ConcurrentHashMap.newKeySet();
        AtomicInteger won = new AtomicInteger();
        all(6, k -> { for (int i = 0; i < 1000; i++) if (ks.add(i)) won.incrementAndGet(); });
        System.out.println(won + " " + ks.size());
    }
}
