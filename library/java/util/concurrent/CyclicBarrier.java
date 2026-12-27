package java.util.concurrent;

import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

public class CyclicBarrier {
    /** One use of the barrier. */
    private static final class Generation {
        boolean broken;
    }

    private final ReentrantLock lock = new ReentrantLock();
    private final Condition trip = lock.newCondition();
    private final int parties;
    private final Runnable barrierCommand;
    private Generation generation = new Generation();
    /** How many have not come yet. */
    private int count;

    public CyclicBarrier(int parties, Runnable barrierAction) {
        if (parties <= 0) throw new IllegalArgumentException();
        this.parties = parties;
        count = parties;
        barrierCommand = barrierAction;
    }

    public CyclicBarrier(int parties) {
        this(parties, null);
    }

    private void next() {
        trip.signalAll();
        count = parties;
        generation = new Generation();
    }

    private void breakIt() {
        generation.broken = true;
        count = parties;
        trip.signalAll();
    }

    /** How many come after this thread. */
    private int await(boolean timed, long nanos) throws InterruptedException, BrokenBarrierException, TimeoutException {
        lock.lock();
        try {
            Generation mine = generation;
            if (mine.broken) throw new BrokenBarrierException();
            if (Thread.interrupted()) {
                breakIt();
                throw new InterruptedException();
            }
            int index = --count;
            if (index == 0) {
                boolean done = false;
                try {
                    if (barrierCommand != null) barrierCommand.run();
                    done = true;
                } finally {
                    if (!done) breakIt();
                }
                next();
                return 0;
            }
            for (;;) {
                try {
                    if (!timed) trip.await();
                    else if (nanos > 0) nanos = trip.awaitNanos(nanos);
                } catch (InterruptedException e) {
                    if (mine == generation && !mine.broken) {
                        breakIt();
                        throw e;
                    }
                    Thread.currentThread().interrupt();
                }
                if (mine.broken) throw new BrokenBarrierException();
                if (mine != generation) return index;
                if (timed && nanos <= 0) {
                    breakIt();
                    throw new TimeoutException();
                }
            }
        } finally {
            lock.unlock();
        }
    }

    public int getParties() {
        return parties;
    }

    public int await() throws InterruptedException, BrokenBarrierException {
        try {
            return await(false, 0);
        } catch (TimeoutException e) {
            throw new Error(e);
        }
    }

    public int await(long timeout, TimeUnit unit) throws InterruptedException, BrokenBarrierException, TimeoutException {
        return await(true, unit.toNanos(timeout));
    }

    public boolean isBroken() {
        lock.lock();
        try {
            return generation.broken;
        } finally {
            lock.unlock();
        }
    }

    public void reset() {
        lock.lock();
        try {
            breakIt();
            next();
        } finally {
            lock.unlock();
        }
    }

    public int getNumberWaiting() {
        lock.lock();
        try {
            return parties - count;
        } finally {
            lock.unlock();
        }
    }
}
