package java.util.concurrent;

/**
 * One with a parent is one party of that while it has parties itself. The root counts the phases, and all threads wait
 * there. The others see a new phase only when somebody asks (`follow`).
 */
public class Phaser {
    private static final int MOST = 0xffff;

    private final Phaser parent;
    /** Null for the root itself. */
    private final Phaser top;
    /** Below 0 when it has ended. */
    private int phase;
    private int parties;
    private int unarrived;
    private final Line<Want<Phaser>> waiting;

    public Phaser() {
        this(null, 0);
    }

    public Phaser(int parties) {
        this(null, parties);
    }

    public Phaser(Phaser parent) {
        this(parent, 0);
    }

    public Phaser(Phaser parent, int parties) {
        if (parties >>> 16 != 0) throw new IllegalArgumentException("Illegal number of parties");
        this.parent = parent;
        top = parent == null ? null : parent.getRoot();
        waiting = parent == null ? new Line<>() : null;
        if (parent != null && parties != 0) phase = parent.add(1);
        this.parties = unarrived = parties;
    }

    private void follow() {
        int now = getRoot().phase;
        if (phase == now) return;
        phase = now;
        if (now >= 0) unarrived = parties;
    }

    private int add(int more) {
        for (;;) {
            follow();
            if (more > MOST - parties) throw new IllegalStateException("Attempt to register more than " + MOST + " parties for " + state());
            if (phase < 0) return phase;
            if (parties != 0 && unarrived == 0) {
                // The phase is about to end.
                getRoot().await(phase);
                continue;
            }
            if (parties == 0 && parent != null) {
                int now = parent.add(1);
                if (now < 0) return now;
                phase = now;
            }
            parties += more;
            unarrived += more;
            return phase;
        }
    }

    private int arrive(boolean leaves) {
        follow();
        int now = phase;
        if (now < 0) return now;
        if (unarrived <= 0) throw new IllegalStateException("Attempted arrival of unregistered party for " + state());
        unarrived--;
        if (leaves) parties--;
        if (unarrived != 0) return now;
        if (parent != null) return parent.arrive(parties == 0);
        advance();
        return now;
    }

    /** Only for the getRoot(). Gives the phase that comes next. */
    private int advance() {
        int now = phase;
        boolean ends = onAdvance(now, parties);
        int next = now + 1 & Integer.MAX_VALUE;
        if (phase != now) return phase;
        if (!ends) unarrived = parties;
        phase = ends ? next | Integer.MIN_VALUE : next;
        release();
        return next;
    }

    private void release() {
        while (waiting.size() != 0) waiting.poll(true).finish();
    }

    public int register() {
        return add(1);
    }

    public int bulkRegister(int parties) {
        if (parties < 0) throw new IllegalArgumentException();
        return parties == 0 ? getPhase() : add(parties);
    }

    public int arrive() {
        return arrive(false);
    }

    public int arriveAndDeregister() {
        return arrive(true);
    }

    public int arriveAndAwaitAdvance() {
        follow();
        int now = phase;
        if (now < 0) return now;
        if (unarrived <= 0) throw new IllegalStateException("Attempted arrival of unregistered party for " + state());
        if (--unarrived != 0) return getRoot().await(now);
        return parent != null ? parent.arriveAndAwaitAdvance() : advance();
    }

    /** Only for the getRoot(). An interruption stays for later. */
    private int await(int phase) {
        boolean interrupted = false;
        while (this.phase == phase) {
            try {
                await(phase, -1);
            } catch (InterruptedException e) {
                interrupted = true;
            }
        }
        if (interrupted) Thread.currentThread().interrupt();
        return this.phase;
    }

    private void await(int phase, long nanos) throws InterruptedException {
        if (this.phase != phase) return;
        if (Thread.interrupted()) throw new InterruptedException();
        Want<Phaser> it = new Want<>(null, true);
        it.await(waiting, waiting.addLast(it), this, nanos);
    }

    public int awaitAdvance(int phase) {
        follow();
        if (phase < 0) return phase;
        return this.phase == phase ? getRoot().await(phase) : this.phase;
    }

    public int awaitAdvanceInterruptibly(int phase) throws InterruptedException {
        follow();
        if (phase < 0) return phase;
        getRoot().await(phase, -1);
        return getRoot().phase;
    }

    public int awaitAdvanceInterruptibly(int phase, long timeout, TimeUnit unit) throws InterruptedException, TimeoutException {
        long nanos = Blocking.nanos(timeout, unit);
        follow();
        if (phase < 0) return phase;
        getRoot().await(phase, nanos);
        if (getRoot().phase == phase) throw new TimeoutException();
        return getRoot().phase;
    }

    public void forceTermination() {
        Phaser root = getRoot();
        root.phase |= Integer.MIN_VALUE;
        root.release();
    }

    public final int getPhase() {
        return getRoot().phase;
    }

    public int getRegisteredParties() {
        return parties;
    }

    public int getArrivedParties() {
        follow();
        return parties - unarrived;
    }

    public int getUnarrivedParties() {
        follow();
        return unarrived;
    }

    public Phaser getParent() {
        return parent;
    }

    public Phaser getRoot() {
        return top == null ? this : top;
    }

    public boolean isTerminated() {
        return getRoot().phase < 0;
    }

    protected boolean onAdvance(int phase, int registeredParties) {
        return registeredParties == 0;
    }

    private String state() {
        return super.toString() + "[phase = " + phase + " parties = " + parties + " arrived = " + (parties - unarrived) + "]";
    }

    public String toString() {
        follow();
        return state();
    }
}
