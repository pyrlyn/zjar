package java.util.concurrent;

public abstract class CountedCompleter<T> extends ForkJoinTask<T> {
    private static final long serialVersionUID = 1;

    private final CountedCompleter<?> completer;
    private int pending;

    protected CountedCompleter(CountedCompleter<?> completer, int initialPendingCount) {
        this.completer = completer;
        pending = initialPendingCount;
    }

    protected CountedCompleter(CountedCompleter<?> completer) {
        this(completer, 0);
    }

    protected CountedCompleter() {
        this(null, 0);
    }

    public abstract void compute();

    public void onCompletion(CountedCompleter<?> caller) {}

    public boolean onExceptionalCompletion(Throwable ex, CountedCompleter<?> caller) {
        return true;
    }

    public final CountedCompleter<?> getCompleter() {
        return completer;
    }

    public final int getPendingCount() {
        return pending;
    }

    public final void setPendingCount(int count) {
        pending = count;
    }

    public final void addToPendingCount(int delta) {
        pending += delta;
    }

    public final boolean compareAndSetPendingCount(int expected, int count) {
        if (pending != expected) return false;
        pending = count;
        return true;
    }

    public final int decrementPendingCountUnlessZero() {
        return pending == 0 ? 0 : pending--;
    }

    public final CountedCompleter<?> getRoot() {
        CountedCompleter<?> it = this;
        while (it.completer != null) it = it.completer;
        return it;
    }

    private void up(boolean tells) {
        CountedCompleter<?> from = this;
        for (CountedCompleter<?> it = this; it != null; it = it.completer) {
            if (it.pending != 0) {
                it.pending--;
                return;
            }
            if (tells) it.onCompletion(from);
            from = it;
        }
        from.quietlyComplete();
    }

    public final void tryComplete() {
        up(true);
    }

    public final void propagateCompletion() {
        up(false);
    }

    public void complete(T rawResult) {
        setRawResult(rawResult);
        onCompletion(this);
        quietlyComplete();
        if (completer != null) completer.tryComplete();
    }

    public final CountedCompleter<?> firstComplete() {
        if (pending == 0) return this;
        pending--;
        return null;
    }

    public final CountedCompleter<?> nextComplete() {
        if (completer != null) return completer.firstComplete();
        quietlyComplete();
        return null;
    }

    public final void quietlyCompleteRoot() {
        getRoot().quietlyComplete();
    }

    public final void helpComplete(int maxTasks) {
        for (; maxTasks > 0 && !isDone(); maxTasks--) {
            ForkJoinTask<?> next = peekNextLocalTask();
            if (!(next instanceof CountedCompleter)) return;
            CountedCompleter<?> it = (CountedCompleter<?>) next;
            while (it != null && it != this) it = it.completer;
            if (it == null || !next.tryUnfork()) return;
            next.execute();
        }
    }

    void failed(Throwable e) {
        CountedCompleter<?> from = this;
        for (CountedCompleter<?> it = this; it.onExceptionalCompletion(e, from); ) {
            from = it;
            it = it.completer;
            if (it == null || it.isDone() || !it.fail(e)) return;
        }
    }

    protected final boolean exec() {
        compute();
        return false;
    }

    public T getRawResult() {
        return null;
    }

    protected void setRawResult(T t) {}
}
