package java.lang;

/** There are no other processes. */
public class Runtime {
    private static final Runtime currentRuntime = new Runtime();

    private Runtime() {}

    public static Runtime getRuntime() {
        return currentRuntime;
    }

    public void exit(int status) {
        System.exit(status);
    }

    public void halt(int status) {
        Shutdown.halt(status);
    }

    public void addShutdownHook(Thread hook) {
        Shutdown.Hooks.add(hook);
    }

    public boolean removeShutdownHook(Thread hook) {
        return Shutdown.Hooks.remove(hook);
    }

    public int availableProcessors() {
        return (int) SystemValues.number(SystemValues.PROCESSORS);
    }

    /** What the program has taken from the system and does not use. */
    public long freeMemory() {
        return totalMemory() - SystemValues.number(SystemValues.USED);
    }

    public long totalMemory() {
        return SystemValues.number(SystemValues.TAKEN);
    }

    /** All the memory of the computer: nothing else limits the program. */
    public long maxMemory() {
        return SystemValues.number(SystemValues.MEMORY);
    }

    public void gc() {
        System.gc();
    }
}
