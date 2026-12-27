package java.util;

public abstract class TimerTask implements Runnable {
    static final int NEW = 0, SCHEDULED = 1, EXECUTED = 2, CANCELLED = 3;

    int state;
    long next;
    /** Above 0 between the starts that are due, below 0 from a start to the next one, or 0. */
    long period;

    protected TimerTask() {}

    public abstract void run();

    public boolean cancel() {
        boolean was = state == SCHEDULED;
        state = CANCELLED;
        return was;
    }

    public long scheduledExecutionTime() {
        return period < 0 ? next + period : next - period;
    }
}
