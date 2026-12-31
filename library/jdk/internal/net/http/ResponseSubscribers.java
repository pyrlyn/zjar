package jdk.internal.net.http;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.net.http.HttpResponse.BodySubscriber;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Flow;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Stream;

/** What takes the body of an answer. */
public final class ResponseSubscribers {
    private ResponseSubscribers() {}

    private abstract static class Taker<T> implements BodySubscriber<T> {
        final CompletableFuture<T> result = new CompletableFuture<>();
        Flow.Subscription from;

        /** How many parts to ask for at the begin. */
        abstract long begin();

        public void onSubscribe(Flow.Subscription subscription) {
            Objects.requireNonNull(subscription);
            if (from != null) {
                subscription.cancel();
                return;
            }
            from = subscription;
            subscription.request(begin());
        }

        public void onError(Throwable throwable) {
            result.completeExceptionally(Objects.requireNonNull(throwable));
        }

        public CompletionStage<T> getBody() {
            return result;
        }
    }

    public static <T> BodySubscriber<T> nothing(T value) {
        return new Taker<T>() {
            long begin() {
                return Long.MAX_VALUE;
            }

            public void onNext(List<ByteBuffer> item) {
                Objects.requireNonNull(item);
            }

            public void onComplete() {
                result.complete(value);
            }
        };
    }

    public static <T> BodySubscriber<T> all(Function<byte[], T> finisher) {
        return new Taker<T>() {
            private final List<ByteBuffer> all = new ArrayList<>();

            long begin() {
                return Long.MAX_VALUE;
            }

            public void onNext(List<ByteBuffer> item) {
                all.addAll(item);
            }

            public void onError(Throwable throwable) {
                all.clear();
                super.onError(throwable);
            }

            public void onComplete() {
                int length = 0;
                for (ByteBuffer one : all) length = Math.addExact(length, one.remaining());
                byte[] bytes = new byte[length];
                int at = 0;
                for (ByteBuffer one : all) {
                    int count = one.remaining();
                    one.get(bytes, at, count);
                    at += count;
                }
                all.clear();
                try {
                    result.complete(finisher.apply(bytes));
                } catch (Throwable e) {
                    result.completeExceptionally(e);
                }
            }
        };
    }

    public static BodySubscriber<Void> each(Consumer<Optional<byte[]>> consumer) {
        Objects.requireNonNull(consumer);
        return new Taker<Void>() {
            long begin() {
                return 1;
            }

            public void onNext(List<ByteBuffer> item) {
                for (ByteBuffer one : item) {
                    byte[] bytes = new byte[one.remaining()];
                    one.get(bytes);
                    consumer.accept(Optional.of(bytes));
                }
                from.request(1);
            }

            public void onComplete() {
                consumer.accept(Optional.empty());
                result.complete(null);
            }
        };
    }

    private static final class ToFile extends Taker<Path> {
        private final Path file;
        private final List<OpenOption> options;
        private FileChannel out;

        ToFile(Path file, List<OpenOption> options) {
            this.file = file;
            this.options = options;
        }

        long begin() {
            return 1;
        }

        @Override
        public void onSubscribe(Flow.Subscription subscription) {
            if (from == null) {
                try {
                    out = FileChannel.open(file, Set.copyOf(options));
                } catch (IOException | RuntimeException e) {
                    result.completeExceptionally(e);
                    from = subscription;
                    subscription.cancel();
                    return;
                }
            }
            super.onSubscribe(subscription);
        }

        private void close() {
            try {
                if (out != null) out.close();
            } catch (IOException e) {
                // It was not good for anything any more.
            }
        }

        public void onNext(List<ByteBuffer> item) {
            try {
                for (ByteBuffer one : item) while (one.hasRemaining()) out.write(one);
            } catch (IOException | RuntimeException e) {
                close();
                from.cancel();
                result.completeExceptionally(e);
                return;
            }
            from.request(1);
        }

        @Override
        public void onError(Throwable throwable) {
            super.onError(throwable);
            close();
        }

        public void onComplete() {
            try {
                out.close();
                result.complete(file);
            } catch (IOException e) {
                result.completeExceptionally(e);
            }
        }
    }

