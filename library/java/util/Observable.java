package java.util;

@Deprecated(since = "9")
@SuppressWarnings("deprecation")
public class Observable {
    private final Vector<Observer> observers = new Vector<>();
    private boolean changed;

    public Observable() {
    }

    public synchronized void addObserver(Observer o) {
        if (o == null) throw new NullPointerException();
        if (!observers.contains(o)) observers.add(o);
    }

    public synchronized void deleteObserver(Observer o) {
        observers.remove(o);
    }

    public void notifyObservers() {
        notifyObservers(null);
    }

    /** The last one that came is told first, and without the lock. */
    public void notifyObservers(Object arg) {
        Object[] all;
        synchronized (this) {
            if (!changed) return;
            all = observers.toArray();
            clearChanged();
        }
        for (int i = all.length - 1; i >= 0; i--) ((Observer) all[i]).update(this, arg);
    }

    public synchronized void deleteObservers() {
        observers.clear();
    }

    protected synchronized void setChanged() {
        changed = true;
    }

    protected synchronized void clearChanged() {
        changed = false;
    }

    public synchronized boolean hasChanged() {
        return changed;
    }

    public synchronized int countObservers() {
        return observers.size();
    }
}
