package java.lang;

/** Knows its parent. Which threads it has, the threads know. */
public class ThreadGroup implements Thread.UncaughtExceptionHandler {
    /** That of the first thread. */
    static final ThreadGroup first = new ThreadGroup(new ThreadGroup(), "main");

    private final ThreadGroup parent;
    private final String name;
    private int maxPriority;
    private boolean daemon;

    private ThreadGroup() {
        parent = null;
        name = "system";
        maxPriority = Thread.MAX_PRIORITY;
    }

    public ThreadGroup(String name) {
        this(Thread.currentThread().getThreadGroup(), name);
    }

    public ThreadGroup(ThreadGroup parent, String name) {
        maxPriority = parent.maxPriority;
        daemon = parent.daemon;
        this.parent = parent;
        this.name = name;
    }

    public final String getName() {
        return name;
    }

    public final ThreadGroup getParent() {
        return parent;
    }

    public final int getMaxPriority() {
        return maxPriority;
    }

    public final void setMaxPriority(int pri) {
        if (pri < Thread.MIN_PRIORITY || pri > Thread.MAX_PRIORITY) return;
        maxPriority = parent == null ? pri : Math.min(pri, parent.maxPriority);
    }

    public final boolean isDaemon() {
        return daemon;
    }

    public final void setDaemon(boolean daemon) {
        this.daemon = daemon;
    }

    public final boolean parentOf(ThreadGroup g) {
        for (; g != null; g = g.parent) {
            if (g == this) return true;
        }
        return false;
    }

    public final void checkAccess() {}

    public int activeCount() {
        int count = 0;
        for (Thread it : Thread.all()) {
            if (it.isIn(this)) count++;
        }
        return count;
    }

    public int enumerate(Thread[] list) {
        return enumerate(list, true);
    }

    public int enumerate(Thread[] list, boolean recurse) {
        int count = 0;
        for (Thread it : Thread.all()) {
            if (count < list.length && (recurse ? it.isIn(this) : it.isDirectlyIn(this))) list[count++] = it;
        }
        return count;
    }

    public final void interrupt() {
        for (Thread it : Thread.all()) {
            if (it.isIn(this)) it.interrupt();
        }
    }

    public void uncaughtException(Thread t, Throwable e) {
        if (parent != null) {
            parent.uncaughtException(t, e);
            return;
        }
        Thread.UncaughtExceptionHandler all = Thread.getDefaultUncaughtExceptionHandler();
        if (all != null) {
            all.uncaughtException(t, e);
        } else if (!(e instanceof ThreadDeath)) {
            System.err.print("Exception in thread \"" + t.getName() + "\" ");
            e.printStackTrace(System.err);
        }
    }

    public String toString() {
        return getClass().getName() + "[name=" + getName() + ",maxpri=" + maxPriority + "]";
    }
}
