package jdk.internal.net.http;

import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.http.HttpRequest.BodyPublisher;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Flow;
import java.util.function.Supplier;

/** What gives the body of a request. */
public final class RequestPublishers {
    private static final int SIZE = 16384;

    private RequestPublishers() {}

    /** Where the bytes are. One for each subscriber. */
    private abstract static class Source {
        /** Null at the end. */
        abstract ByteBuffer next() throws Exception;

        void close() {}
    }

    /** Gives what a source has when it is asked for it. */
    private static final class Pull implements Flow.Subscription {
        /** Null after the end, so nothing is held in a circle. */
        private Flow.Subscriber<? super ByteBuffer> subscriber;
        private final Source source;
        private long asked;
        private boolean busy;
        private boolean wrong;
        private ByteBuffer next;

        Pull(Flow.Subscriber<? super ByteBuffer> subscriber, Source source) {
            this.subscriber = subscriber;
            this.source = source;
        }

        public void request(long n) {
            synchronized (this) {
                if (n <= 0) wrong = true;
                asked = asked + n < 0 ? Long.MAX_VALUE : asked + Math.max(n, 0);
                if (busy) return;
                busy = true;
            }
            while (more()) {}
        }

        private synchronized Flow.Subscriber<? super ByteBuffer> end() {
            Flow.Subscriber<? super ByteBuffer> its = subscriber;
            subscriber = null;
            busy = false;
            return its;
        }

        /** One step. False if there is nothing to do now. */
        private boolean more() {
            Throwable error = null;
            try {
                if (wrong) throw new IllegalArgumentException("non-positive subscription request");
                if (next == null) next = source.next();
            } catch (Throwable e) {
                error = e;
            }
            if (error != null || next == null) {
                source.close();
                Flow.Subscriber<? super ByteBuffer> to = end();
                if (to == null) return false;
                if (error != null) {
                    to.onError(error);
                } else {
                    to.onComplete();
                }
                return false;
            }
            Flow.Subscriber<? super ByteBuffer> to;
            ByteBuffer item = next;
            synchronized (this) {
                to = subscriber;
                if (to == null || asked == 0) {
                    busy = false;
                    return false;
                }
                asked--;
                next = null;
            }
            to.onNext(item);
            return true;
        }

        public void cancel() {
            boolean idle;
            synchronized (this) {
                subscriber = null;
                idle = !busy;
            }
            if (idle) source.close();
        }
    }

    /** Gives what several have, one after the other. */
    private static final class Chain implements Flow.Subscription, Flow.Subscriber<ByteBuffer> {
        /** Null after the end, as the next one. */
        private Flow.Subscriber<? super ByteBuffer> subscriber;
        private Flow.Subscription from;
        private final List<BodyPublisher> all;
        private int at;
        private long asked;

        Chain(Flow.Subscriber<? super ByteBuffer> subscriber, List<BodyPublisher> all) {
            this.subscriber = subscriber;
            this.all = all;
        }

        private synchronized Flow.Subscriber<? super ByteBuffer> end() {
            Flow.Subscriber<? super ByteBuffer> its = subscriber;
            subscriber = null;
            from = null;
            return its;
        }

        private void step() {
            if (at < all.size()) {
                all.get(at++).subscribe(this);
                return;
            }
            Flow.Subscriber<? super ByteBuffer> to = end();
            if (to != null) to.onComplete();
        }

        public void onSubscribe(Flow.Subscription subscription) {
            long n;
            synchronized (this) {
                if (subscriber == null) {
                    n = -1;
                } else {
                    from = subscription;
                    n = asked;
                }
            }
            if (n < 0) subscription.cancel();
            if (n > 0) subscription.request(n);
        }

        public void onNext(ByteBuffer item) {
            Flow.Subscriber<? super ByteBuffer> to;
            synchronized (this) {
                to = subscriber;
                if (asked != Long.MAX_VALUE) asked--;
            }
            if (to != null) to.onNext(item);
        }

        public void onError(Throwable throwable) {
            Flow.Subscriber<? super ByteBuffer> to = end();
            if (to != null) to.onError(throwable);
        }

        public void onComplete() {
            synchronized (this) {
                from = null;
            }
            step();
        }

        public void request(long n) {
            Flow.Subscription its;
            synchronized (this) {
                asked = asked + n < 0 ? Long.MAX_VALUE : asked + n;
                its = from;
            }
            if (its != null) its.request(n);
        }

