package com.example;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

public class Main {
    interface Act {
        Object run() throws Exception;
    }
    static String s(Object o) { return String.valueOf(o).replaceAll("@[0-9a-f]+", "@"); }
    static void say(String n, Act a) {
        try {
            System.out.println(n + " " + s(a.run()));
        } catch (Throwable e) {
            System.out.println(n + " " + s(e) + " / " + s(e.getCause()));
        }
    }
    static class End extends Phaser {
        End(int n) { super(n); }
        protected boolean onAdvance(int p, int r) {
            System.out.println("advance " + p + " " + r);
            return p >= 2 || r == 0;
        }
    }
    static TimerTask t(String n, StringBuffer b) {
        return new TimerTask() { public void run() { b.append(n); } };
    }
    static class Own {
        Timer timer = new Timer(true);
        int left = 3;
        CountDownLatch end = new CountDownLatch(1);
        void go() {
            timer.schedule(new TimerTask() {
                public void run() { if (--left == 0) { timer.cancel(); end.countDown(); } }
            }, 1, 1);
        }
    }
    public static void main(String[] a) throws Exception {
        AtomicIntegerArray ia = new AtomicIntegerArray(new int[] {1, 2, 3});
        say("ia", () -> ia.getAndAdd(0, 5) + " " + ia.incrementAndGet(1) + ia.updateAndGet(2, x -> x * 9) + ia.compareAndSet(0, 6, 7) + ia.compareAndExchange(0, 1, 2) + ia.accumulateAndGet(1, 4, Math::max) + ia + ia.length() + new AtomicIntegerArray(0));
        say("oob", () -> ia.get(3));
        say("oob2", () -> { ia.set(-1, 2); return 0; });
        say("oob3", () -> ia.getAndIncrement(9));
        say("neg", () -> new AtomicLongArray(-1));
        say("null", () -> new AtomicIntegerArray(null));
        AtomicLongArray la = new AtomicLongArray(2);
        say("la", () -> la.addAndGet(1, 1L << 40) + " " + la.getAndSet(1, 3) + la + la.getAndDecrement(0) + la.get(0));
        AtomicReferenceArray<String> ra = new AtomicReferenceArray<>(new String[] {"a", null});
        say("ra", () -> ra.getAndUpdate(0, x -> x + "b") + ra + ra.accumulateAndGet(0, "c", String::concat) + ra.compareAndSet(1, null, "z") + ra.getAndSet(1, "y") + ra.length());
        say("oob4", () -> ra.get(2));
        AtomicMarkableReference<String> m = new AtomicMarkableReference<>("x", false);
        boolean[] h = new boolean[1];
        say("m", () -> m.compareAndSet("x", "y", false, true) + m.get(h) + h[0] + m.attemptMark("q", false) + m.isMarked() + m.getReference());
        AtomicStampedReference<String> st = new AtomicStampedReference<>("x", 1);
        int[] g = new int[1];
        say("s", () -> st.compareAndSet("x", "y", 2, 3) + st.get(g) + g[0] + st.attemptStamp("x", 9) + st.getStamp());
        LongAdder l = new LongAdder();
        DoubleAdder d = new DoubleAdder();
        LongAccumulator lm = new LongAccumulator(Long::max, Long.MIN_VALUE);
        DoubleAccumulator dm = new DoubleAccumulator((x, y) -> x * y, 1);
        Thread[] ts = new Thread[4];
        for (int i = 0; i < 4; i++) {
            int k = i;
            ts[i] = new Thread(() -> {
                for (int j = 0; j < 5000; j++) { l.increment(); d.add(0.5); lm.accumulate(k * j); }
                dm.accumulate(k + 1);
            });
            ts[i].start();
        }
        for (Thread t : ts) t.join();
        System.out.println(l + " " + d + " " + lm + " " + dm + " " + l.sumThenReset() + l.intValue() + d.floatValue() + dm.getThenReset() + dm.get() + lm.longValue());
        say("rnd", () -> {
            ThreadLocalRandom r = ThreadLocalRandom.current();
            for (int i = 0; i < 1000; i++) {
                int x = r.nextInt(5, 9);
                if (x < 5 || x > 8 || r.nextInt(3) > 2 || r.nextDouble(2.0) >= 2) throw new Error();
            }
            return r.ints(5, 0, 3).allMatch(x -> x < 3) + "" + r.doubles(3).count();
        });
        say("rnd0", () -> ThreadLocalRandom.current().nextInt(0));
        say("rnd1", () -> ThreadLocalRandom.current().nextInt(3, 3));
        say("rnd2", () -> { ThreadLocalRandom.current().setSeed(1); return 0; });
        say("rnd3", () -> ThreadLocalRandom.current().nextLong(-1));
        say("rnd4", () -> ThreadLocalRandom.current().nextDouble(Double.NaN));
        say("rnd5", () -> ThreadLocalRandom.current().nextFloat(-1f));
        Exchanger<String> ex = new Exchanger<>();
        String[] got = new String[1];
        Thread et = new Thread(() -> {
            try {
                got[0] = ex.exchange("from thread");
            } catch (InterruptedException e) { }
        });
        et.start();
        System.out.println("main " + ex.exchange("from main"));
        et.join();
        System.out.println("got " + got[0]);
        say("ext", () -> ex.exchange("q", 2, TimeUnit.MILLISECONDS));
        Thread.currentThread().interrupt();
        say("exi", () -> ex.exchange("q"));
        End p = new End(3);
        StringBuffer log = new StringBuffer();
        Thread[] ps = new Thread[2];
        for (int i = 0; i < 2; i++) {
            ps[i] = new Thread(() -> {
                for (int k = 0; k < 2; k++) log.append(p.arriveAndAwaitAdvance());
                p.arriveAndAwaitAdvance();
            });
            ps[i].start();
        }
        for (int i = 0; i < 2; i++) System.out.println("at " + p.arriveAndAwaitAdvance());
        p.arriveAndAwaitAdvance();
        System.out.println(p.arriveAndAwaitAdvance());
        for (Thread t : ps) t.join();
        System.out.println(log.length() + s(p) + p.register() + p.arrive());
        say("ph", () -> new Phaser(70000));
        say("ph1", () -> new Phaser().arrive());
        say("ph2", () -> { Phaser q = new Phaser(65535); return q.register(); });
        say("ph3", () -> {
            Phaser q = new Phaser(1);
            return q.arrive() + " " + q.arrive() + q.getPhase() + q.arriveAndDeregister() + q.isTerminated() + q.getPhase() + s(q) + q.awaitAdvance(3) + q.awaitAdvance(-5);
        });
        say("ph4", () -> new Phaser(1).awaitAdvanceInterruptibly(0, 1, TimeUnit.MILLISECONDS));
        say("ph5", () -> {
            Phaser q = new Phaser(2);
            q.bulkRegister(3);
            q.arrive();
            q.forceTermination();
            return s(q) + q.getArrivedParties() + q.getUnarrivedParties() + q.arrive();
        });
        say("ph6", () -> new Phaser(1).bulkRegister(-1));
        say("tier", () -> {
            Phaser r = new Phaser() { protected boolean onAdvance(int x, int y) { return false; } };
            Phaser x = new Phaser(r, 2), y = new Phaser(r);
            String o = s(r) + s(x) + s(y);
            y.register();
            o += y.arrive() + "" + x.arrive() + x.arrive() + s(r) + s(x) + s(y);
            x.arriveAndDeregister();
            x.arriveAndDeregister();
            y.arriveAndAwaitAdvance();
            return o + s(r) + s(x) + s(y) + (x.getRoot() == r) + (x.getParent() == r);
        });
        StringBuffer b = new StringBuffer();
        Timer tm = new Timer("tm");
        TimerTask c = t("c", b);
        tm.schedule(c, 300);
        tm.schedule(t("a", b), 100);
        tm.schedule(t("b", b), 200);
        TimerTask z = t("z", b);
        tm.schedule(z, 500000);
        System.out.println(z.cancel() + " " + z.cancel() + tm.purge());
        CountDownLatch n = new CountDownLatch(4);
        TimerTask r = new TimerTask() {
            public void run() {
                n.countDown();
                if (n.getCount() == 0) System.out.println(cancel());
            }
        };
        tm.scheduleAtFixedRate(r, 0, 3);
        n.await();
        while (b.length() < 3) Thread.sleep(1);
        System.out.println(b + " " + c.cancel());
        say("t1", () -> { tm.schedule(c, 1); return 0; });
        say("t2", () -> { tm.schedule(t("", b), -1); return 0; });
        say("t3", () -> { tm.schedule(t("", b), 1, 0); return 0; });
        CountDownLatch dated = new CountDownLatch(5);
        long then = System.currentTimeMillis() + 20;
        TimerTask once = new TimerTask() {
            public void run() { if (System.currentTimeMillis() >= then && scheduledExecutionTime() == then) dated.countDown(); }
        };
        TimerTask often = new TimerTask() {
            public void run() { dated.countDown(); if (dated.getCount() < 3) cancel(); }
        };
        TimerTask fixed = new TimerTask() {
            int left = 2;
            public void run() { dated.countDown(); if (--left == 0) cancel(); }
        };
        tm.schedule(once, new Date(then));
        tm.schedule(often, new Date(0), 2);
        tm.scheduleAtFixedRate(fixed, new Date(then), 2);
        dated.await();
        say("d1", () -> { tm.schedule(once, new Date(then)); return 0; });
        say("d2", () -> { tm.schedule(t("", b), new Date(-1)); return 0; });
        say("d3", () -> { tm.schedule(t("", b), (Date) null, 0); return 0; });
        say("d4", () -> { tm.scheduleAtFixedRate(t("", b), new Date(), -1); return 0; });
        tm.cancel();
        say("t4", () -> { tm.schedule(t("", b), 1); return 0; });
        say("t5", () -> { tm.schedule(null, 1); return 0; });
        Own o = new Own();
        o.go();
        o.end.await();
        System.out.println("own " + o.left);
        Timer bad = new Timer("bad");
        bad.schedule(new TimerTask() {
            public void run() { throw new IllegalStateException("in task"); }
        }, 1);
        say("bad", () -> { while (true) { bad.schedule(t("", b), 1000000); Thread.sleep(1); } });
    }
}
