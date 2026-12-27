package java.util;

public class Timer {
    private static int count;

    private final Tasks tasks = new Tasks();

    /** A heap with the next task first. */
    private static final class Tasks implements Runnable {
        /** Empty when the timer has ended (`endsWithThread` in library.zig). */
        TimerTask[] heap = new TimerTask[128];
        int size;
        boolean ended;

        void up(int i) {
            for (int above; i > 0 && heap[above = i - 1 >> 1].next > heap[i].next; i = above) swap(i, above);
        }

        void down(int i) {
            for (int below; (below = 2 * i + 1) < size; i = below) {
                if (below + 1 < size && heap[below].next > heap[below + 1].next) below++;
                if (heap[i].next <= heap[below].next) return;
                swap(i, below);
            }
        }

        private void swap(int i, int j) {
            TimerTask one = heap[i];
            heap[i] = heap[j];
            heap[j] = one;
        }

        void add(TimerTask task) {
            if (size == heap.length) heap = Arrays.copyOf(heap, 2 * size);
            heap[size] = task;
            up(size++);
        }

        void cut(int i) {
            heap[i] = heap[--size];
            heap[size] = null;
        }

        synchronized void end() {
            ended = true;
            while (size > 0) heap[--size] = null;
            notify();
        }

        /** Waits until a task is due. Null at the end. */
        private synchronized TimerTask take() {
            for (;;) {
                try {
                    while (size == 0 && !ended) wait();
                    if (size == 0) return null;
                    TimerTask task = heap[0];
                    long now = System.currentTimeMillis();
                    if (task.state == TimerTask.CANCELLED) {
                        cut(0);
                        down(0);
                    } else if (task.next > now) {
                        wait(task.next - now);
                    } else if (task.period == 0) {
                        cut(0);
                        down(0);
                        task.state = TimerTask.EXECUTED;
                        return task;
                    } else {
                        task.next = task.period < 0 ? now - task.period : task.next + task.period;
                        down(0);
                        return task;
                    }
                } catch (InterruptedException again) {
                }
            }
        }

        public void run() {
            try {
                for (TimerTask task; (task = take()) != null;) task.run();
            } finally {
                end();
            }
        }
    }

    public Timer() {
        this("Timer-" + count++);
    }

    public Timer(boolean isDaemon) {
        this("Timer-" + count++, isDaemon);
    }

    public Timer(String name) {
        this(name, false);
    }

    public Timer(String name, boolean isDaemon) {
        Thread thread = new Thread(tasks, name);
        if (isDaemon) thread.setDaemon(true);
        thread.start();
    }

    public void schedule(TimerTask task, long delay) {
        if (delay < 0) throw new IllegalArgumentException("Negative delay.");
        add(task, System.currentTimeMillis() + delay, 0);
    }

    public void schedule(TimerTask task, Date time) {
        add(task, time.getTime(), 0);
    }

    public void schedule(TimerTask task, Date firstTime, long period) {
        repeat(task, firstTime, period, -1);
    }

    public void scheduleAtFixedRate(TimerTask task, Date firstTime, long period) {
        repeat(task, firstTime, period, 1);
    }

    private void repeat(TimerTask task, Date firstTime, long period, int sign) {
        if (period <= 0) throw new IllegalArgumentException("Non-positive period.");
        add(task, firstTime.getTime(), sign * period);
    }

    public void schedule(TimerTask task, long delay, long period) {
        repeat(task, delay, period, -1);
    }

    public void scheduleAtFixedRate(TimerTask task, long delay, long period) {
        repeat(task, delay, period, 1);
    }

    private void repeat(TimerTask task, long delay, long period, int sign) {
        if (delay < 0) throw new IllegalArgumentException("Negative delay.");
        if (period <= 0) throw new IllegalArgumentException("Non-positive period.");
        add(task, System.currentTimeMillis() + delay, sign * period);
    }

    private void add(TimerTask task, long time, long period) {
        if (time < 0) throw new IllegalArgumentException("Illegal execution time.");
        // The next times must not overflow.
        if (Math.abs(period) > Long.MAX_VALUE >> 1) period >>= 1;
        synchronized (tasks) {
            if (tasks.ended) throw new IllegalStateException("Timer already cancelled.");
            if (task.state != TimerTask.NEW) throw new IllegalStateException("Task already scheduled or cancelled");
            task.next = time;
            task.period = period;
            task.state = TimerTask.SCHEDULED;
            tasks.add(task);
            if (tasks.heap[0] == task) tasks.notify();
        }
    }

    public void cancel() {
        tasks.end();
    }

    public int purge() {
        synchronized (tasks) {
            int gone = 0;
            for (int i = tasks.size - 1; i >= 0; i--) {
                if (tasks.heap[i].state != TimerTask.CANCELLED) continue;
                tasks.cut(i);
                gone++;
            }
            if (gone != 0) for (int i = tasks.size / 2 - 1; i >= 0; i--) tasks.down(i);
            return gone;
        }
    }
}
