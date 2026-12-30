package com.example;

import java.util.*;

public class Main {
    static int counter;
    static final Object lock = new Object();
    static synchronized void inc() { counter++; }
    int mine;
    synchronized void add(int n) { mine += n; if (n < 0) throw new IllegalStateException("neg"); }
    static class Box {
        String v;
        synchronized void put(String s) throws InterruptedException {
            while (v != null) wait();
            v = s;
            notifyAll();
        }
        synchronized String take() throws InterruptedException {
            while (v == null) wait();
            String s = v;
            v = null;
            notifyAll();
            return s;
        }
    }
    static class Holder {
        static final String X;
        static {
            System.out.println("init in " + Thread.currentThread().getName());
            try { Thread.sleep(50); } catch (InterruptedException e) {}
            X = "x!";
        }
    }
    public static void main(String[] a) throws Exception {
        System.out.println(Thread.currentThread());
        Thread[] all = new Thread[4];
        for (int i = 0; i < 4; i++) {
            all[i] = new Thread(() -> { for (int k = 0; k < 200000; k++) inc(); });
            all[i].start();
        }
        for (Thread t : all) t.join();
        System.out.println(counter + " " + all[0].getName() + " " + all[0].getState() + " " + all[0]);
        Main it = new Main();
        Thread t1 = new Thread(() -> { for (int i = 0; i < 1000; i++) it.add(2); }, "adder");
        System.out.println(t1.getState() + " " + t1.isAlive() + " " + t1);
        t1.start();
        t1.join();
        System.out.println(it.mine);
        try {
            it.add(-1);
        } catch (IllegalStateException e) {
            System.out.println(e.getMessage() + Thread.holdsLock(it));
        }
        Box box = new Box();
        StringBuilder got = new StringBuilder();
        Thread c = new Thread(() -> {
            try {
                for (int i = 0; i < 100; i++) got.append(box.take()).append(',');
            } catch (InterruptedException e) {}
        });
        c.start();
        for (int i = 0; i < 100; i++) box.put("" + i);
        c.join();
        System.out.println(got);
        Thread s = new Thread(() -> {
            try {
                Thread.sleep(100000);
            } catch (InterruptedException e) {
                System.out.println(e + " " + Thread.currentThread().isInterrupted());
            }
        }, "sleeper");
        s.start();
        while (s.getState() != Thread.State.TIMED_WAITING) Thread.sleep(1);
        System.out.println(s.getState());
        s.interrupt();
        s.join();
        Runnable r = () -> { String x = Holder.X; synchronized (lock) { System.out.println(x); } };
        Thread h1 = new Thread(r, "h"), h2 = new Thread(r, "h");
        h1.start();
        h2.start();
        h1.join();
        h2.join();
        Thread bad = new Thread(() -> { throw new RuntimeException("oops"); }, "bad");
        bad.start();
        bad.join();
        try { bad.start(); } catch (IllegalThreadStateException e) { System.out.println(e); }
        try { lock.notify(); } catch (IllegalMonitorStateException e) { System.out.println(e); }
        try { lock.wait(); } catch (IllegalMonitorStateException e) { System.out.println(e); }
        try { lock.wait(-1); } catch (IllegalArgumentException e) { System.out.println(e); }
        ThreadLocal<Integer> tl = ThreadLocal.withInitial(() -> 7);
        tl.set(8);
        InheritableThreadLocal<String> il = new InheritableThreadLocal<>();
        il.set("p");
        Thread l = new Thread(() -> System.out.println(tl.get() + il.get()));
        l.start();
        l.join();
        System.out.println(tl.get());
        Thread d = new Thread(() -> { while (true) Thread.yield(); });
        d.setDaemon(true);
        d.start();
        Thread later = new Thread(() -> {
            try { Thread.sleep(50); } catch (InterruptedException e) {}
            System.out.println("later");
        });
        later.start();
        Runtime.getRuntime().addShutdownHook(new Thread(() -> System.out.println("hook")));
        System.out.println("main done");
    }
}
