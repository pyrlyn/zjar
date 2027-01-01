package java.lang;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import jdk.internal.access.JavaLangAccess;
import jdk.internal.access.SharedSecrets;

/**
 * The system runs each thread, but one at a time has its turn to run code of
 * the program (see runtime.c). It can lose the turn only where it goes back in
 * a loop, enters a method that calls itself, or waits. So a method here that
 * does none of these is never seen half done.
 */
public class Thread implements Runnable {
    public static final int MIN_PRIORITY = 1;
    public static final int NORM_PRIORITY = 5;
    public static final int MAX_PRIORITY = 10;

    public enum State { NEW, RUNNABLE, BLOCKED, WAITING, TIMED_WAITING, TERMINATED }

    @FunctionalInterface
    public interface UncaughtExceptionHandler {
        void uncaughtException(Thread t, Throwable e);
    }

    // What `state` of runtime.c gives.
    private static final State[] states = {State.RUNNABLE, State.BLOCKED, State.WAITING, State.TIMED_WAITING};
    private static final int begun = 1, ended = 2;

    static {
        SharedSecrets.setJavaLangAccess(new Access());
    }

    // Java has given these to threads of its own.
    private static long last = 1;
    private static int unnamed;
    private static UncaughtExceptionHandler all;
    private static Thread listener;

    private String name;
    private final long number;
    private final ThreadGroup group;
    private final long stack;
    private int priority;
    private boolean daemon;
    // These four are given back when the thread ends, so that a circle through
    // them does not last (endsWithThread in library.zig).
    private Runnable target;
    private UncaughtExceptionHandler handler;
    IdentityHashMap<ThreadLocal<?>, Object> locals;
    IdentityHashMap<ThreadLocal<?>, Object> inherited;
    private int status;
    private boolean interrupted;
    /** For `LockSupport`. */
    private boolean permit;
    private Object blocker;
    private ClassLoader contextClassLoader;
    /** Its `struct thread`, or 0 if it does not run. */
    private long place;

    /** The first thread, when the program asks for it. */
    private Thread(ThreadGroup group) {
        this.group = group;
        name = "main";
        number = 1;
        stack = 0;
        priority = NORM_PRIORITY;
        contextClassLoader = ClassLoader.getSystemClassLoader();
        status = begun;
        place = adopt(this, name);
    }

    /** One that runs when a signal comes, and that nobody sees before. */
    private Thread(Runnable target, boolean daemon) {
        group = ThreadGroup.first.getParent();
        name = "signals";
        number = 0;
        stack = 0;
        priority = 9;
        this.daemon = daemon;
        this.target = target;
        status = begun;
        place = awaitSignal(this, name);
    }

    static void onSignal(Runnable target) {
        listener = new Thread(target, true);
    }

    public Thread() {
        this(null, null, nextName(), 0, true);
    }

    public Thread(Runnable target) {
        this(null, target, nextName(), 0, true);
    }

    public Thread(ThreadGroup group, Runnable target) {
        this(group, target, nextName(), 0, true);
    }

    public Thread(String name) {
        this(null, null, name, 0, true);
    }

    public Thread(ThreadGroup group, String name) {
        this(group, null, name, 0, true);
    }

    public Thread(Runnable target, String name) {
        this(null, target, name, 0, true);
    }

    public Thread(ThreadGroup group, Runnable target, String name) {
        this(group, target, name, 0, true);
    }

    public Thread(ThreadGroup group, Runnable target, String name, long stackSize) {
        this(group, target, name, stackSize, true);
    }

    public Thread(ThreadGroup group, Runnable target, String name, long stackSize, boolean inheritThreadLocals) {
        if (name == null) throw new NullPointerException("name cannot be null");
        Thread parent = currentThread();
        if (group == null) group = parent.group;
        group.add();
        this.group = group;
        this.name = name;
        this.target = target;
        stack = stackSize;
        daemon = parent.daemon;
        priority = Math.min(parent.priority, group.getMaxPriority());
        contextClassLoader = parent.contextClassLoader;
        if (inheritThreadLocals && parent.inherited != null) inherited = InheritableThreadLocal.handOn(parent.inherited);
        number = ++last;
    }

    private static String nextName() {
        return "Thread-" + unnamed++;
    }

    public ClassLoader getContextClassLoader() {
        return contextClassLoader;
    }

    public void setContextClassLoader(ClassLoader cl) {
        contextClassLoader = cl;
    }

    public static Thread currentThread() {
        Thread it = current();
        return it != null ? it : new Thread(ThreadGroup.first);
    }

    private static native Thread current();
    private static native long adopt(Thread first, String name);