    public static BodySubscriber<Path> toFile(Path file, List<OpenOption> options) {
        return new ToFile(file, options);
    }

    /** The other end of a body: the thread of the exchange fills it. */
    private static final class In extends InputStream {
        private final ArrayDeque<ByteBuffer> waiting = new ArrayDeque<>();
        private Flow.Subscription from;
        private boolean ended;
        private boolean closed;
        private Throwable error;

        synchronized void begin(Flow.Subscription subscription) {
            if (closed || from != null) {
                subscription.cancel();
                return;
            }
            from = subscription;
            // One to read and one that comes meanwhile.
            subscription.request(2);
        }

        synchronized void add(List<ByteBuffer> item) {
            if (closed) return;
            waiting.addAll(item);
            notifyAll();
        }

        synchronized void end(Throwable error) {
            this.error = error;
            ended = true;
            notifyAll();
        }

        public int read() throws IOException {
            byte[] one = new byte[1];
            return read(one, 0, 1) < 0 ? -1 : one[0] & 0xFF;
        }

        @Override
        public synchronized int read(byte[] b, int off, int len) throws IOException {
            Objects.checkFromIndexSize(off, len, b.length);
            if (len == 0) return 0;
            for (;;) {
                if (closed) throw new IOException("closed");
                ByteBuffer first = waiting.peek();
                if (first != null && first.hasRemaining()) {
                    int count = Math.min(len, first.remaining());
                    first.get(b, off, count);
                    return count;
                }
                if (first != null) {
                    waiting.remove();
                    from.request(1);
                    continue;
                }
                if (error != null) throw new IOException("closed", error);
                if (ended) return -1;
                try {
                    wait();
                } catch (InterruptedException e) {
                    close();
                    Thread.currentThread().interrupt();
                    throw new IOException(e);
                }
            }
        }

        @Override
        public synchronized int available() throws IOException {
            if (closed) throw new IOException("closed");
            ByteBuffer first = waiting.peek();
            return first == null ? 0 : first.remaining();
        }

        @Override
        public synchronized void close() throws IOException {
            if (closed) return;
            closed = true;
            waiting.clear();
            if (from != null) from.cancel();
            notifyAll();
        }
    }

    /** The result is there before the body. */
    private static final class ToStream<T> implements BodySubscriber<T> {
        private final In in = new In();
        private final CompletableFuture<T> result;

        ToStream(Function<InputStream, T> made) {
            result = CompletableFuture.completedFuture(made.apply(in));
        }

        public void onSubscribe(Flow.Subscription subscription) {
            in.begin(Objects.requireNonNull(subscription));
        }

        public void onNext(List<ByteBuffer> item) {
            in.add(item);
        }

        public void onError(Throwable throwable) {
            in.end(Objects.requireNonNull(throwable));
        }

        public void onComplete() {
            in.end(null);
        }

        public CompletionStage<T> getBody() {
            return result;
        }
    }

    public static BodySubscriber<InputStream> stream() {
        return new ToStream<InputStream>(in -> in);
    }

