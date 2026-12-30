package com.example;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InvalidObjectException;
import java.io.NotSerializableException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.io.StreamCorruptedException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.concurrent.locks.*;
import java.util.function.DoubleBinaryOperator;
import java.util.function.LongBinaryOperator;

/** The locks, the atomics and the collections for threads in streams of objects, byte by byte. */
public class Main {
    /** All of them in a few buckets. */
    record Key(int number) implements Comparable<Key>, Serializable {
        public int hashCode() {
            return number % 7;
        }

        public String toString() {
            return "k" + number;
        }

        public int compareTo(Key other) {
            return Integer.compare(number, other.number);
        }
    }

    enum Longest implements LongBinaryOperator {
        MAX;

        public long applyAsLong(long a, long b) {
            return Math.max(a, b);
        }
    }

    enum Product implements DoubleBinaryOperator {
        TIMES;

        public double applyAsDouble(double a, double b) {
            return a * b;
        }
    }

    static class Backwards implements Comparator<String>, Serializable {
        private static final long serialVersionUID = 1;

        public int compare(String a, String b) {
            return b.compareTo(a);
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
    @SuppressWarnings("unchecked")
    static <T> T copy(String name, T of) throws Exception {
        byte[] first = write(of);
        System.out.println(name + " " + text(first));
        T back = (T) read(first);
        byte[] second = write(back);
        if (!Arrays.equals(first, second)) System.out.println("  again " + text(second));
        return back;
    }

    /** With the last place of one text changed to another one. */
    static byte[] with(byte[] bytes, String old, String made) {
        String all = new String(bytes, StandardCharsets.ISO_8859_1);
        int at = all.lastIndexOf(old);
        return (all.substring(0, at) + made + all.substring(at + old.length())).getBytes(StandardCharsets.ISO_8859_1);
    }

    static void bad(String name, byte[] bytes) {
        try {
            System.out.println(name + " " + read(bytes));
        } catch (Exception e) {
            System.out.println(name + " " + e);
        }
    }

    static void atomics() throws Exception {
        System.out.println(copy("true", new AtomicBoolean(true)) + " " + copy("false", new AtomicBoolean()));
        AtomicReferenceArray<Object> array = new AtomicReferenceArray<>(new Object[] {"a", null, 3});
        AtomicReferenceArray<Object> other = copy("array", array);
        other.set(1, "b");
        System.out.println(other + " " + array);
        bad("texts", with(write(new AtomicReferenceArray<>(new String[] {"q"})), "q", "z"));
        LongAdder adder = new LongAdder();
        adder.add(5);
        LongAdder back = copy("adder", adder);
        back.increment();
        System.out.println(back + " " + adder);
        DoubleAdder doubles = new DoubleAdder();
        doubles.add(2.5);
        System.out.println(copy("doubles", doubles));
        LongAccumulator longest = new LongAccumulator(Longest.MAX, -3);
        longest.accumulate(9);
        LongAccumulator again = copy("longest", longest);
        System.out.print(again);
        again.accumulate(4);
        again.accumulate(12);
        System.out.print(" " + again);
        again.reset();
        System.out.println(" " + again);
        DoubleAccumulator product = new DoubleAccumulator(Product.TIMES, 1.5);
        product.accumulate(3);
        DoubleAccumulator times = copy("product", product);
        System.out.print(times);
        times.accumulate(2);
        System.out.println(" " + times + " " + times.getThenReset() + " " + times);
    }

    static String unnamed(Object lock) {
        String text = lock.toString();
        return text.substring(text.indexOf('['));
    }

    static void locks() throws Exception {
        ReentrantLock lock = new ReentrantLock();
        lock.lock();
        lock.lock();
        ReentrantLock free = copy("lock", lock);
        System.out.println(free.isLocked() + " " + free.isFair() + " " + unnamed(free));
        free.lock();
        free.unlock();
        System.out.println(copy("fair", new ReentrantLock(true)).isFair());

        ReentrantReadWriteLock both = new ReentrantReadWriteLock(true);
        both.writeLock().lock();
        both.readLock().lock();
        both.readLock().lock();
        ReentrantReadWriteLock other = copy("both", both);
        System.out.println(unnamed(both) + " " + unnamed(other) + " " + other.isFair());
        other.readLock().lock();
        System.out.println(unnamed(other) + " " + unnamed(other.readLock()) + " " + unnamed(other.writeLock()) + " " + other.writeLock().tryLock());
        ReentrantReadWriteLock.WriteLock part = copy("part", new ReentrantReadWriteLock().writeLock());
        System.out.println(part.tryLock() + " " + part.getHoldCount());

        StampedLock stamped = new StampedLock();
        stamped.writeLock();
        StampedLock new_ = copy("stamped", stamped);
        System.out.println(unnamed(new_) + " " + new_.tryWriteLock());

        Semaphore permits = new Semaphore(3, true);
        permits.acquire();
        System.out.println(unnamed(copy("permits", permits)) + " " + copy("unfair", new Semaphore(-2)).isFair());

        Condition condition = copy("condition", new ReentrantLock().newCondition());
        try {
            condition.signal();
        } catch (IllegalMonitorStateException e) {
            System.out.println(e);
        }
    }

    static void copies() throws Exception {
        CopyOnWriteArrayList<String> list = copy("list", new CopyOnWriteArrayList<>(List.of("x", "y")));
        list.add("z");
        System.out.println(list);
        CopyOnWriteArraySet<String> set = copy("set", new CopyOnWriteArraySet<>(List.of("x", "y")));
        System.out.println(set.add("y") + " " + set.add("z") + " " + set);
        byte[] bytes = write(new CopyOnWriteArrayList<>(List.of("x", "y")));
        bad("negative", with(bytes, "w\4\0\0\0\2", "w\4\377\0\0\2"));
        bad("too few", with(bytes, "w\4\0\0\0\2", "w\4\0\0\0\3"));
        bad("twice", with(write(set), "t\0\1y", "t\0\1x"));
        copy("within", new CopyOnWriteArrayList<>(List.of(list, set, list)));
    }

    static void maps() throws Exception {
        ConcurrentHashMap<String, Integer> map = new ConcurrentHashMap<>();
        map.put("one", 1);
        map.put("two", 2);
        ConcurrentHashMap<String, Integer> back = copy("map", map);
        System.out.println(back + " " + back.equals(map) + " " + back.merge("one", 5, Integer::sum));
        copy("empty", new ConcurrentHashMap<>()).put("a", "b");
        // With more, Java would make trees of the buckets of the first map.
        for (int size : new int[] {1, 5, 8, 9, 11, 12, 13, 20, 24, 25, 48, 49}) {
            ConcurrentHashMap<Key, Integer> few = new ConcurrentHashMap<>();
            for (int i = 0; i < size; i++) few.put(new Key(i * 31 % 1000), i);
            ConcurrentHashMap<Integer, Integer> spread = new ConcurrentHashMap<>();
            for (int i = 0; i < size; i++) spread.put(i * 37, i);
            Map<?, ?> first = (Map<?, ?>) read(write(few));
            Map<?, ?> second = (Map<?, ?>) read(write(spread));
            System.out.println(size + " " + first.keySet() + " " + second.keySet());
            for (int i = 0; i < size; i++) if (!first.get(new Key(i * 31 % 1000)).equals(i)) System.out.println("not " + i);
        }
        ConcurrentHashMap<Key, Integer> wide = new ConcurrentHashMap<>(256);
        for (int i = 0; i < 14; i++) wide.put(new Key(i * 7), i);
        System.out.println(wide.size() + " " + ((Map<?, ?>) read(write(wide))).size());
        byte[] bytes = write(new ConcurrentHashMap<>(Map.of("a", "1", "b", "2")));
        bad("same key", with(bytes, "t\0\1b", "t\0\1a"));
        bad("no key", with(bytes, "t\0\1b", "p"));
        bad("no value", with(bytes, "t\0\0012", "p"));

        Set<String> keys = ConcurrentHashMap.newKeySet();
        keys.add("p");
        Set<String> more = copy("keys", keys);
        more.add("r");
        System.out.println(more + " " + copy("view", map.keySet()));
        System.out.println(copy("values", map.values()) + " " + copy("entries", map.entrySet()));
    }

    static void sorted() throws Exception {
        ConcurrentSkipListMap<String, Integer> map = new ConcurrentSkipListMap<>(new Backwards());
        for (String key : List.of("a", "c", "b", "d")) map.put(key, key.charAt(0) + 0);
        ConcurrentSkipListMap<String, Integer> back = copy("sorted", map);
        back.put("bb", 1);
        System.out.println(back + " " + back.firstKey() + " " + back.comparator().getClass().getName());
        ConcurrentNavigableMap<String, Integer> part = copy("part", map.headMap("a", false).tailMap("c"));
        System.out.println(part + " " + part.getClass().getName() + " " + part.descendingMap());
        try {
            part.put("z", 1);
        } catch (IllegalArgumentException e) {
            System.out.println(e);
        }
        System.out.println(copy("down", new ConcurrentSkipListMap<>(Map.of(1, "a", 2, "b", 3, "c")).descendingMap()));
        System.out.println(copy("set", new ConcurrentSkipListSet<>(List.of("b", "a"))));
        ConcurrentSkipListSet<Integer> set = new ConcurrentSkipListSet<>(List.of(3, 1, 2, 4));
        NavigableSet<Integer> head = copy("head", set.headSet(3));
        head.add(0);
        System.out.println(head + " " + head.descendingSet() + " " + copy("reverse", set.descendingSet()));
        byte[] bytes = write(new ConcurrentSkipListMap<>(Map.of("a", "1", "b", "2")));
        bad("order", with(bytes, "t\0\1b", "t\0\1Z"));
        bad("no key", with(bytes, "t\0\1b", "p"));
        bad("no value", with(bytes, "t\0\0012", "p"));
        for (Object view : new Object[] {map.firstEntry(), new CopyOnWriteArrayList<>(List.of(1)).iterator()}) {
            try {
                System.out.println(read(write(view)));
            } catch (NotSerializableException e) {
                System.out.println("not serializable");
            }
        }
    }

    static void queue(String name, Queue<String> queue) throws Exception {
        queue.addAll(List.of("b", "a", "c"));
        Queue<String> back = copy(name, queue);
        System.out.print(back + " " + back.offer("d") + " " + back.poll() + " " + back);
        if (back instanceof BlockingQueue) System.out.print(" " + ((BlockingQueue<String>) back).remainingCapacity());
        System.out.println();
    }

    static void queues() throws Exception {
        queue("linked", new ConcurrentLinkedQueue<>());
        queue("deque", new ConcurrentLinkedDeque<>());
        queue("transfer", new LinkedTransferQueue<>());
        queue("blocking", new LinkedBlockingQueue<>());
        queue("small", new LinkedBlockingQueue<>(3));
        queue("both ends", new LinkedBlockingDeque<>(5));
        queue("priority", new PriorityBlockingQueue<>());
        PriorityBlockingQueue<Key> many = new PriorityBlockingQueue<>(5, Comparator.reverseOrder());
        for (int i = 0; i < 9; i++) many.add(new Key(i * 5 % 9));
        System.out.println(many + " " + copy("many", many));
        LinkedBlockingQueue<String> full = new LinkedBlockingQueue<>(3);
        full.addAll(List.of("x", "y", "z"));
        bad("too many", with(write(full), "xp\0\0\0\3sr", "xp\0\0\0\2sr"));
        LinkedBlockingDeque<String> ends = new LinkedBlockingDeque<>(3);
        ends.addAll(List.of("x", "y", "z"));
        bad("too many", with(write(ends), "xp\0\0\0\3sr", "xp\0\0\0\1sr"));
        for (boolean fair : new boolean[] {false, true}) {
            SynchronousQueue<String> now = copy("now", new SynchronousQueue<>(fair));
            Thread taker = new Thread(() -> {
                try {
                    System.out.println("took " + now.take());
                } catch (InterruptedException e) {
                    System.out.println(e);
                }
            });
            taker.start();
            now.put("it");
            taker.join();
        }
    }

    static void others() throws Exception {
        byte[] random = write(ThreadLocalRandom.current());
        System.out.println(text(Arrays.copyOf(random, random.length - 9)) + " " + (read(random) == ThreadLocalRandom.current()));
        System.out.println(copy("unit", TimeUnit.DAYS) == TimeUnit.DAYS);
    }

    public static void main(String[] args) throws Exception {
        atomics();
        locks();
        copies();
        maps();
        sorted();
        queues();
        others();
    }
}