    /** Never gives 0. */
    private static native long begin(Thread it, String name, boolean daemon, long stack);
    private static native long awaitSignal(Thread it, String name);
    /** The number of the signal that came. */
    static native int signal();
    private static native void turn();
    private static native void sleepFor(long nanos);
    private static native void park(long nanos);
    private static native void unpark(long place);
    private static native void interrupt(long place);
    private static native void rename(long place, String name);
    private static native int state(long place);
    private static native int everyone(Thread[] into);
    private static native void trace(Throwable into, long place);
    private static native void waitForOthers();
    private static native boolean isLocked(Object o);
    private static native void notify(Object o, boolean all);
    /** Whether another thread notified this one. */
    private static native boolean waitFor(Object o, long nanos);
    private static native void say(String text);

    public synchronized void start() {
        if (status != 0) throw new IllegalThreadStateException();
        group.begin();
        long at = begin(this, name, daemon, stack);
        // The new thread begins with this call, which nothing makes here.
        if (at == 0) enter(this);
        place = at;
        status = begun;
    }

    /** Where the runtime begins a new thread. */
    static void enter(Thread it) {
        try {
            it.run();
        } catch (Throwable e) {
            it.dispatch(e);
        }
        it.end();
    }

    /** Where the runtime goes with an exception that `main` throws. */
    static void failed(Throwable e) {
        currentThread().dispatch(e);
        finish();
    }

    /** Where the runtime goes when `main` has returned. */
    static void finish() {
        Thread it = current();
        if (it != null) it.end();
        waitForOthers();
        Shutdown.begin();
        // The hooks may have asked for it.
        if (it != null) it.end();
    }

    private void end() {
        target = null;
        handler = null;
        locals = null;
        inherited = null;
        blocker = null;
        synchronized (this) {
            status = ended;
            group.leave();
            notifyAll();
        }
    }

    private void dispatch(Throwable e) {
        try {
            getUncaughtExceptionHandler().uncaughtException(this, e);
        } catch (Throwable other) {
            say("\nException: " + other.getClass().getName() + " thrown from the UncaughtExceptionHandler in thread \"" + name + "\"\n");
        }
    }

    public void run() {
        Runnable target = this.target;
        if (target != null) target.run();
    }

    private static long nanos(long millis) {
        return millis > Long.MAX_VALUE / 1000000 ? Long.MAX_VALUE : millis * 1000000;
    }

    private static long nanos(long millis, int nanos) {
        if (millis < 0) throw new IllegalArgumentException("timeout value is negative");
        if (nanos < 0 || nanos > 999999) throw new IllegalArgumentException("nanosecond timeout value out of range");
        // Java counts in milliseconds here.
        return nanos(nanos > 0 && millis < Long.MAX_VALUE ? millis + 1 : millis);
    }

    public static void sleep(long millis) throws InterruptedException {
        if (millis < 0) throw new IllegalArgumentException("timeout value is negative");
        rest(nanos(millis));
    }

    public static void sleep(long millis, int nanos) throws InterruptedException {
        rest(nanos(millis, nanos));
    }

    private static void rest(long nanos) throws InterruptedException {
        if (interrupted()) throw new InterruptedException("sleep interrupted");
        if (nanos == 0) turn();
        else sleepFor(nanos);
        if (interrupted()) throw new InterruptedException("sleep interrupted");
    }

    public static void yield() {
        turn();
    }

    public static void onSpinWait() {
        turn();
    }

    public void interrupt() {
        interrupted = true;
        if (status == begun) interrupt(place);
    }

    public static boolean interrupted() {
        Thread it = currentThread();
        boolean was = it.interrupted;
        it.interrupted = false;
        return was;
    }

    public boolean isInterrupted() {
        return interrupted;
    }

    public final boolean isAlive() {
        return status == begun;
    }

    public final synchronized void join(long millis) throws InterruptedException {
        if (millis < 0) throw new IllegalArgumentException("timeout value is negative");
        if (millis == 0) {
            while (isAlive()) wait(0);
            return;
        }
        long start = System.nanoTime(), left = millis;
        while (isAlive() && left > 0) {
            wait(left);
            left = millis - (System.nanoTime() - start) / 1000000;
        }
    }

    public final synchronized void join(long millis, int nanos) throws InterruptedException {
        if (millis < 0) throw new IllegalArgumentException("timeout value is negative");
        if (nanos < 0 || nanos > 999999) throw new IllegalArgumentException("nanosecond timeout value out of range");
        join(nanos > 0 && millis < Long.MAX_VALUE ? millis + 1 : millis);
    }

    public final void join() throws InterruptedException {
        join(0);
    }

    public final void setPriority(int newPriority) {
        if (newPriority > MAX_PRIORITY || newPriority < MIN_PRIORITY) throw new IllegalArgumentException();
        if (status != ended) priority = Math.min(newPriority, group.getMaxPriority());
    }

    public final int getPriority() {
        return priority;
    }

    public final synchronized void setName(String name) {
        if (name == null) throw new NullPointerException("name cannot be null");
        this.name = name;
        if (status == begun) rename(place, name);
    }

    public final String getName() {
        return name;
    }

    public final ThreadGroup getThreadGroup() {
        return status == ended ? null : group;
    }

