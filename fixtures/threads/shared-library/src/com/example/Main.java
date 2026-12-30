package com.example;

import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

public class Main {
    static void all(int n, Runnable r) throws Exception {
        Thread[] t = new Thread[n];
        for (int i = 0; i < n; i++) { t[i] = new Thread(r, "w" + i); t[i].start(); }
        for (Thread x : t) x.join();
    }
    public static void main(String[] a) throws Exception {
        StringBuffer sb = new StringBuffer();
        all(6, () -> { for (int i = 0; i < 2000; i++) sb.append("ab").append(1); });
        System.out.println(sb.length());
        StringBuffer s2 = new StringBuffer();
        all(4, () -> {
            for (int i = 0; i < 500; i++) synchronized (s2) {
                s2.append('<');
                Thread.yield();
                s2.append('>');
            }
        });
        System.out.println(s2.toString().replace("<>", "").length());
        StringBuffer s3 = new StringBuffer();
        Thread h = new Thread(() -> {
            synchronized (s3) {
                s3.append("a");
                try { Thread.sleep(40); } catch (InterruptedException e) {}
                s3.append("b");
            }
        });
        h.start();
        while (s3.length() == 0) Thread.yield();
        s3.append("c");
        h.join();
        System.out.println(s3);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        PrintStream ps = new PrintStream(out, true);
        all(4, () -> {
            for (int i = 0; i < 400; i++) ps.println("line of " + Thread.currentThread().getName());
        });
        Map<String,Integer> m = new TreeMap<>();
        for (String l : out.toString().split("\n")) m.merge(l, 1, Integer::sum);
        System.out.println(m);
        File f = File.createTempFile("thr", "x");
        try (PrintWriter w = new PrintWriter(new BufferedWriter(new FileWriter(f), 16))) {
            all(4, () -> {
                for (int i = 0; i < 300; i++) w.println("line of " + Thread.currentThread().getName());
            });
        }
        m.clear();
        try (BufferedReader r = new BufferedReader(new FileReader(f))) {
            all(3, () -> {
                try {
                    for (String l; (l = r.readLine()) != null; ) synchronized (m) {
                        m.merge(l, 1, Integer::sum);
                    }
                } catch (IOException e) {
                    System.out.println(e);
                }
            });
        }
        System.out.println(m);
        f.delete();
        AtomicInteger n = new AtomicInteger();
        AtomicLong l = new AtomicLong();
        AtomicReference<String> r = new AtomicReference<>("");
        all(8, () -> {
            for (int i = 0; i < 4000; i++) {
                n.incrementAndGet();
                l.updateAndGet(x -> x + 2);
                if (i % 50 == 0) r.accumulateAndGet("x", String::concat);
            }
        });
        System.out.println(n + " " + l + " " + r.get().length());
        ConcurrentHashMap<Integer, Integer> c = new ConcurrentHashMap<>();
        all(8, () -> {
            for (int i = 0; i < 3000; i++) {
                c.merge(i % 1000, 1, Integer::sum);
                c.compute(-1, (k, v) -> v == null ? 1 : v + 1);
                c.computeIfAbsent(i, k -> 0);
                if (i % 3 == 0) c.remove(i + 100000);
                c.put(i + 100000, i);
                if (i % 1000 == 0) for (int k : c.keySet()) if (k == -5) return;
            }
        });
        int sum = 0;
        for (int i = 0; i < 1000; i++) sum += c.get(i);
        System.out.println(sum + " " + c.get(-1) + " " + c.size());
        Hashtable<Integer, Integer> t = new Hashtable<>();
        Vector<Integer> v = new Vector<>();
        all(4, () -> {
            for (int i = 0; i < 2000; i++) { t.merge(i % 100, 1, Integer::sum); v.add(i); }
        });
        sum = 0;
        for (int x : t.values()) sum += x;
        System.out.println(sum + " " + v.size());
        Random rnd = new Random(5);
        all(4, () -> { for (int i = 0; i < 3000; i++) rnd.nextInt(); });
        System.out.println(rnd.nextInt());
        PipedCheck.go();
    }
    static class PipedCheck {
        static volatile boolean stop;
        static int seen;
        static void go() throws Exception {
            Thread s = new Thread(() -> { while (!stop) seen++; });
            s.start();
            Thread.sleep(20);
            stop = true;
            s.join();
            System.out.println(seen > 0);
            Object[] shared = new Object[1];
            Thread[] t = new Thread[4];
            for (int k = 0; k < 4; k++) {
                t[k] = new Thread(() -> {
                    int q = 0;
                    for (int i = 0; i < 30000; i++) {
                        shared[0] = new int[] {i};
                        q += ((int[]) shared[0])[0];
                    }
                });
                t[k].start();
            }
            for (Thread x : t) x.join();
            System.out.println("raced");
        }
    }
}
