package com.example;

import java.util.*;

public class Main {
    static class Later extends Thread {
        Later(String n) { super(n); }
        public void run() {
            System.out.println("run " + getName() + " " + currentThread().getName() + " " + (this == currentThread()));
        }
    }
    static void p(Object o) { System.out.println(o); }
    static class Bad {
        static { if (true) throw new RuntimeException("init"); }
        static int x;
        static void use() {}
    }
    static synchronized int rec(int n) { return n == 0 ? 0 : 1 + rec(n - 1); }
    static void deep(int n) { deep(n + 1); }
    public static void main(String[] a) throws Exception {
        Thread m = Thread.currentThread();
        p(m.getId() + " " + m.getName() + " " + m.getPriority() + " " + m.isDaemon() + " " + m.getThreadGroup() + " " + m.getState() + " " + m.isAlive() + " " + m.getThreadGroup().getParent() + " " + m.getThreadGroup().getParent().getParent());
        Later l = new Later("L");
        l.start();
        l.join();
        l.run();
        p(l.getThreadGroup() + " " + l.isAlive());
        p(new Thread().getName() + " " + new Thread(() -> {}).getName() + " " + new Thread((Runnable) null, "q").getName());
        ThreadGroup g = new ThreadGroup("g");
        g.setMaxPriority(3);
        Thread t = new Thread(g, () -> p(Thread.currentThread() + " " + Thread.activeCount()), "tg");
        p(t + " " + t.getPriority());
        t.setPriority(9);
        p(t.getPriority());
        t.start();
        t.join();
        p(t + " " + g);
        try { t.setPriority(11); } catch (IllegalArgumentException e) { p(e); }
        try { new Thread((String) null); } catch (NullPointerException e) { p(e); }
        try { t.setName(null); } catch (NullPointerException e) { p(e); }
        try { Thread.sleep(-1); } catch (IllegalArgumentException e) { p(e); }
        try { Thread.sleep(1, 1000000); } catch (IllegalArgumentException e) { p(e); }
        try { m.join(-1); } catch (IllegalArgumentException e) { p(e); }
        try { Thread.holdsLock(null); } catch (NullPointerException e) { p(e); }
        m.interrupt();
        p(m.isInterrupted());
        try { Thread.sleep(1); } catch (InterruptedException e) { p(e + " " + m.isInterrupted()); }
        m.interrupt();
        try { Thread.sleep(0); } catch (InterruptedException e) { p(e); }
        m.interrupt();
        Object o = new Object();
        synchronized (o) { try { o.wait(); } catch (InterruptedException e) { p(e); } }
        m.interrupt();
        try { new Thread().join(); p("no"); } catch (InterruptedException e) { p(e); }
        p(Thread.interrupted() + " " + Thread.interrupted());
        synchronized (o) {
            long at = System.nanoTime();
            o.wait(30);
            long d = (System.nanoTime() - at) / 1000000;
            p(d >= 30);
            o.wait(0, 5);
            p(Thread.holdsLock(o));
            synchronized (o) { o.wait(1); p(Thread.holdsLock(o)); }
            p(Thread.holdsLock(o));
        }
        p(Thread.holdsLock(o));
        Thread x = new Thread(() -> {
            synchronized (o) {
                try {
                    o.wait();
                } catch (InterruptedException e) {
                    p(e + " holds " + Thread.holdsLock(o));
                }
            }
        }, "x");
        x.start();
        while (x.getState() != Thread.State.WAITING) Thread.sleep(1);
        synchronized (o) { x.interrupt(); Thread.sleep(20); p(x.getState()); }
        x.join();
        Thread w = new Thread(() -> { synchronized (o) { p("in"); } }, "w");
        synchronized (o) {
            w.start();
            while (w.getState() != Thread.State.BLOCKED) Thread.sleep(1);
            p(w.getState());
        }
        w.join();
        Thread.UncaughtExceptionHandler h = (th, e) -> p("handler " + th.getName() + " " + e + " " + th.isAlive());
        Thread u = new Thread(() -> { throw new Error("E"); }, "u");
        p(u.getUncaughtExceptionHandler());
        u.setUncaughtExceptionHandler(h);
        p(u.getUncaughtExceptionHandler() == h);
        u.start();
        u.join();
        p(u.getUncaughtExceptionHandler());
        Thread.setDefaultUncaughtExceptionHandler((th, e) -> p("default " + th.getName() + " " + e));
        u = new Thread(() -> { throw new Error("D"); }, "ud");
        u.start();
        u.join();
        Thread.setDefaultUncaughtExceptionHandler((th, e) -> {
            throw new IllegalStateException();
        });
        u = new Thread(() -> { throw new Error("D"); }, "ue");
        u.start();
        u.join();
        Thread.setDefaultUncaughtExceptionHandler(null);
        Runnable bad = () -> {
            try { Bad.use(); } catch (Throwable e) { p(e + " | " + e.getCause()); }
        };
        Thread b = new Thread(bad, "b1");
        b.start();
        b.join();
        b = new Thread(bad, "b2");
        b.start();
        b.join();
        p(rec(5000));
        Thread dd = new Thread(() -> {
            try { deep(0); } catch (StackOverflowError e) { p("so"); }
        });
        dd.start();
        dd.join();
        Thread big = new Thread(null, () -> {
            try { deep(0); } catch (StackOverflowError e) { p("so2"); }
        }, "big", 1 << 20);
        big.start();
        big.join();
        StackTraceElement[] st = m.getStackTrace();
        p(st[0] + " " + st[1] + " " + st.length);
        Thread sl = new Thread(() -> {
            try { Thread.sleep(10000); } catch (InterruptedException e) {}
        }, "sl");
        sl.start();
        while (sl.getState() != Thread.State.TIMED_WAITING) Thread.sleep(1);
        boolean f = false;
        for (StackTraceElement e : sl.getStackTrace()) if (e.getClassName().equals("Main")) {
            p(e);
            f = true;
        }
        p(f + " " + Thread.getAllStackTraces().containsKey(sl));
        Thread[] list = new Thread[10];
        int n = Thread.enumerate(list);
        for (int i = 0; i < n; i++) p(list[i]);
        sl.interrupt();
        sl.join();
        p(sl.getStackTrace().length);
        g = new ThreadGroup("gi");
        for (int i = 0; i < 3; i++) {
            Thread q = new Thread(g, () -> {
                try {
                    Thread.sleep(10000);
                } catch (InterruptedException e) {
                    synchronized (o) { p("int"); }
                }
            });
            q.start();
        }
        p(g.activeCount());
        g.interrupt();
        while (g.activeCount() > 0) Thread.sleep(1);
        p(Arrays.toString(Thread.State.values()) + Thread.MIN_PRIORITY);
        Thread dm = new Thread(() -> { Thread in = new Thread(); p(in.isDaemon()); });
        dm.setDaemon(true);
        dm.start();
        dm.join();
        try { m.setDaemon(true); } catch (IllegalThreadStateException e) { p(e); }
        Runtime r = Runtime.getRuntime();
        Thread hk = new Thread(() -> {
            try { r.addShutdownHook(new Thread()); } catch (IllegalStateException e) { p(e); }
            p("hook");
        });
        r.addShutdownHook(hk);
        try { r.addShutdownHook(hk); } catch (IllegalArgumentException e) { p(e); }
        try { r.addShutdownHook(m); } catch (IllegalArgumentException e) { p(e); }
        Thread rm = new Thread();
        r.addShutdownHook(rm);
        p(r.removeShutdownHook(rm) + " " + r.removeShutdownHook(rm));
        new Thread(() -> {
            try { m.join(); } catch (InterruptedException e) {}
            System.exit(3);
        }).start();
        throw new Exception("end");
    }
}
