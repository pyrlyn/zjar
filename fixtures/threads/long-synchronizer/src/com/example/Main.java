package com.example;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.AbstractQueuedLongSynchronizer;

/** Locks with a state of 64 bits. */
public final class Main {
    static final long HELD = 1L << 40;

    static final class Mutex extends AbstractQueuedLongSynchronizer {
        private static final long serialVersionUID = 1;

        @Override
        protected boolean tryAcquire(long arg) {
            if (!compareAndSetState(0, arg)) return false;
            setExclusiveOwnerThread(Thread.currentThread());
            return true;
        }

        @Override
        protected boolean tryRelease(long arg) {
            if (getState() != arg) throw new IllegalMonitorStateException("state " + getState());
            setExclusiveOwnerThread(null);
            setState(0);
            return true;
        }

        @Override
        protected boolean isHeldExclusively() {
            return getState() != 0 && getExclusiveOwnerThread() == Thread.currentThread();
        }

        ConditionObject condition() {
            return new ConditionObject();
        }
    }

    /** Opens for all once its count is zero. */
    static final class Gate extends AbstractQueuedLongSynchronizer {
        private static final long serialVersionUID = 1;

        Gate(long count) {
            setState(count);
        }

        @Override
        protected long tryAcquireShared(long arg) {
            return getState() == 0 ? 1 : -1;
        }

        @Override
        protected boolean tryReleaseShared(long arg) {
            while (true) {
                long now = getState();
                if (compareAndSetState(now, now - arg)) return now == arg;
            }
        }
    }

    static String text(Object one) {
        return one.toString().replaceAll("@[0-9a-f]+", "@");
    }

    static long count;
    static boolean ready;

    public static void main(String[] args) throws Exception {
        Mutex mutex = new Mutex();
        System.out.println(text(mutex) + mutex.hasQueuedThreads() + mutex.hasContended() + mutex.getFirstQueuedThread());
        mutex.acquire(HELD);
        System.out.println(text(mutex) + mutex.tryAcquireNanos(HELD, 1000) + mutex.hasQueuedThreads());
        Thread waiter = new Thread(() -> {
            mutex.acquire(HELD);
            mutex.release(HELD);
        }, "waiter");
        waiter.start();
        while (!mutex.hasQueuedThreads()) Thread.sleep(1);
        System.out.println(mutex.getFirstQueuedThread().getName() + mutex.isQueued(waiter) + mutex.getQueueLength() + mutex.getQueuedThreads().size()
                + mutex.getExclusiveQueuedThreads().size() + mutex.getSharedQueuedThreads().size() + mutex.hasQueuedPredecessors() + text(mutex));
        mutex.release(HELD);
        waiter.join();
        System.out.println(mutex.isQueued(waiter) + " " + mutex.hasContended() + text(mutex));

        Thread[] all = new Thread[6];
        for (int i = 0; i < all.length; i++) {
            all[i] = new Thread(() -> {
                for (int j = 0; j < 1000; j++) {
                    mutex.acquire(HELD + 1);
                    long now = count;
                    if (j % 50 == 0) Thread.yield();
                    count = now + 1;
                    mutex.release(HELD + 1);
                }
            });
            all[i].start();
        }
        for (Thread one : all) one.join();
        System.out.println(count);

        for (Runnable wrong : new Runnable[] {() -> mutex.release(5), () -> mutex.acquireShared(1), () -> mutex.releaseShared(1), () -> mutex.condition().signal(),
                () -> mutex.isQueued(null)}) {
            try {
                wrong.run();
                System.out.println("none");
            } catch (RuntimeException e) {
                System.out.println(e);
            }
        }

        mutex.acquire(HELD);
        Thread stopped = new Thread(() -> {
            try {
                mutex.acquireInterruptibly(HELD);
            } catch (InterruptedException e) {
                System.out.println(e);
            }
        });
        stopped.start();
        while (!mutex.isQueued(stopped)) Thread.sleep(1);
        stopped.interrupt();
        stopped.join();
        mutex.release(HELD);

        AbstractQueuedLongSynchronizer.ConditionObject changed = mutex.condition();
        Thread reader = new Thread(() -> {
            mutex.acquire(HELD);
            try {
                while (!ready) changed.await();
                System.out.println("ready " + mutex.isHeldExclusively());
            } catch (InterruptedException e) {
                System.out.println(e);
            } finally {
                mutex.release(HELD);
            }
        });
        reader.start();
        while (true) {
            mutex.acquire(HELD);
            if (mutex.hasWaiters(changed)) break;
            mutex.release(HELD);
            Thread.sleep(1);
        }
        System.out.println(mutex.owns(changed) + " " + mutex.getWaitQueueLength(changed) + mutex.getWaitingThreads(changed).contains(reader) + new Mutex().owns(changed));
        ready = true;
        changed.signalAll();
        mutex.release(HELD);
        reader.join();
        mutex.acquire(HELD);
        System.out.println(changed.await(1, TimeUnit.MILLISECONDS) + " " + (changed.awaitNanos(1000) <= 0) + mutex.isHeldExclusively());
        mutex.release(HELD);

        Gate gate = new Gate(3L << 33);
        System.out.println(text(gate) + gate.tryAcquireSharedNanos(1, 1000));
        CountDownLatch through = new CountDownLatch(4);
        for (int i = 0; i < 4; i++) {
            new Thread(() -> {
                gate.acquireShared(1);
                through.countDown();
            }).start();
        }
        while (gate.getSharedQueuedThreads().size() < 4) Thread.sleep(1);
        for (int i = 0; i < 3; i++) System.out.println(gate.releaseShared(1L << 33));
        through.await();
        gate.acquireSharedInterruptibly(1);
        System.out.println(text(gate) + gate.tryAcquireSharedNanos(1, 1000));
    }
}
