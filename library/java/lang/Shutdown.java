package java.lang;

import java.util.IdentityHashMap;

/**
 * Ends the program. Only `Runtime.addShutdownHook` names `Hooks`, so a program
 * without hooks has nothing of threads because of this class.
 */
final class Shutdown {
    static Runnable hooks;
    private static boolean begun;

    private Shutdown() {}

    /** What calls this while the hooks run waits for ever, as in Java. */
    static synchronized void exit(int status) {
        begin();
        halt(status);
    }

    static synchronized void begin() {
        if (begun) return;
        begun = true;
        Runnable all = hooks;
        if (all != null) all.run();
    }

    static native void halt(int status);

    static final class Hooks implements Runnable {
        private static IdentityHashMap<Thread, Thread> all = new IdentityHashMap<>();

        static synchronized void add(Thread hook) {
            if (all == null) throw new IllegalStateException("Shutdown in progress");
            if (all.containsKey(hook)) throw new IllegalArgumentException("Hook previously registered");
            if (hook.isAlive()) throw new IllegalArgumentException("Hook already running");
            all.put(hook, hook);
            if (hooks == null) hooks = new Hooks();
        }

        static synchronized boolean remove(Thread hook) {
            if (all == null) throw new IllegalStateException("Shutdown in progress");
            if (hook == null) throw new NullPointerException();
            return all.remove(hook) != null;
        }

        private static synchronized Thread[] take() {
            Thread[] taken = all.keySet().toArray(new Thread[0]);
            all = null;
            return taken;
        }

        public void run() {
            Thread[] taken = take();
            for (Thread hook : taken) hook.start();
            for (Thread hook : taken) {
                while (true) {
                    try {
                        hook.join();
                        break;
                    } catch (InterruptedException e) {
                        // Wait on.
                    }
                }
            }
        }
    }
}
