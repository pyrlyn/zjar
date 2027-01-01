package java.lang;

import java.util.Arrays;

/**
 * Knows its parent. Which threads it has, the threads know, and which groups,
 * the list of all groups that nobody has destroyed. So a group and those in it
 * make no circle.
 */
public class ThreadGroup implements Thread.UncaughtExceptionHandler {
    /** In the order in which they were made, and room for more. */
    private static ThreadGroup[] all = new ThreadGroup[4];
    private static int count;
    /** That of the first thread. */
    static final ThreadGroup first = new ThreadGroup(new ThreadGroup(), "main");

    private final ThreadGroup parent;
    private final String name;
    private int maxPriority;
    private boolean daemon;
    private boolean destroyed;
    /** How many threads of this group nobody has started. */
    private int waiting;

    private ThreadGroup() {
        parent = null;
        name = "system";
        maxPriority = Thread.MAX_PRIORITY;
    }

    public ThreadGroup(String name) {
        this(Thread.currentThread().getThreadGroup(), name);
    }

    public ThreadGroup(ThreadGroup parent, String name) {
        parent.checkAccess();
        if (parent.destroyed) throw new IllegalThreadStateException();
        maxPriority = parent.maxPriority;
        daemon = parent.daemon;
        this.parent = parent;
        this.name = name;
        synchronized (ThreadGroup.class) {
            if (count == all.length) all = Arrays.copyOf(all, count * 2);
            all[count++] = this;
        }
    }

    /** The groups directly in this one. */
    private ThreadGroup[] groups() {
        synchronized (ThreadGroup.class) {
            ThreadGroup[] found = new ThreadGroup[destroyed ? 0 : count];
            int size = 0;
            for (int i = 0; i < found.length; i++) {
                if (all[i].parent == this) found[size++] = all[i];
            }
            return Arrays.copyOf(found, size);
        }
    }

    /** The running threads directly in this one. */
    private Thread[] threads() {
        Thread[] found = Thread.all();
        int size = 0;
        for (Thread it : found) {
            if (!destroyed && it.isDirectlyIn(this)) found[size++] = it;
        }
        return Arrays.copyOf(found, size);
    }

    /** A new thread, which does not run yet. */
    final void add() {
        if (destroyed) throw new IllegalThreadStateException();
        waiting++;
    }

    final void begin() {
        if (destroyed) throw new IllegalThreadStateException();
        waiting--;
    }

    /** One of its threads or groups has ended. */
    final void leave() {
        if (daemon && !destroyed && waiting == 0 && groups().length == 0 && threads().length == 0) destroy();
    }

    public final void destroy() {
        if (destroyed || threads().length > 0) throw new IllegalThreadStateException();
        ThreadGroup[] groups = groups();
        if (parent != null) destroyed = true;
        for (ThreadGroup it : groups) it.destroy();
        if (parent == null) return;
        synchronized (ThreadGroup.class) {
            int i = 0;
            while (all[i] != this) i++;
            System.arraycopy(all, i + 1, all, i, --count - i);
            all[count] = null;
        }
        parent.leave();
    }

    public synchronized boolean isDestroyed() {
        return destroyed;
    }

    @Deprecated
    public boolean allowThreadSuspension(boolean b) {
        return true;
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
        for (ThreadGroup it : groups()) it.setMaxPriority(pri);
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
        int count = threads().length;
        for (ThreadGroup it : groups()) count += it.activeCount();
        return count;
    }

    public int enumerate(Thread[] list) {
        return enumerate(list, true);
    }

    public int enumerate(Thread[] list, boolean recurse) {
        return enumerate(list, 0, recurse);
    }

    private int enumerate(Thread[] list, int at, boolean recurse) {
        for (Thread it : threads()) {
            if (at < list.length) list[at++] = it;
        }
        if (recurse) {
            for (ThreadGroup it : groups()) at = it.enumerate(list, at, true);
        }
        return at;
    }

    public int activeGroupCount() {
        ThreadGroup[] groups = groups();
        int count = groups.length;
        for (ThreadGroup it : groups) count += it.activeGroupCount();
        return count;
    }

    public int enumerate(ThreadGroup[] list) {
        return enumerate(list, true);
    }

    public int enumerate(ThreadGroup[] list, boolean recurse) {
        return enumerate(list, 0, recurse);
    }

    private int enumerate(ThreadGroup[] list, int at, boolean recurse) {
        ThreadGroup[] groups = groups();
        for (ThreadGroup it : groups) {
            if (at < list.length) list[at++] = it;
        }
        if (recurse) {
            for (ThreadGroup it : groups) at = it.enumerate(list, at, true);
        }
        return at;
    }

    public void list() {
        list("");
    }

    private void list(String indent) {
        System.out.println(indent + this);
        indent += "    ";
        for (Thread it : threads()) System.out.println(indent + it);
        for (ThreadGroup it : groups()) it.list(indent);
    }

    public final void interrupt() {
        for (Thread it : threads()) it.interrupt();
        for (ThreadGroup it : groups()) it.interrupt();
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
