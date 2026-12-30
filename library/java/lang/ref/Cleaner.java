package java.lang.ref;

import java.util.Arrays;
import java.util.Objects;
import java.util.concurrent.ThreadFactory;

/** Runs an action in a thread of its own when an object is gone. */
public final class Cleaner {
    private static int made;

    private final Work work = new Work();

    private Cleaner() {}

    public interface Cleanable {
        void clean();
    }

    /** What the thread needs, without the cleaner. So it can end when that is gone too. */
    private static final class Work implements Runnable {
        final ReferenceQueue<Object> queue = new ReferenceQueue<>();
        /** They stay in use until they are cleaned, also if the program does not keep them. */
        private Action[] actions = new Action[4];
        private int count;

        synchronized void add(Action action) {
            if (count == actions.length) actions = Arrays.copyOf(actions, 2 * count);
            action.place = count;
            actions[count++] = action;
        }

        /** The last one takes its place. */
        synchronized boolean remove(Action action) {
            if (action.place < 0) return false;
            Action last = actions[--count];
            actions[action.place] = last;
            last.place = action.place;
            actions[count] = null;
            action.place = -1;
            return true;
        }

        private synchronized boolean isDone() {
            return count == 0;
        }

        public void run() {
            while (!isDone()) {
                try {
                    Action action = (Action) queue.remove(60_000);
                    if (action != null) action.clean();
                } catch (Throwable e) {
                    // As in Java nobody hears of it.
                }
            }
        }
    }

    private static final class Action extends PhantomReference<Object> implements Cleanable {
        /** Null when it is cleaned. */
        private Work work;
        private Runnable action;
        int place;

        Action(Object of, Runnable action, Work work) {
            super(of, work.queue);
            this.action = action;
            this.work = work;
        }

        public void clean() {
            Work its = work;
            if (its == null || !its.remove(this)) return;
            Runnable todo = action;
            work = null;
            action = null;
            super.clear();
            if (todo != null) todo.run();
        }
    }

    private static synchronized String name() {
        return "Cleaner-" + made++;
    }

    public static Cleaner create() {
        return create(work -> {
            Thread thread = new Thread(work, name());
            thread.setPriority(Thread.MAX_PRIORITY - 2);
            return thread;
        });
    }

    public static Cleaner create(ThreadFactory threadFactory) {
        Objects.requireNonNull(threadFactory, "threadFactory");
        Cleaner made = new Cleaner();
        made.work.add(new Action(made, null, made.work));
        Thread thread = threadFactory.newThread(made.work);
        thread.setDaemon(true);
        thread.start();
        return made;
    }

    public Cleanable register(Object obj, Runnable action) {
        Objects.requireNonNull(obj, "obj");
        Objects.requireNonNull(action, "action");
        Action made = new Action(obj, action, work);
        work.add(made);
        return made;
    }
}