        public void cancel() {
            Flow.Subscription its;
            synchronized (this) {
                its = from;
                end();
                at = all.size();
            }
            if (its != null) its.cancel();
        }
    }

    private abstract static class Pulled implements BodyPublisher {
        private final long length;

        Pulled(long length) {
            this.length = length;
        }

        public long contentLength() {
            return length;
        }

        abstract Source open();

        public void subscribe(Flow.Subscriber<? super ByteBuffer> subscriber) {
            Objects.requireNonNull(subscriber);
            subscriber.onSubscribe(new Pull(subscriber, open()));
        }
    }

    private static final class Of extends Source {
        private final InputStream in;

        /** Null if there is none. */
        Of(InputStream in) {
            this.in = in;
        }

        ByteBuffer next() throws Exception {
            if (in == null) throw new IOException("streamSupplier returned null");
            byte[] bytes = new byte[SIZE];
            try {
                int count = in.read(bytes);
                return count < 0 ? null : ByteBuffer.wrap(bytes, 0, count);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }

        void close() {
            try {
                if (in != null) in.close();
            } catch (IOException e) {
                // All that was needed is read.
            }
        }
    }

    private static final class Fails extends Source {
        private final Exception why;

        Fails(Exception why) {
            this.why = why;
        }

        ByteBuffer next() throws Exception {
            throw why;
        }
    }

    public static BodyPublisher of(byte[] bytes, int offset, int length) {
        return new Pulled(length) {
            Source open() {
                return new Source() {
                    private int at;

                    ByteBuffer next() {
                        if (at == length) return null;
                        int count = Math.min(length - at, SIZE);
                        ByteBuffer part = ByteBuffer.allocate(count).put(bytes, offset + at, count).flip();
                        at += count;
                        return part;
                    }
                };
            }
        };
    }

    public static BodyPublisher of(Iterable<byte[]> all) {
        Objects.requireNonNull(all);
        return new Pulled(-1) {
            Source open() {
                Iterator<byte[]> iterator = all.iterator();
                return new Source() {
                    private byte[] bytes = new byte[0];
                    private int at;

                    ByteBuffer next() {
                        while (at == bytes.length) {
                            if (!iterator.hasNext()) return null;
                            bytes = iterator.next();
                            at = 0;
                        }
                        int count = Math.min(bytes.length - at, SIZE);
                        ByteBuffer part = ByteBuffer.allocate(count).put(bytes, at, count).flip();
                        at += count;
                        return part;
                    }
                };
            }
        };
    }

    public static BodyPublisher of(Supplier<? extends InputStream> streams) {
        Objects.requireNonNull(streams);
        return new Pulled(-1) {
            Source open() {
                return new Of(streams.get());
            }
        };
    }

    public static BodyPublisher of(Path path) throws FileNotFoundException {
        if (Files.notExists(path)) throw new FileNotFoundException(path + " not found");
        long length;
        try {
            length = Files.size(path);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return new Pulled(length) {
            Source open() {
                try {
                    return new Of(new FileInputStream(path.toFile()));
                } catch (IOException e) {
                    return new Fails(new UncheckedIOException(e));
                }
            }
        };
    }

    public static BodyPublisher of(Flow.Publisher<? extends ByteBuffer> publisher, long length) {
        Objects.requireNonNull(publisher);
        return new BodyPublisher() {
            public long contentLength() {
                return length;
            }

            public void subscribe(Flow.Subscriber<? super ByteBuffer> subscriber) {
                publisher.subscribe(subscriber);
            }
        };
    }

    public static BodyPublisher of(List<BodyPublisher> all) {
        if (all.isEmpty()) return of(new byte[0], 0, 0);
        if (all.size() == 1) return all.get(0);
        return new BodyPublisher() {
            public long contentLength() {
                long sum = 0;
                for (BodyPublisher one : all) {
                    long length = one.contentLength();
                    if (length < 0) return -1;
                    sum += length;
                    if (sum < 0) return -1;
                }
                return sum;
            }

            public void subscribe(Flow.Subscriber<? super ByteBuffer> subscriber) {
                Chain chain = new Chain(Objects.requireNonNull(subscriber), all);
                subscriber.onSubscribe(chain);
                chain.step();
            }
        };
    }
}
