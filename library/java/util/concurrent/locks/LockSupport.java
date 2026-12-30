package java.util.concurrent.locks;

import jdk.internal.access.JavaLangAccess;
import jdk.internal.access.SharedSecrets;

public class LockSupport {
    private static final JavaLangAccess threads = SharedSecrets.getJavaLangAccess();

    private LockSupport() {}

    public static void unpark(Thread thread) {
        if (thread != null) threads.unpark(thread);
    }

    private static void park(Object blocker, long nanos) {
        threads.setBlocker(blocker);
        threads.park(nanos);
        threads.setBlocker(null);
    }

    private static long untilThen(long deadline) {
        long millis = deadline < 0 ? 0 : Math.max(deadline - System.currentTimeMillis(), 0);
        return millis > Long.MAX_VALUE / 1000000 ? Long.MAX_VALUE : millis * 1000000;
    }

    public static void park() {
        threads.park(-1);
    }

    public static void park(Object blocker) {
        park(blocker, -1);
    }

    public static void parkNanos(long nanos) {
        if (nanos > 0) threads.park(nanos);
    }

    public static void parkNanos(Object blocker, long nanos) {
        if (nanos > 0) park(blocker, nanos);
    }

    public static void parkUntil(long deadline) {
        threads.park(untilThen(deadline));
    }

    public static void parkUntil(Object blocker, long deadline) {
        park(blocker, untilThen(deadline));
    }

    public static Object getBlocker(Thread t) {
        if (t == null) throw new NullPointerException();
        return threads.blocker(t);
    }

    public static void setCurrentBlocker(Object blocker) {
        threads.setBlocker(blocker);
    }
}
