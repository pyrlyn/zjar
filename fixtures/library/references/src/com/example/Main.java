package com.example;

import java.lang.ref.PhantomReference;
import java.lang.ref.Reference;
import java.lang.ref.ReferenceQueue;
import java.lang.ref.SoftReference;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class Main {
    static final class Big {
        final int number;
        final Object other;

        Big(int number, Object other) {
            this.number = number;
            this.other = other;
        }
    }

    static final class Named extends WeakReference<Big> {
        final String name;

        Named(Big big, String name, ReferenceQueue<Object> queue) {
            super(big, queue);
            this.name = name;
        }

        public String toString() {
            return name;
        }
    }

    /** A cache as programs write it. */
    static final class Cache {
        private final Map<Integer, Named> all = new HashMap<>();
        private final ReferenceQueue<Object> queue = new ReferenceQueue<>();

        Big get(int number) {
            for (Reference<?> gone; (gone = queue.poll()) != null;) all.values().remove(gone);
            Named known = all.get(number);
            Big big = known == null ? null : known.get();
            if (big == null) all.put(number, new Named(big = new Big(number, null), "n" + number, queue));
            return big;
        }
    }

    static Big kept;

    static void await(Reference<?> reference) throws InterruptedException {
        for (int i = 0; i < 2000 && !reference.refersTo(null); i++) {
            System.gc();
            Thread.sleep(1);
        }
    }

    static void clearedOnlyWhenGone() throws InterruptedException {
        Big big = new Big(1, "text");
        WeakReference<Big> weak = new WeakReference<>(big);
        SoftReference<Big> soft = new SoftReference<>(big);
        PhantomReference<Big> phantom = new PhantomReference<>(big, null);
        System.gc();
        System.out.println(weak.get() == big && soft.get() == big);
        System.out.println(phantom.get() + " " + phantom.refersTo(big) + " " + weak.refersTo(null));
        System.out.println(weak.isEnqueued() + " " + weak.enqueue() + " " + weak.get());
        kept = soft.get();
        Reference.reachabilityFence(big);
        big = null;
        System.gc();
        System.out.println(soft.get().number + " " + soft.get().other);
        weak = new WeakReference<>(kept);
        kept = null;
        soft.clear();
        await(weak);
        System.out.println(weak.get() + " " + soft.get() + " " + phantom.refersTo(null));
    }

    static List<Named> references(ReferenceQueue<Object> queue, List<Big> strong, int count) {
        List<Named> all = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Big big = new Big(i, i % 3 == 0 ? null : new Big(-i, null));
            if (i % 4 == 0) strong.add(big);
            all.add(new Named(big, "r" + i, i % 5 == 0 ? null : queue));
        }
        return all;
    }

    static void queues() throws InterruptedException {
        ReferenceQueue<Object> queue = new ReferenceQueue<>();
        List<Big> strong = new ArrayList<>();
        List<Named> all = references(queue, strong, 200);
        for (Named one : all) if (one.name.charAt(one.name.length() - 1) % 4 != 0 && !strong.contains(one.get())) await(one);
        System.gc();
        int gone = 0, sum = 0, wrong = 0;
        for (int i = 0; i < all.size(); i++) if (i % 4 != 0 && i % 5 != 0) gone++;
        while (gone > 0) {
            Named one = (Named) queue.remove(1000);
            if (one == null) break;
            gone--;
            int number = Integer.parseInt(one.name.substring(1));
            sum += number;
            if (number % 4 == 0 || number % 5 == 0 || one.get() != null || one.isEnqueued() || one.enqueue()) wrong++;
        }
        System.out.println(gone + " " + sum + " " + wrong + " " + queue.poll() + " " + strong.size());
        int alive = 0;
        for (Named one : all) if (one.get() != null) alive += one.get().number;
        System.out.println(alive);
        System.out.println(all.get(4).enqueue() + " " + all.get(4).isEnqueued() + " " + all.get(8).enqueue() + " " + all.get(8).enqueue() + " " + all.get(20).enqueue());
        System.out.println(queue.poll() + " " + queue.remove() + " " + queue.poll() + " " + all.get(4).get() + " " + all.get(20).get());
        System.out.println(strong.get(1).number);
    }

    static void cleared() throws InterruptedException {
        ReferenceQueue<Object> queue = new ReferenceQueue<>();
        Big big = new Big(1, null);
        Named one = new Named(big, "one", queue), two = new Named(new Big(2, null), "two", queue);
        one.clear();
        Reference.reachabilityFence(big);
        big = null;
        await(two);
        System.out.println(queue.remove() + " " + queue.poll() + " " + one.isEnqueued() + " " + one.enqueue() + " " + queue.poll());
        try {
            queue.remove(-1);
        } catch (IllegalArgumentException e) {
            System.out.println(e.getMessage());
        }
        long start = System.nanoTime();
        System.out.println(queue.remove(20) + " " + (System.nanoTime() - start >= 19_000_000));
        try {
            new Named(null, "null", null).get().hashCode();
        } catch (NullPointerException e) {
            System.out.println("null");
        }
    }

    static void constants() {
        WeakReference<Object> text = new WeakReference<>("text"), type = new WeakReference<>(Main.class), small = new WeakReference<>(7);
        System.gc();
        System.out.println(text.get() + " " + type.get() + " " + small.get());
        text.clear();
        System.out.println(text.get());
        WeakReference<int[]> array = new WeakReference<>(new int[1000]);
        System.out.println(array.get() == null || array.get().length == 1000);
    }

    static void ofReferences() throws InterruptedException {
        WeakReference<WeakReference<Big>> outer = new WeakReference<>(new WeakReference<>(new Big(1, null)));
        await(outer);
        System.out.println(outer.get());
        ReferenceQueue<Object> queue = new ReferenceQueue<>();
        for (int i = 0; i < 1000; i++) new Named(new Big(i, null), "lost", queue);
        queue = null;
        Cache cache = new Cache();
        Big five = cache.get(5);
        int sum = 0;
        for (int i = 0; i < 20_000; i++) sum += cache.get(i % 100).number;
        System.out.println(sum + " " + (cache.get(5) == five));
    }

    static void threads() throws InterruptedException {
        ReferenceQueue<Object> queue = new ReferenceQueue<>();
        int[] sum = new int[1];
        Thread cleaner = new Thread(() -> {
            try {
                for (;;) {
                    Named one = (Named) queue.remove();
                    sum[0] += Integer.parseInt(one.name);
                }
            } catch (InterruptedException e) {
                System.out.println("interrupted " + Thread.currentThread().isInterrupted());
            }
        });
        cleaner.start();
        List<Named> all = new ArrayList<>();
        for (int i = 0; i < 300; i++) {
            all.add(new Named(new Big(i, null), "" + i, queue));
            if (i % 50 == 0) Thread.sleep(1);
        }
        for (Named one : all) await(one);
        for (int i = 0; i < 2000 && sum[0] != 299 * 150; i++) Thread.sleep(1);
        cleaner.interrupt();
        cleaner.join();
        System.out.println(sum[0]);
    }

    public static void main(String[] args) throws InterruptedException {
        clearedOnlyWhenGone();
        queues();
        cleared();
        constants();
        ofReferences();
        threads();
    }
}
