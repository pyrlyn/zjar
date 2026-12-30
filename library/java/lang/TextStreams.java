package java.lang;

import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.PrimitiveIterator;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

/** The streams of a String, of a StringBuilder and of a CharSequence of the program, and how two are compared. */
final class TextStreams {
    private TextStreams() {}

    @SuppressWarnings("unchecked")
    static int compare(CharSequence cs1, CharSequence cs2) {
        if (Objects.requireNonNull(cs1) == Objects.requireNonNull(cs2)) return 0;
        if (cs1.getClass() == cs2.getClass() && cs1 instanceof Comparable) return ((Comparable<Object>) cs1).compareTo(cs2);
        int shorter = Math.min(cs1.length(), cs2.length());
        for (int i = 0; i < shorter; i++) {
            char a = cs1.charAt(i);
            char b = cs2.charAt(i);
            if (a != b) return a - b;
        }
        return cs1.length() - cs2.length();
    }

    static IntStream chars(String text) {
        return StreamSupport.intStream(new Units(text, 0, text.length(), Spliterator.IMMUTABLE), false);
    }

    static IntStream codePoints(String text) {
        return StreamSupport.intStream(characters(text, Spliterator.IMMUTABLE), false);
    }

    static Stream<String> lines(String text) {
        return StreamSupport.stream(new Lines(text, 0, text.length()), false);
    }

    /** It is read when the last operation starts. */
    static IntStream charsLate(CharSequence builder) {
        return StreamSupport.intStream(() -> new Units(builder.toString(), 0, builder.length(), 0), Units.KNOWN, false);
    }

    static IntStream codePointsLate(CharSequence builder) {
        return StreamSupport.intStream(() -> characters(builder.toString(), 0), Spliterator.ORDERED, false);
    }

    static IntStream charsOf(CharSequence text) {
        return StreamSupport.intStream(() -> Spliterators.spliterator(new Each(text, false), text.length(), Spliterator.ORDERED), Units.KNOWN, false);
    }

    static IntStream codePointsOf(CharSequence text) {
        return StreamSupport.intStream(() -> Spliterators.spliteratorUnknownSize(new Each(text, true), Spliterator.ORDERED), Spliterator.ORDERED, false);
    }

    /** The number of characters is known only if Java keeps the text in bytes. */
    private static Spliterator.OfInt characters(String text, int more) {
        for (int i = 0; i < text.length(); i++) if (text.charAt(i) > 0xff) return new Characters(text, 0, text.length(), more);
        return new Units(text, 0, text.length(), more);
    }

    private static class Units implements Spliterator.OfInt {
        static final int KNOWN = ORDERED | SIZED | SUBSIZED;
        final String text;
        int next;
        final int end;
        final int characteristics;

        Units(String text, int next, int end, int more) {
            this.text = text;
            this.next = next;
            this.end = end;
            characteristics = KNOWN | more;
        }

        public Spliterator.OfInt trySplit() {
            int first = next;
            int middle = first + end >>> 1;
            if (first >= middle) return null;
            next = middle;
            return new Units(text, first, middle, characteristics);
        }

        public boolean tryAdvance(IntConsumer action) {
            Objects.requireNonNull(action);
            if (next >= end) return false;
            action.accept(text.charAt(next++));
            return true;
        }

        public void forEachRemaining(IntConsumer action) {
            Objects.requireNonNull(action);
            int from = next;
            next = end;
            while (from < end) action.accept(text.charAt(from++));
        }

        public long estimateSize() {
            return end - next;
        }

        public int characteristics() {
            return characteristics;
        }
    }

    private static final class Characters implements Spliterator.OfInt {
        private final String text;
        private int next;
        private final int end;
        private final int more;

        Characters(String text, int next, int end, int more) {
            this.text = text;
            this.next = next;
            this.end = end;
            this.more = more;
        }

        public Spliterator.OfInt trySplit() {
            int first = next;
            int middle = first + end >>> 1;
            if (first >= middle) return null;
            if (Character.isLowSurrogate(text.charAt(middle)) && Character.isHighSurrogate(text.charAt(middle - 1)) && --middle == first) return null;
            next = middle;
            return new Characters(text, first, middle, more);
        }

        public boolean tryAdvance(IntConsumer action) {
            Objects.requireNonNull(action);
            if (next >= end) return false;
            char unit = text.charAt(next++);
            if (Character.isHighSurrogate(unit) && next < end && Character.isLowSurrogate(text.charAt(next))) action.accept(Character.toCodePoint(unit, text.charAt(next++)));
            else action.accept(unit);
            return true;
        }

        public long estimateSize() {
            return end - next;
        }

        public int characteristics() {
            return ORDERED | more;
        }
    }

    /** Asks the sequence for each unit when it is wanted. */
    private static final class Each implements PrimitiveIterator.OfInt {
        private final CharSequence text;
        private final boolean pairs;
        private int next;

        Each(CharSequence text, boolean pairs) {
            this.text = text;
            this.pairs = pairs;
        }

        public boolean hasNext() {
            return next < text.length();
        }

        public int nextInt() {
            int length = text.length();
            if (next >= length) throw new NoSuchElementException();
            char unit = text.charAt(next++);
            if (!pairs || !Character.isHighSurrogate(unit) || next >= length) return unit;
            char second = text.charAt(next);
            if (!Character.isLowSurrogate(second)) return unit;
            next++;
            return Character.toCodePoint(unit, second);
        }
    }

    private static final class Lines implements Spliterator<String> {
        private final String text;
        private int next;
        private final int end;

        Lines(String text, int next, int end) {
            this.text = text;
            this.next = next;
            this.end = end;
        }

        private int endOfLine(int from) {
            while (from < end && text.charAt(from) != '\n' && text.charAt(from) != '\r') from++;
            return from;
        }

        private int afterLine(int at) {
            if (at < end && text.charAt(at++) == '\r' && at < end && text.charAt(at) == '\n') at++;
            return at;
        }

        public boolean tryAdvance(Consumer<? super String> action) {
            Objects.requireNonNull(action);
            if (next == end) return false;
            int first = next;
            int last = endOfLine(first);
            next = afterLine(last);
            action.accept(text.substring(first, last));
            return true;
        }

        public Spliterator<String> trySplit() {
            int first = next;
            int middle = afterLine(endOfLine(first + end >>> 1));
            if (middle >= end) return null;
            next = middle;
            return new Lines(text, first, middle);
        }

        public long estimateSize() {
            return end - next + 1;
        }

        public int characteristics() {
            return ORDERED | IMMUTABLE | NONNULL;
        }
    }
}