    final boolean isDirectlyIn(ThreadGroup group) {
        return isAlive() && group == this.group;
    }

    public final void setDaemon(boolean on) {
        if (isAlive()) throw new IllegalThreadStateException();
        daemon = on;
    }

    public final boolean isDaemon() {
        return daemon;
    }

    public final void checkAccess() {}

    public long getId() {
        return number;
    }

    public State getState() {
        return status == 0 ? State.NEW : status == ended ? State.TERMINATED : states[state(place)];
    }

    public String toString() {
        ThreadGroup group = getThreadGroup();
        return "Thread[" + getName() + "," + getPriority() + "," + (group == null ? "" : group.getName()) + "]";
    }

    public static boolean holdsLock(Object obj) {
        if (obj == null) throw new NullPointerException();
        return isLocked(obj);
    }

    /** All that run, and room for nothing else. */
    static Thread[] all() {
        Thread[] all = new Thread[everyone(null)];
        everyone(all);
        return all;
    }

    public static int activeCount() {
        return currentThread().group.activeCount();
    }

    public static int enumerate(Thread[] tarray) {
        return currentThread().group.enumerate(tarray);
    }

    @Deprecated(since = "1.2", forRemoval = true)
    public int countStackFrames() {
        throw new UnsupportedOperationException();
    }

    public static void dumpStack() {
        new Exception("Stack trace").printStackTrace();
    }

    public StackTraceElement[] getStackTrace() {
        if (status != begun) return new StackTraceElement[0];
        Exception holder = new Exception();
        if (this == current()) {
            // Programs count on this method to be the first one, although
            // traces leave out all others of `java.base`.
            StackTraceElement[] trace = holder.getStackTrace(), all = new StackTraceElement[trace.length + 1];
            all[0] = new StackTraceElement(null, "java.base", null, "java.lang.Thread", "getStackTrace", "Thread.java", 1619);
            System.arraycopy(trace, 0, all, 1, trace.length);
            return all;
        }
        trace(holder, place);
        StackTraceElement[] trace = holder.getStackTrace();
        // As in Java, their text has the name of the class loader.
        for (int i = 0; i < trace.length; i++) {
            StackTraceElement it = trace[i];
            trace[i] = new StackTraceElement(it.getClassLoaderName(), it.getModuleName(), it.getModuleVersion(), it.getClassName(), it.getMethodName(), it.getFileName(), it.getLineNumber());
        }
        return trace;
    }

    public static Map<Thread, StackTraceElement[]> getAllStackTraces() {
        Map<Thread, StackTraceElement[]> traces = new HashMap<>();
        for (Thread it : all()) traces.put(it, it.getStackTrace());
        return traces;
    }

    public static void setDefaultUncaughtExceptionHandler(UncaughtExceptionHandler eh) {
        all = eh;
    }

    public static UncaughtExceptionHandler getDefaultUncaughtExceptionHandler() {
        return all;
    }

    public UncaughtExceptionHandler getUncaughtExceptionHandler() {
        UncaughtExceptionHandler handler = this.handler;
        return handler != null ? handler : getThreadGroup();
    }

    public void setUncaughtExceptionHandler(UncaughtExceptionHandler eh) {
        handler = eh;
    }

    // `wait` and `notify` of `Object`.

    static void waitOn(Object o, long millis) throws InterruptedException {
        if (millis < 0) throw new IllegalArgumentException("timeout value is negative");
        waitNanos(o, millis == 0 ? -1 : nanos(millis));
    }

    static void waitOn(Object o, long millis, int nanos) throws InterruptedException {
        long all = nanos(millis, nanos);
        waitNanos(o, all == 0 ? -1 : all);
    }

    private static void waitNanos(Object o, long nanos) throws InterruptedException {
        if (!isLocked(o)) throw new IllegalMonitorStateException("current thread is not owner");
        if (interrupted()) throw new InterruptedException();
        // Else a notification would be lost with the exception (JLS 17.2.4).
        if (!waitFor(o, nanos) && interrupted()) throw new InterruptedException();
    }

    static void notifyFor(Object o, boolean all) {
        if (!isLocked(o)) throw new IllegalMonitorStateException("current thread is not owner");
        notify(o, all);
    }

    /** For {@code java.util.concurrent.locks.LockSupport}. */
    private static final class Access implements JavaLangAccess {
        public void park(long nanos) {
            Thread it = currentThread();
            if (!it.permit && !it.interrupted) Thread.park(nanos);
            it.permit = false;
        }

        public void unpark(Thread it) {
            it.permit = true;
            if (it.status == begun) Thread.unpark(it.place);
        }

        public Object blocker(Thread it) {
            return it.blocker;
        }

        public void setBlocker(Object blocker) {
            currentThread().blocker = blocker;
        }
    }

    protected Object clone() throws CloneNotSupportedException {
        throw new CloneNotSupportedException();
    }
}
