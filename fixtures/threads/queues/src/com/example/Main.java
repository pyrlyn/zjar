package com.example;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

public class Main {
    static void all(int n, java.util.function.IntConsumer r) throws Exception {
        Thread[] t = new Thread[n];
        for (int i = 0; i < n; i++) {
            int k = i;
            t[i] = new Thread(() -> r.accept(k), "w" + i);
            t[i].start();
        }
        for (Thread x : t) x.join();
    }
    interface Act {
        Object run() throws Exception;
    }
    static void say(String n, Act a) {
        try {
            System.out.println(n + " " + a.run());
        } catch (Throwable e) {
            System.out.println(n + " " + e);
        }
    }
    static void basics(String n, Queue<Integer> q) {
        System.out.println("== " + n);
        say("offer", () -> q.offer(1) + " " + q.offer(2) + " " + q.offer(3) + " " + q.offer(4) + " " + q);
        say("add", () -> {
            q.clear();
            q.add(5);
            q.add(3);
            q.add(5);
            q.add(7);
            return q + " " + q.size() + q.isEmpty() + q.peek() + q.element();
        });
        say("add5", () -> q.add(9));
        say("null", () -> q.offer(null));
        say("cnull", () -> q.contains(null));
        say("rnull", () -> q.remove(null));
        say("addAll null", () -> q.addAll(null));
        say("self", () -> q.addAll(q));
        say("contains", () -> q.contains(5) + " " + q.contains(8) + " " + q.remove(5) + " " + q.remove(8) + " " + q);
        say("iter", () -> {
            StringBuilder b = new StringBuilder();
            Iterator<Integer> it = q.iterator();
            while (it.hasNext()) {
                int x = it.next();
                b.append(x).append(',');
                if (x == 5) {
                    it.remove();
                    try { it.remove(); } catch (IllegalStateException e) { b.append(e); }
                }
            }
            try { it.next(); } catch (NoSuchElementException e) { b.append(e); }
            return b + " " + q;
        });
        say("weak", () -> {
            q.clear();
            q.add(1);
            q.add(2);
            q.add(3);
            Iterator<Integer> it = q.iterator();
            q.poll();
            q.add(4);
            q.remove(3);
            StringBuilder b = new StringBuilder();
            while (it.hasNext()) b.append(it.next());
            return b + " " + q;
        });
        say("array", () -> Arrays.toString(q.toArray()) + Arrays.toString(q.toArray(new Integer[0])) + Arrays.toString(q.toArray(new Integer[]{8, 8, 8, 8, 8})) + q.toArray(new Number[1]).getClass());
        say("removeIf", () -> {
            q.clear();
            for (int i = 0; i < 4; i++) q.offer(i);
            return q.removeIf(x -> x % 2 == 0) + " " + q + q.removeIf(x -> x > 9) + q.retainAll(List.of(3)) + q + q.removeAll(List.of(3)) + q;
        });
        say("stream", () -> {
            q.clear();
            q.addAll(List.of(3, 1, 2));
            StringBuilder b = new StringBuilder();
            q.forEach(b::append);
            return b + " " + q.stream().map(x -> x * 2).toList() + q.spliterator().characteristics() + " " + q.containsAll(List.of(1, 2)) + q.equals(q);
        });
        say("poll", () -> q.poll() + " " + q.remove() + " " + q.poll() + " " + q.poll() + " " + q.peek());
        say("remove", () -> q.remove());
        say("element", () -> q.element());
        if (q instanceof BlockingQueue) {
            BlockingQueue<Integer> b = (BlockingQueue<Integer>) q;
            say("block", () -> {
                b.put(1);
                b.put(2);
                List<Integer> to = new ArrayList<>();
                String s = b.remainingCapacity() + " " + b.offer(3, 1, TimeUnit.MILLISECONDS) + b.drainTo(to, 2) + to + b.drainTo(to) + to + b.poll(1, TimeUnit.MILLISECONDS);
                return s + b.drainTo(to, 0);
            });
            say("self", () -> b.drainTo(b));
            say("dnull", () -> b.drainTo(null));
            say("int", () -> { Thread.currentThread().interrupt(); return b.take(); });
            say("flag", () -> Thread.interrupted());
        }
        if (q instanceof Deque) {
            Deque<Integer> d = (Deque<Integer>) q;
            say("deque", () -> {
                d.clear();
                d.addFirst(1);
                d.addLast(2);
                d.push(0);
                d.offerFirst(-1);
                String s = d + " " + d.getFirst() + d.getLast() + d.peekFirst() + d.peekLast() + d.pop();
                d.offerLast(0);
                Iterator<Integer> it = d.descendingIterator();
                StringBuilder b = new StringBuilder();
                while (it.hasNext()) b.append(it.next());
                return s + b + d.removeLastOccurrence(0) + d + d.removeFirstOccurrence(0) + d.pollLast() + d.pollFirst() + d.pollLast() + d;
            });
            say("rl", () -> d.removeLast());
            say("gf", () -> d.getFirst());
            say("full", () -> { for (int i = 0; i < 5; i++) d.addLast(i); return d; });
            d.clear();
        }
        q.clear();
    }
    static void pass(String n, BlockingQueue<Integer> q) throws Exception {
        AtomicLong s = new AtomicLong();
        all(8, k -> {
            try {
                for (int i = 0; i < 1500; i++) if (k % 2 == 0) q.put(i);
                else s.addAndGet(q.take());
            } catch (InterruptedException e) {
                System.out.println(e);
            }
        });
        System.out.println(n + " passed " + s + " " + q.size() + q);
    }
    static class D implements Delayed {
        final long at;
        final int n;
        D(int n, long ms) { this.n = n; at = System.nanoTime() + ms * 1000000; }
        public long getDelay(TimeUnit u) {
            return u.convert(at - System.nanoTime(), TimeUnit.NANOSECONDS);
        }
        public int compareTo(Delayed o) { return Long.compare(at, ((D) o).at); }
        public String toString() { return "D" + n; }
    }
    static void lists() {
        CopyOnWriteArrayList<Integer> l = new CopyOnWriteArrayList<>(List.of(4, 2, 9, 2));
        say("cow", () -> l + " " + l.indexOf(2) + l.lastIndexOf(2) + l.indexOf(2, 2) + l.lastIndexOf(2, 2) + l.contains(null) + l.hashCode() + l.equals(List.of(4, 2, 9, 2)) + l.equals(List.of(4)) + l.addIfAbsent(9) + l.addIfAbsent(7) + l.addAllAbsent(List.of(1, 1, 2, 3)) + l);
        say("iter", () -> {
            StringBuilder b = new StringBuilder();
            for (int x : l) { b.append(x); l.add(0); }
            l.removeIf(x -> x == 0);
            return b + " " + l;
        });
        say("it.remove", () -> {
            Iterator<Integer> it = l.iterator();
            it.next();
            it.remove();
            return 0;
        });
        say("get", () -> l.get(20));
        say("add", () -> { l.add(20, 1); return 0; });
        say("set", () -> l.set(0, 40) + " " + l.remove(1) + l.remove((Integer) 9) + l);
        say("remove", () -> l.remove(-1));
        say("li", () -> l.listIterator(9));
        say("sort", () -> {
            l.sort(null);
            l.replaceAll(x -> x + 1);
            ListIterator<Integer> it = l.listIterator(l.size());
            StringBuilder b = new StringBuilder();
            while (it.hasPrevious()) b.append(it.previousIndex()).append(it.previous()).append(' ');
            return b + "" + l.addAll(1, List.of(8, 8)) + l;
        });
        say("sub", () -> {
            List<Integer> s = l.subList(1, 4);
            String t = s + " " + s.size() + s.indexOf(8) + s.contains(41);
            s.add(5);
            s.remove(0);
            s.set(0, 6);
            s.sort(null);
            s.replaceAll(x -> -x);
            t += s + "" + l;
            s.clear();
            t += s + "" + l;
            l.add(1);
            return t;
        });
        say("cme", () -> { List<Integer> s = l.subList(0, 1); l.add(4); return s.size(); });
        say("range", () -> l.subList(2, 1));
        say("clone", () -> l.clone() + "" + Arrays.toString(l.toArray(new Integer[1])) + l.stream().mapToInt(x -> x).sum() + l.retainAll(List.of(1)) + l + l.removeAll(List.of(1)) + l + new CopyOnWriteArrayList<>(new String[]{"a"}));
        CopyOnWriteArraySet<String> s = new CopyOnWriteArraySet<>(List.of("b", "a", "b"));
        say("cows", () -> s + " " + s.add("a") + s.add("c") + s.addAll(List.of("c", "d")) + s + s.equals(Set.of("a", "b", "c", "d")) + s.remove("a") + s.removeIf(x -> x.equals("b")) + s + s.hashCode() + s.containsAll(List.of("c")));
    }
    public static void main(String[] a) throws Exception {
        basics("abq", new ArrayBlockingQueue<>(4));
        basics("lbq", new LinkedBlockingQueue<>(4));
        basics("lbq", new LinkedBlockingQueue<>());
        basics("lbd", new LinkedBlockingDeque<>(4));
        basics("clq", new ConcurrentLinkedQueue<>());
        basics("cld", new ConcurrentLinkedDeque<>());
        basics("pbq", new PriorityBlockingQueue<>());
        basics("ltq", new LinkedTransferQueue<>());
        SynchronousQueue<Integer> sq = new SynchronousQueue<>();
        say("sq", () -> sq.offer(1) + " " + sq.poll() + sq.offer(1, 1, TimeUnit.MILLISECONDS) + sq.poll(1, TimeUnit.MILLISECONDS) + sq + sq.size() + sq.isEmpty() + sq.iterator().hasNext() + sq.remainingCapacity());
        pass("abq", new ArrayBlockingQueue<>(3));
        pass("fair", new ArrayBlockingQueue<>(1, true));
        pass("lbq", new LinkedBlockingQueue<>());
        pass("lbd", new LinkedBlockingDeque<>(2));
        pass("sq", sq);
        pass("sq fair", new SynchronousQueue<>(true));
        pass("pbq", new PriorityBlockingQueue<>());
        pass("ltq", new LinkedTransferQueue<>());
        for (boolean fair : new boolean[]{true, false}) {
            SynchronousQueue<Integer> q = new SynchronousQueue<>(fair);
            Thread[] ts = new Thread[3];
            for (int i = 0; i < 3; i++) {
                int k = i;
                ts[i] = new Thread(() -> { try { q.put(k); } catch (InterruptedException e) { } });
                ts[i].start();
                while (ts[i].getState() != Thread.State.WAITING) Thread.yield();
            }
            System.out.println(fair + " " + q.take() + q.take() + q.poll());
        }
        LinkedTransferQueue<Integer> lt = new LinkedTransferQueue<>();
        Thread tr = new Thread(() -> {
            try {
                lt.transfer(5);
                lt.transfer(6);
                System.out.println("removed");
            } catch (InterruptedException e) { }
        });
        tr.start();
        while (lt.isEmpty()) Thread.yield();
        System.out.println(lt + " " + lt.hasWaitingConsumer() + lt.tryTransfer(7) + lt.tryTransfer(8, 1, TimeUnit.MILLISECONDS) + lt + lt.take());
        while (lt.isEmpty()) Thread.yield();
        lt.remove(6);
        tr.join();
        Thread tk = new Thread(() -> { try { lt.take(); } catch (InterruptedException e) { } });
        tk.start();
        while (!lt.hasWaitingConsumer()) Thread.yield();
        System.out.println(lt.getWaitingConsumerCount() + " " + lt.tryTransfer(1));
        tk.join();
        DelayQueue<D> dq = new DelayQueue<>(List.of(new D(3, 7200000), new D(1, 3600000)));
        System.out.println(dq.poll() + " " + dq.peek() + dq.size() + dq.poll(1, TimeUnit.MILLISECONDS));
        dq.add(new D(4, 15));
        System.out.println(dq.take() + " " + dq.size());
        Thread first = Thread.currentThread();
        Thread late = new Thread(() -> {
            while (first.getState() != Thread.State.TIMED_WAITING) Thread.yield();
            dq.add(new D(2, 5));
        });
        late.start();
        D due = dq.take();
        System.out.println(due + " " + (due.getDelay(TimeUnit.NANOSECONDS) <= 0));
        System.out.println(dq);
        LinkedBlockingQueue<Integer> iq = new LinkedBlockingQueue<>();
        Thread w = new Thread(() -> {
            try {
                iq.take();
            } catch (InterruptedException e) {
                System.out.println(e + "" + Thread.currentThread().isInterrupted());
            }
        });
        w.start();
        while (w.getState() != Thread.State.WAITING) Thread.yield();
        w.interrupt();
        w.join();
        iq.add(1);
        System.out.println(iq);
        lists();
        ConcurrentLinkedQueue<Integer> cq = new ConcurrentLinkedQueue<>();
        CopyOnWriteArrayList<Integer> cl = new CopyOnWriteArrayList<>();
        AtomicInteger got = new AtomicInteger();
        all(6, k -> {
            for (int i = 0; i < 300; i++) {
                cq.add(i);
                cl.add(i);
                if (i % 3 == 0 && cq.poll() != null) got.incrementAndGet();
                if (i % 2 == 0) cl.remove((Integer) i);
            }
        });
        System.out.println(cq.size() + got.get() + " " + cl.size());
    }
}
