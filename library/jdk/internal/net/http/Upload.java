package jdk.internal.net.http;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayDeque;
import java.util.concurrent.Flow;

/** Takes the body of a request from its publisher, for the thread that writes it. */
final class Upload implements Flow.Subscriber<ByteBuffer> {
    /** Null after the end, so nothing is held in a circle. */
    private Flow.Subscription subscription;
    private final ArrayDeque<ByteBuffer> waiting = new ArrayDeque<>();
    private Throwable error;
    private boolean ended;

    public synchronized void onSubscribe(Flow.Subscription subscription) {
        if (this.subscription != null || ended) {
            subscription.cancel();
            return;
        }
        this.subscription = subscription;
        notifyAll();
    }

    public synchronized void onNext(ByteBuffer item) {
        if (!ended) waiting.add(java.util.Objects.requireNonNull(item));
        notifyAll();
    }

    public synchronized void onError(Throwable throwable) {
        error = java.util.Objects.requireNonNull(throwable);
        end();
    }

    public synchronized void onComplete() {
        end();
    }

    private void end() {
        ended = true;
        subscription = null;
        notifyAll();
    }

    /** Another thread stopped the exchange. */
    synchronized void wake() {
        notifyAll();
    }

    /** Null when there is nothing to ask any more. */
    synchronized Flow.Subscription subscription(Control control) throws Throwable {
        while (subscription == null && !ended) await(control);
        return subscription;
    }

    /** Null at the end. */
    synchronized ByteBuffer next(Control control) throws Throwable {
        while (waiting.isEmpty() && !ended) await(control);
        if (!waiting.isEmpty()) return waiting.remove();
        if (error != null) throw error;
        return null;
    }

    private void await(Control control) throws Throwable {
        Throwable why = control.why();
        if (why != null) throw why;
        wait();
    }

    /** Nothing more is wanted. */
    void cancel() {
        Flow.Subscription its;
        synchronized (this) {
            its = subscription;
            waiting.clear();
            end();
        }
        if (its != null) its.cancel();
    }

    /** What the publisher gives must be as long as it said. */
    static final class Count {
        private final long length;
        private long got;

        Count(long length) {
            this.length = length;
        }

        void add(int more) throws IOException {
            got += more;
            if (length >= 0 && got > length) throw new IOException("Too many bytes in request body. Expected: " + length + ", got: " + got);
        }

        void end() throws IOException {
            if (length >= 0 && got < length) throw new IOException("Too few bytes returned by the publisher (" + got + "/" + length + ")");
        }
    }
}