    public static BodySubscriber<Stream<String>> lines(Charset charset) {
        Objects.requireNonNull(charset);
        return new ToStream<Stream<String>>(in -> new BufferedReader(new InputStreamReader(in, charset)).lines().onClose(() -> {
            try {
                in.close();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }));
    }

    /** Waits for the one subscriber that the program gives it. */
    private static final class Relay implements Flow.Publisher<List<ByteBuffer>> {
        private Flow.Subscription from;
        /** Null after the end, so nothing is held in a circle. */
        private Flow.Subscriber<? super List<ByteBuffer>> to;
        private boolean taken;
        private boolean ended;
        private Throwable error;

        void begin(Flow.Subscription subscription) {
            Flow.Subscriber<? super List<ByteBuffer>> its;
            synchronized (this) {
                from = subscription;
                its = to;
            }
            if (its != null) start(its);
        }

        /** With a subscription and a subscriber. */
        private void start(Flow.Subscriber<? super List<ByteBuffer>> its) {
            its.onSubscribe(from);
            boolean end;
            synchronized (this) {
                end = ended;
            }
            if (end) finish(its);
        }

        private void finish(Flow.Subscriber<? super List<ByteBuffer>> its) {
            synchronized (this) {
                if (to == null) return;
                to = null;
            }
            if (error != null) {
                its.onError(error);
            } else {
                its.onComplete();
            }
        }

        void add(List<ByteBuffer> item) {
            to.onNext(item);
        }

        void end(Throwable error) {
            Flow.Subscriber<? super List<ByteBuffer>> its;
            synchronized (this) {
                this.error = error;
                ended = true;
                its = to;
            }
            if (its != null) finish(its);
        }

        public void subscribe(Flow.Subscriber<? super List<ByteBuffer>> subscriber) {
            Objects.requireNonNull(subscriber);
            boolean second;
            boolean ready;
            synchronized (this) {
                second = taken;
                taken = true;
                if (!second) to = subscriber;
                ready = from != null;
            }
            if (second) {
                subscriber.onSubscribe(new Flow.Subscription() {
                    public void request(long n) {}

                    public void cancel() {}
                });
                subscriber.onError(new IllegalStateException("This publisher has already one subscriber"));
            } else if (ready) {
                start(subscriber);
            }
        }
    }

    public static BodySubscriber<Flow.Publisher<List<ByteBuffer>>> publisher() {
        Relay relay = new Relay();
        CompletableFuture<Flow.Publisher<List<ByteBuffer>>> result = CompletableFuture.completedFuture(relay);
        return new BodySubscriber<>() {
            public void onSubscribe(Flow.Subscription subscription) {
                relay.begin(Objects.requireNonNull(subscription));
            }

            public void onNext(List<ByteBuffer> item) {
                relay.add(item);
            }

            public void onError(Throwable throwable) {
                relay.end(Objects.requireNonNull(throwable));
            }

            public void onComplete() {
                relay.end(null);
            }

            public CompletionStage<Flow.Publisher<List<ByteBuffer>>> getBody() {
                return result;
            }
        };
    }

    public static <S extends Flow.Subscriber<? super List<ByteBuffer>>, T> BodySubscriber<T> of(S subscriber, Function<? super S, ? extends T> finisher) {
        Objects.requireNonNull(subscriber);
        Objects.requireNonNull(finisher);
        CompletableFuture<T> result = new CompletableFuture<>();
        return new BodySubscriber<T>() {
            public void onSubscribe(Flow.Subscription subscription) {
                subscriber.onSubscribe(subscription);
            }

            public void onNext(List<ByteBuffer> item) {
                subscriber.onNext(item);
            }

            public void onError(Throwable throwable) {
                try {
                    subscriber.onError(throwable);
                } finally {
                    result.completeExceptionally(throwable);
                }
            }

            public void onComplete() {
                try {
                    subscriber.onComplete();
                    result.complete(finisher.apply(subscriber));
                } catch (Throwable e) {
                    result.completeExceptionally(e);
                }
            }

            public CompletionStage<T> getBody() {
                return result;
            }
        };
    }

    /** What the next one asks for. */
    private static final class Ask implements Flow.Subscription {
        /** Null after the end, so nothing is held in a circle. */
        private Through<?, ?> owner;

        Ask(Through<?, ?> owner) {
            this.owner = owner;
        }

        public void request(long n) {
            Through<?, ?> its = owner;
            if (its != null) its.ask(n);
        }

        public void cancel() {
            Through<?, ?> its = owner;
            if (its != null) its.stop();
        }
    }

    /** Gives another subscriber the same bytes in other parts. */
    private abstract static class Through<I, T> implements BodySubscriber<T> {
        final ArrayDeque<I> ready = new ArrayDeque<>();
        private Flow.Subscription from;
        private Ask ask;
        private long asked;
        /** Whether a part was asked for that has not come yet. */
        private boolean waits;
        private boolean busy;
        private boolean ended;
        private boolean over;
        private Throwable error;

        abstract Flow.Subscriber<? super I> to();

        /** Puts what these bytes make complete into `ready`. */
        abstract void take(List<ByteBuffer> item);

        /** Puts the rest there. */
        abstract void rest();

        /** After all, with the problem or null. */
        abstract void finish(Throwable error);

        public void onSubscribe(Flow.Subscription subscription) {
            Objects.requireNonNull(subscription);
            Ask made;
            synchronized (this) {
                made = from == null ? new Ask(this) : null;
                if (made != null) {
                    from = subscription;
                    ask = made;
                }
            }
            if (made == null) {
                subscription.cancel();
            } else {
                to().onSubscribe(made);
            }
        }

        public void onNext(List<ByteBuffer> item) {
            synchronized (this) {
                waits = false;
                if (over) return;
                take(item);
            }
            push();
        }

        public void onError(Throwable throwable) {
            synchronized (this) {
                error = Objects.requireNonNull(throwable);
                ready.clear();
                ended = true;
            }
            push();
        }

        public void onComplete() {
            synchronized (this) {
                rest();
                ended = true;
            }
            push();
        }

        void ask(long n) {
            synchronized (this) {
                if (n <= 0 && error == null) {
                    error = new IllegalArgumentException("non-positive subscription request");
                    ready.clear();
                    ended = true;
                } else {
                    asked = asked + n < 0 ? Long.MAX_VALUE : asked + n;
                }
            }
            push();
        }

        void stop() {
            synchronized (this) {
                over = true;
                ready.clear();
                forget();
            }
            from.cancel();
        }

        private void forget() {
            if (ask != null) ask.owner = null;
            ask = null;
        }

        private void push() {
            synchronized (this) {
                if (busy) return;
                busy = true;
            }
            for (;;) {
                I item = null;
                boolean last = false;
                synchronized (this) {
                    if (over) {
                        busy = false;
                        return;
                    }
                    if (!ready.isEmpty() && asked > 0) {
                        item = ready.remove();
                        if (asked != Long.MAX_VALUE) asked--;
                    } else if (ready.isEmpty() && ended) {
                        over = true;
                        last = true;
                        busy = false;
                        forget();
                    } else if (ready.isEmpty() && asked > 0 && !waits) {
                        waits = true;
                    } else {
                        busy = false;
                        return;
                    }
                }
                if (item != null) {
                    to().onNext(item);
                } else if (last) {
                    try {
                        if (error == null) {
                            to().onComplete();
                        } else {
                            to().onError(error);
                        }
                    } finally {
                        finish(error);
                    }
                    return;
                } else {
                    from.request(1);
                }
            }
        }
    }

    private static final class Lines<S extends Flow.Subscriber<? super String>, T> extends Through<String, T> {
        private final S subscriber;
        private final Function<? super S, ? extends T> finisher;
        private final CompletableFuture<T> result = new CompletableFuture<>();
        private final CharsetDecoder decoder;
        /** What ends a line, or null for all that end one usually. */
        private final String end;
        private final StringBuilder text = new StringBuilder();
        /** The begin of a character. */
        private ByteBuffer left = ByteBuffer.allocate(0);

        Lines(S subscriber, Function<? super S, ? extends T> finisher, Charset charset, String end) {
            this.subscriber = subscriber;
            this.finisher = finisher;
            this.end = end;
            decoder = charset.newDecoder().onMalformedInput(CodingErrorAction.REPLACE).onUnmappableCharacter(CodingErrorAction.REPLACE);
        }

        Flow.Subscriber<? super String> to() {
            return subscriber;
        }

        private void decode(ByteBuffer more, boolean last) {
            ByteBuffer in = more;
            if (left.hasRemaining()) in = ByteBuffer.allocate(left.remaining() + more.remaining()).put(left).put(more).flip();
            CharBuffer out = CharBuffer.allocate((int) (in.remaining() * (double) decoder.maxCharsPerByte()) + 2);
            decoder.decode(in, out, last);
            if (last) decoder.flush(out);
            left = ByteBuffer.allocate(in.remaining()).put(in).flip();
            text.append(out.flip());
        }

        void take(List<ByteBuffer> item) {
            for (ByteBuffer one : item) decode(one, false);
            split(false);
        }

        void rest() {
            decode(ByteBuffer.allocate(0), true);
            split(true);
            if (text.length() > 0) ready.add(text.toString());
        }

        private void split(boolean last) {
            int from = 0;
            for (;;) {
                int at;
                int size = 1;
                if (end != null) {
                    at = text.indexOf(end, from);
                    size = end.length();
                } else {
                    at = from;
                    while (at < text.length() && text.charAt(at) != '\n' && text.charAt(at) != '\r') at++;
                    if (at == text.length()) at = -1;
                    if (at >= 0 && text.charAt(at) == '\r') {
                        // The next bytes may begin with the other half.
                        if (at + 1 == text.length() && !last) at = -1;
                        if (at >= 0 && at + 1 < text.length() && text.charAt(at + 1) == '\n') size = 2;
                    }
                }
                if (at < 0) break;
                ready.add(text.substring(from, at));
                from = at + size;
            }
            text.delete(0, from);
        }

        void finish(Throwable error) {
            if (error != null) {
                result.completeExceptionally(error);
                return;
            }
            try {
                result.complete(finisher.apply(subscriber));
            } catch (Throwable e) {
                result.completeExceptionally(e);
            }
        }

        public CompletionStage<T> getBody() {
            return result;
        }
    }

    public static <S extends Flow.Subscriber<? super String>, T> BodySubscriber<T> lines(S subscriber, Function<? super S, ? extends T> finisher, Charset charset, String end) {
        Objects.requireNonNull(subscriber);
        Objects.requireNonNull(finisher);
        Objects.requireNonNull(charset);
        if (end != null && end.isEmpty()) throw new IllegalArgumentException("empty line separator");
        return new Lines<S, T>(subscriber, finisher, charset, end);
    }

    private static final class Buffering<T> extends Through<List<ByteBuffer>, T> {
        private final BodySubscriber<T> subscriber;
        private final int size;
        private List<ByteBuffer> parts = new ArrayList<>();
        private int count;

        Buffering(BodySubscriber<T> subscriber, int size) {
            this.subscriber = subscriber;
            this.size = size;
        }

        Flow.Subscriber<? super List<ByteBuffer>> to() {
            return subscriber;
        }

        void take(List<ByteBuffer> item) {
            for (ByteBuffer one : item) {
                while (one.hasRemaining()) {
                    int more = Math.min(one.remaining(), size - count);
                    parts.add(one.slice(one.position(), more));
                    one.position(one.position() + more);
                    count += more;
                    if (count == size) rest();
                }
            }
        }

        void rest() {
            if (count > 0) ready.add(List.copyOf(parts));
            parts = new ArrayList<>();
            count = 0;
        }

        void finish(Throwable error) {}

        public CompletionStage<T> getBody() {
            return subscriber.getBody();
        }
    }

    public static <T> BodySubscriber<T> buffering(BodySubscriber<T> subscriber, int size) {
        return new Buffering<T>(Objects.requireNonNull(subscriber), size);
    }

    private static final class Mapping<T, U> implements BodySubscriber<U> {
        private final BodySubscriber<T> subscriber;
        private final Function<? super T, ? extends U> mapper;

        Mapping(BodySubscriber<T> subscriber, Function<? super T, ? extends U> mapper) {
            this.subscriber = subscriber;
            this.mapper = mapper;
        }

        public void onSubscribe(Flow.Subscription subscription) {
            subscriber.onSubscribe(subscription);
        }

        public void onNext(List<ByteBuffer> item) {
            subscriber.onNext(item);
        }

        public void onError(Throwable throwable) {
            subscriber.onError(throwable);
        }

        public void onComplete() {
            subscriber.onComplete();
        }

        public CompletionStage<U> getBody() {
            return subscriber.getBody().thenApply(mapper);
        }
    }

    public static <T, U> BodySubscriber<U> mapping(BodySubscriber<T> subscriber, Function<? super T, ? extends U> mapper) {
        return new Mapping<T, U>(Objects.requireNonNull(subscriber), Objects.requireNonNull(mapper));
    }

    /** Whether to ask for its body can take as long as the body itself: a function of the program may read it. */
    static boolean reads(BodySubscriber<?> one) {
        return one instanceof Mapping || one instanceof Buffering<?> buffering && reads(buffering.subscriber);
    }
}
