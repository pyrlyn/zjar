package jdk.internal.net.http;

import java.io.IOException;
import java.net.http.HttpTimeoutException;
import java.util.concurrent.Flow;

/** What others may do to an exchange: ask for more of the body, stop it. It knows neither the result nor who takes the body. */
final class Control implements Flow.Subscription {
    private long asked;
    private boolean cancelled;
    private Throwable why;
    private Wire wire;
    private Upload upload;

    /** The first reason is the one that counts. */
    void stop(Throwable reason) {
        Upload waits;
        synchronized (this) {
            if (why == null) why = reason;
            if (wire != null) wire.close();
            waits = upload;
            notifyAll();
        }
        if (waits != null) waits.wake();
    }

    /** The time of the request is over. */
    void late() {
        boolean connects;
        synchronized (this) {
            connects = wire != null && !wire.connected;
        }
        stop(connects ? Wire.late() : new HttpTimeoutException("request timed out"));
    }

    /** Its thread waits for this now, or for none. */
    synchronized void waits(Upload upload) {
        this.upload = upload;
    }

    /** With this connection now, or with none. */
    synchronized void on(Wire wire) throws Throwable {
        this.wire = wire;
        if (wire != null && why != null) {
            wire.close();
            throw why;
        }
    }

    synchronized Throwable why() {
        return why;
    }

    public synchronized void request(long n) {
        if (n <= 0) {
            if (why == null) why = new IllegalArgumentException("non-positive subscription request");
        } else {
            asked += n;
            if (asked < 0) asked = Long.MAX_VALUE;
        }
        notifyAll();
    }

    public synchronized void cancel() {
        cancelled = true;
        if (wire != null) wire.close();
        notifyAll();
    }

    synchronized boolean cancelled() {
        return cancelled;
    }

    /** Waits until something more is wanted. False if nothing is any more. */
    synchronized boolean wanted() throws Throwable {
        while (asked == 0 && !cancelled && why == null) wait();
        if (cancelled) return false;
        if (why != null) throw why;
        if (asked != Long.MAX_VALUE) asked--;
        return true;
    }

    /** `e`, or the reason why it came to that. */
    synchronized Throwable reason(Throwable e) {
        return why != null && e instanceof IOException ? why : e;
    }
}
