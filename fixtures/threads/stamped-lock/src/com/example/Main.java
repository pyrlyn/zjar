package com.example;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Flow;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.StampedLock;

public class Main {
    interface Act { Object run() throws Exception; }
    static String s(Object o) { return String.valueOf(o).replaceAll("@[0-9a-f]+", "@"); }
    static void say(String n, Act a) {
        try { System.out.println(n + " " + s(a.run())); } catch (Throwable e) { System.out.println(n + " " + e); }
    }
    static Thread start(Act a) {
        Thread t = new Thread(() -> say("thread", a));
        t.start();
        return t;
    }
    static void waits(Thread t) { while (t.getState() != Thread.State.WAITING) Thread.yield(); }

    /** The example of the documentation: a point that is read without a lock if nobody writes. */
    static class Point {
        final StampedLock lock = new StampedLock();
        long x, y;
        int again;
        void move(long by) {
            long stamp = lock.writeLock();
            try {
                x += by;
                Thread.yield();
                y -= by;
            } finally {
                lock.unlockWrite(stamp);
            }
        }
        long sum() {
            long stamp = lock.tryOptimisticRead();
            long a = x, b = y;
            if (!lock.validate(stamp)) {
                stamp = lock.readLock();
                try {
                    a = x;
                    b = y;
                } finally {
                    lock.unlockRead(stamp);
                }
            }
            return a + b;
        }
    }

    /** Hands out the numbers that are asked for. */
    static class Numbers implements Flow.Publisher<Integer> {
        public void subscribe(Flow.Subscriber<? super Integer> s) {
            s.onSubscribe(new Flow.Subscription() {
                int next;
                public void request(long n) { for (; n > 0; n--) s.onNext(next++); }
                public void cancel() { s.onComplete(); }
            });
        }
    }

    public static void main(String[] args) throws Exception {
        StampedLock l = new StampedLock();
        say("new", () -> l + " " + l.tryOptimisticRead() + l.isWriteLocked() + l.isReadLocked() + l.getReadLockCount());
        long w = l.writeLock();
        say("write", () -> w + s(l) + l.tryOptimisticRead() + l.tryReadLock() + l.tryWriteLock() + l.tryWriteLock(1, TimeUnit.MILLISECONDS) + l.validate(w) + l.validate(0));
        say("wrong", () -> { l.unlockWrite(w + 256); return 0; });
        say("wrong read", () -> { l.unlockRead(w); return 0; });
        l.unlockWrite(w);
        say("again", () -> { l.unlockWrite(w); return 0; });
        long a = l.readLock(), b = l.readLock();
        say("read", () -> a + " " + b + s(l) + l.tryWriteLock() + l.validate(a) + l.validate(l.tryOptimisticRead()));
        say("kinds", () -> StampedLock.isLockStamp(a) + "" + StampedLock.isReadLockStamp(a) + StampedLock.isWriteLockStamp(a) + StampedLock.isWriteLockStamp(w) + StampedLock.isReadLockStamp(w) + StampedLock.isOptimisticReadStamp(0) + StampedLock.isOptimisticReadStamp(512));
        say("to write", () -> l.tryConvertToWriteLock(a) + " " + l.tryConvertToReadLock(a) + " " + l.tryConvertToOptimisticRead(a) + " " + l.tryConvertToWriteLock(b));
        long c = l.tryConvertToReadLock(l.isWriteLocked() ? 512 + 128 : 0);
        say("to read", () -> c + s(l));
        l.unlock(c);
        long o = l.tryOptimisticRead();
        long d = l.tryConvertToReadLock(o);
        say("from none", () -> o + " " + d + " " + l.tryConvertToWriteLock(o) + " " + l.tryConvertToOptimisticRead(o) + " " + l.tryConvertToOptimisticRead(d) + " " + l.tryConvertToWriteLock(o));
        say("unlock", () -> l.tryUnlockRead() + "" + l.tryUnlockWrite() + l.tryUnlockWrite() + l.validate(o) + l);

        // Threads that wait, with and without an interrupt.
        long held = l.writeLock();
        Thread reader = start(() -> { long r = l.readLock(); l.unlockRead(r); return "read " + (r != 0); });
        waits(reader);
        Thread stopped = start(l::writeLockInterruptibly);
        waits(stopped);
        stopped.interrupt();
        stopped.join();
        Thread kept = start(() -> { long r = l.writeLock(); l.unlock(r); while (reader.isAlive()) Thread.yield(); return Thread.currentThread().isInterrupted(); });
        waits(kept);
        kept.interrupt();
        l.tryConvertToOptimisticRead(held);
        reader.join();
        kept.join();
        Thread.currentThread().interrupt();
        say("interrupted", l::readLockInterruptibly);
        Thread.currentThread().interrupt();
        say("interrupted try", () -> l.tryReadLock(1, TimeUnit.HOURS));

        ReadWriteLock views = l.asReadWriteLock();
        Lock read = l.asReadLock(), write = views.writeLock();
        read.lock();
        say("views", () -> write.tryLock() + "" + read.tryLock() + l.getReadLockCount() + write.tryLock(1, TimeUnit.MILLISECONDS));
        read.unlock();
        views.readLock().unlock();
        say("view unlock", () -> { read.unlock(); return 0; });
        say("view condition", read::newCondition);
        for (int i = 0; i < 130; i++) l.readLock();
        say("many", () -> l + " " + (l.readLock() & 255) + l.getReadLockCount());

        Point p = new Point();
        AtomicInteger bad = new AtomicInteger();
        Thread[] all = new Thread[6];
        for (int i = 0; i < all.length; i++) {
            int k = i;
            all[i] = new Thread(() -> {
                for (int j = 0; j < 500; j++) if (k < 2) p.move(j); else if (p.sum() != 0) bad.incrementAndGet();
            });
            all[i].start();
        }
        for (Thread t : all) t.join();
        System.out.println("points " + p.x + " " + p.y + " " + bad + " " + p.lock.tryOptimisticRead());

        new Numbers().subscribe(new Flow.Subscriber<>() {
            public void onSubscribe(Flow.Subscription s) { s.request(3); s.cancel(); }
            public void onNext(Integer i) { System.out.println("next " + i); }
            public void onError(Throwable e) { System.out.println(e); }
            public void onComplete() { System.out.println("complete " + Flow.defaultBufferSize()); }
        });
        ExecutorService steal = Executors.newWorkStealingPool(3);
        say("pool", () -> steal.submit(() -> "stolen").get() + ((ForkJoinPool) steal).getAsyncMode() + ((ForkJoinPool) steal).getParallelism());
        steal.shutdown();
        say("pools", () -> (new ForkJoinPool().getParallelism() == Runtime.getRuntime().availableProcessors()) + "" + Executors.newWorkStealingPool().submit(() -> 5).get());
    }
}
