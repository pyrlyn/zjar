package com.example;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.concurrent.locks.*;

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
    static String s(Object o) { String s = o.toString(); return s.replaceAll("@[0-9a-f]+", "@"); }
    static void queued(ReentrantLock l, int n) { while (l.getQueueLength() < n) Thread.yield(); }
    static class Buffer {
        final Lock lock = new ReentrantLock();
        final Condition full = lock.newCondition(), empty = lock.newCondition();
        final int[] items = new int[3];
        int put, take, count;
        void put(int v) throws InterruptedException {
            lock.lock();
            try {
                while (count == 3) full.await();
                items[put] = v;
                put = (put + 1) % 3;
                count++;
                empty.signal();
            } finally {
                lock.unlock();
            }
        }
        int take() throws InterruptedException {
            lock.lock();
            try {
                while (count == 0) empty.await();
                int v = items[take];
                take = (take + 1) % 3;
                count--;
                full.signal();
                return v;
            } finally {
                lock.unlock();
            }
        }
    }
    static class Mutex extends AbstractQueuedSynchronizer {
        protected boolean tryAcquire(int a) {
            if (!compareAndSetState(0, 1)) return false;
            setExclusiveOwnerThread(Thread.currentThread());
            return true;
        }
        protected boolean tryRelease(int a) {
            setExclusiveOwnerThread(null);
            setState(0);
            return true;
        }
        protected boolean isHeldExclusively() { return getState() == 1; }
    }
    static class Worker extends Thread {
        final ReentrantLock l;
        int n;
        Worker(ReentrantLock l) { this.l = l; }
        public void run() { for (int i = 0; i < 100; i++) { l.lock(); n++; l.unlock(); } }
    }
    static int count;
    public static void main(String[] a) throws Exception {
        ReentrantLock l = new ReentrantLock();
        System.out.println(s(l) + l.isFair() + new ReentrantLock(true).isFair());
        all(8, k -> {
            for (int i = 0; i < 2000; i++) {
                l.lock();
                try {
                    int c = count;
                    if (i % 50 == 0) Thread.yield();
                    count = c + 1;
                } finally {
                    l.unlock();
                }
            }
        });
        System.out.println(count + " " + l.isLocked());
        l.lock();
        l.lock();
        System.out.println(s(l) + " " + l.getHoldCount() + l.isHeldByCurrentThread());
        l.unlock();
        System.out.println(l.getHoldCount());
        l.unlock();
        try { l.unlock(); } catch (IllegalMonitorStateException e) { System.out.println(e); }
        try {
            l.newCondition().signal();
        } catch (IllegalMonitorStateException e) {
            System.out.println(e);
        }
        Buffer b = new Buffer();
        AtomicLong sum = new AtomicLong();
        all(6, k -> {
            try {
                for (int i = 0; i < 3000; i++) if (k < 3) b.put(i);
                else sum.addAndGet(b.take());
            } catch (InterruptedException e) {
                System.out.println(e);
            }
        });
        System.out.println(sum);
        ReentrantLock fair = new ReentrantLock(true);
        fair.lock();
        StringBuffer order = new StringBuffer();
        Thread[] ts = new Thread[5];
        for (int i = 0; i < 5; i++) {
            int k = i;
            ts[i] = new Thread(() -> { fair.lock(); order.append(k); fair.unlock(); });
            ts[i].start();
            queued(fair, i + 1);
        }
        System.out.println(fair.hasQueuedThreads() + " " + fair.hasQueuedThread(ts[2]) + " " + fair.getQueueLength() + " " + fair.tryLock() + ts[1].getState());
        fair.unlock();
        fair.unlock();
        for (Thread t : ts) t.join();
        System.out.println(order);
        l.lock();
        Thread in = new Thread(() -> {
            try {
                l.lockInterruptibly();
            } catch (InterruptedException e) {
                System.out.println(e + " " + Thread.currentThread().isInterrupted());
            }
        });
        in.start();
        queued(l, 1);
        in.interrupt();
        in.join();
        System.out.println(l.getQueueLength());
        Thread to = new Thread(() -> {
            try {
                System.out.println(l.tryLock() + " " + l.tryLock(20, TimeUnit.MILLISECONDS) + " " + l.tryLock(0, TimeUnit.SECONDS));
            } catch (InterruptedException e) { }
        });
        to.start();
        to.join();
        l.unlock();
        Condition c = l.newCondition();
        l.lock();
        System.out.println(c.await(5, TimeUnit.MILLISECONDS) + " " + (c.awaitNanos(1000) <= 0) + " " + l.getHoldCount());
        long soon = System.currentTimeMillis() + 20;
        System.out.println(c.awaitUntil(new Date(soon)) + " " + (System.currentTimeMillis() >= soon) + " " + c.awaitUntil(new Date(Long.MIN_VALUE)));
        try {
            c.awaitUntil(null);
        } catch (NullPointerException e) {
            System.out.println("no date");
        }
        l.lock();
        Thread sig = new Thread(() -> {
            l.lock();
            System.out.println(l.hasWaiters(c) + " " + l.getWaitQueueLength(c));
            c.signalAll();
            l.unlock();
        });
        sig.start();
        c.await();
        System.out.println(l.getHoldCount() + " " + l.hasWaiters(c));
        l.unlock();
        l.unlock();
        sig.join();
        Thread w = new Thread(() -> {
            l.lock();
            try {
                c.await();
            } catch (InterruptedException e) {
                System.out.println(e + " " + l.isHeldByCurrentThread());
            } finally {
                l.unlock();
            }
        });
        w.start();
        while (w.getState() != Thread.State.WAITING) Thread.yield();
        w.interrupt();
        w.join();
        Thread u = new Thread(() -> {
            l.lock();
            c.awaitUninterruptibly();
            System.out.println("up " + Thread.interrupted());
            l.unlock();
        });
        u.start();
        while (u.getState() != Thread.State.WAITING) Thread.yield();
        u.interrupt();
        Thread.sleep(5);
        l.lock();
        c.signal();
        l.unlock();
        u.join();
        try {
            new ReentrantLock().hasWaiters(c);
        } catch (IllegalArgumentException e) {
            System.out.println(e);
        }
        ReentrantReadWriteLock rw = new ReentrantReadWriteLock();
        int[] box = new int[2];
        AtomicInteger bad = new AtomicInteger();
        all(8, k -> {
            for (int i = 0; i < 1000; i++) if (k < 2) {
                rw.writeLock().lock();
                box[0]++;
                Thread.yield();
                box[1]++;
                rw.writeLock().unlock();
            } else {
                rw.readLock().lock();
                int x = box[0];
                Thread.yield();
                if (x != box[1]) bad.incrementAndGet();
                rw.readLock().unlock();
            }
        });
        System.out.println(box[0] + " " + box[1] + " " + bad);
        rw.writeLock().lock();
        rw.readLock().lock();
        System.out.println(s(rw) + s(rw.readLock()) + s(rw.writeLock()) + rw.isWriteLockedByCurrentThread() + rw.getReadHoldCount() + rw.getWriteHoldCount());
        rw.writeLock().unlock();
        System.out.println(rw.writeLock().tryLock() + " " + rw.readLock().tryLock() + rw.getReadLockCount());
        rw.readLock().unlock();
        rw.readLock().unlock();
        try {
            rw.readLock().unlock();
        } catch (IllegalMonitorStateException e) {
            System.out.println(e);
        }
        try {
            rw.readLock().newCondition();
        } catch (UnsupportedOperationException e) {
            System.out.println(e);
        }
        // Who waits gives back what it has to read, too.
        Condition written = rw.writeLock().newCondition();
        rw.writeLock().lock();
        rw.writeLock().lock();
        rw.readLock().lock();
        Thread writer = new Thread(() -> {
            rw.writeLock().lock();
            System.out.println(s(rw));
            written.signal();
            rw.writeLock().unlock();
        });
        writer.start();
        written.await();
        System.out.println(s(rw) + rw.getReadHoldCount() + rw.getWriteHoldCount());
        writer.join();
        rw.readLock().unlock();
        rw.writeLock().unlock();
        rw.writeLock().unlock();
        System.out.println(s(rw));
        Mutex m = new Mutex();
        m.acquire(1);
        System.out.println(s(m));
        System.out.println(m.tryAcquireNanos(1, 1000) + " " + m.hasContended());
        m.release(1);
        try {
            m.acquireShared(1);
        } catch (UnsupportedOperationException e) {
            System.out.println(e);
        }
        CountDownLatch d = new CountDownLatch(3);
        System.out.println(s(d) + d.await(1, TimeUnit.MILLISECONDS));
        for (int i = 0; i < 3; i++) new Thread(d::countDown).start();
        d.await();
        d.countDown();
        System.out.println(d.getCount());
        try {
            new CountDownLatch(-1);
        } catch (IllegalArgumentException e) {
            System.out.println(e);
        }
        Semaphore p = new Semaphore(2);
        AtomicInteger now = new AtomicInteger(), most = new AtomicInteger();
        all(8, k -> {
            for (int i = 0; i < 200; i++) {
                p.acquireUninterruptibly();
                most.accumulateAndGet(now.incrementAndGet(), Math::max);
                Thread.yield();
                now.decrementAndGet();
                p.release();
            }
        });
        System.out.println(most + " " + s(p) + p.tryAcquire(3) + p.drainPermits() + p.tryAcquire(1, TimeUnit.MILLISECONDS));
        p.release(5);
        System.out.println(p.availablePermits());
        try { p.release(-1); } catch (IllegalArgumentException e) { System.out.println(e); }
        StringBuffer trips = new StringBuffer();
        int[] n = {0};
        CyclicBarrier cb = new CyclicBarrier(4, () -> trips.append(++n[0]));
        AtomicInteger idx = new AtomicInteger();
        all(4, k -> {
            try {
                for (int i = 0; i < 5; i++) idx.addAndGet(cb.await());
            } catch (Exception e) {
                System.out.println(e);
            }
        });
        System.out.println(trips + " " + idx + " " + cb.getNumberWaiting() + cb.isBroken() + cb.getParties());
        Thread br = new Thread(() -> {
            try { cb.await(); } catch (Exception e) { System.out.println(e); }
        });
        br.start();
        while (cb.getNumberWaiting() == 0) Thread.yield();
        try {
            cb.await(2, TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            br.join();
            System.out.println(e + " " + cb.isBroken());
        }
        try { cb.await(); } catch (BrokenBarrierException e) { System.out.println(e); }
        cb.reset();
        System.out.println(cb.isBroken());
        Thread pk = new Thread(() -> {
            LockSupport.park("why");
            LockSupport.park();
            System.out.println("on " + Thread.currentThread().isInterrupted());
        });
        pk.start();
        while (LockSupport.getBlocker(pk) == null) Thread.yield();
        System.out.println(LockSupport.getBlocker(pk));
        LockSupport.unpark(pk);
        pk.interrupt();
        pk.join();
        LockSupport.unpark(Thread.currentThread());
        LockSupport.park();
        LockSupport.parkNanos(1000);
        LockSupport.parkUntil(System.currentTimeMillis() + 2);
        System.out.println("done");
        Worker[] ws = new Worker[4];
        for (int i = 0; i < 4; i++) (ws[i] = new Worker(l)).start();
        for (Worker x : ws) {
            x.join();
            TimeUnit.SECONDS.timedJoin(x, 1);
            System.out.print(x.n + " ");
        }
        System.out.println();
        TimeUnit.MICROSECONDS.sleep(10);
        System.out.println(new ExecutionException("m", new Error("c")).getCause() + " " + new CompletionException(new Error("c")));
    }
}
