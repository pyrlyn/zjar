package java.time;

import static java.time.temporal.ChronoField.NANO_OF_SECOND;
import static java.time.temporal.ChronoUnit.*;

import java.io.InvalidObjectException;
import java.io.ObjectInputStream;
import java.io.Serializable;
import java.math.BigInteger;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.time.temporal.Temporal;
import java.time.temporal.TemporalAmount;
import java.time.temporal.TemporalUnit;
import java.time.temporal.UnsupportedTemporalTypeException;
import java.util.List;
import java.util.Objects;

public final class Duration implements TemporalAmount, Comparable<Duration>, Serializable {
    private static final long serialVersionUID = 1;

    private static final long BILLION = 1000_000_000;
    private static final int DAY = 86400;

    public static final Duration ZERO = new Duration(0, 0);

    private final long seconds;
    private final int nanos;

    private Duration(long seconds, int nanos) {
        this.seconds = seconds;
        this.nanos = nanos;
    }

    private static Duration create(long seconds, int nanos) {
        return (seconds | nanos) == 0 ? ZERO : new Duration(seconds, nanos);
    }

    public static Duration ofDays(long days) {
        return create(Math.multiplyExact(days, DAY), 0);
    }

    public static Duration ofHours(long hours) {
        return create(Math.multiplyExact(hours, 3600), 0);
    }

    public static Duration ofMinutes(long minutes) {
        return create(Math.multiplyExact(minutes, 60), 0);
    }

    public static Duration ofSeconds(long seconds) {
        return create(seconds, 0);
    }

    public static Duration ofSeconds(long seconds, long nanoAdjustment) {
        return create(Math.addExact(seconds, Math.floorDiv(nanoAdjustment, BILLION)), (int) Math.floorMod(nanoAdjustment, BILLION));
    }

    public static Duration ofMillis(long millis) {
        return create(Math.floorDiv(millis, 1000), Math.floorMod(millis, 1000) * 1000_000);
    }

    public static Duration ofNanos(long nanos) {
        return create(Math.floorDiv(nanos, BILLION), (int) Math.floorMod(nanos, BILLION));
    }

    public static Duration of(long amount, TemporalUnit unit) {
        return ZERO.plus(amount, unit);
    }

    public static Duration from(TemporalAmount amount) {
        Objects.requireNonNull(amount, "amount");
        Duration sum = ZERO;
        for (TemporalUnit unit : amount.getUnits()) sum = sum.plus(amount.get(unit), unit);
        return sum;
    }

    /** Reads `[+-]P[nD][T[nH][nM][n[.f]S]]`, where each number can have a sign, in upper and lower case. */
    private static final class Reader {
        private static final String NAMES = "DHMS";
        private final CharSequence text;
        private int at;

        Reader(CharSequence text) {
            this.text = text;
        }

        private DateTimeParseException wrong(String what, RuntimeException cause) {
            return new DateTimeParseException("Text cannot be parsed to a Duration" + what, text, 0, cause);
        }

        private char next() {
            return at < text.length() ? text.charAt(at) : 0;
        }

        private boolean take(char upper) {
            char c = next();
            if (c != upper && c != upper + 32) return false;
            at++;
            return true;
        }

        private static boolean digit(char c) {
            return c >= '0' && c <= '9';
        }

        /** Whether a number was there, and the text goes on. */
        private boolean number() {
            if (next() == '-' || next() == '+') at++;
            int first = at;
            while (digit(next())) at++;
            return at > first;
        }

        private long value(int from, int end, int each, String what) {
            try {
                return Math.multiplyExact(Long.parseLong(text.subSequence(from, end).toString()), each);
            } catch (NumberFormatException | ArithmeticException e) {
                throw wrong(": " + what, e);
            }
        }

        Duration read() {
            boolean negate = next() == '-';
            if (negate || next() == '+') at++;
            if (!take('P')) throw wrong("", null);
            // Where each number begins and ends, and the digits after the point.
            int[] from = new int[4];
            int[] end = new int[4];
            int fraction = 0;
            int part = 0;
            boolean any = false;
            boolean time = false;
            while (at < text.length()) {
                if (!time && take('T')) {
                    time = true;
                    any = false;
                    part = 1;
                    continue;
                }
                int first = at;
                if (!number()) throw wrong("", null);
                int last = at;
                if (next() == '.' || next() == ',') {
                    at++;
                    fraction = at;
                    while (digit(next())) at++;
                    if (at - fraction > 9) throw wrong("", null);
                    part = Math.max(part, 3);
                }
                while (part < (time ? 4 : 1) && !take(NAMES.charAt(part))) part++;
                if (part >= (time ? 4 : 1)) throw wrong("", null);
                from[part] = first;
                end[part++] = last;
                any = true;
            }
            if (!any) throw wrong("", null);
            long days = end[0] == 0 ? 0 : value(from[0], end[0], DAY, "days");
            long hours = end[1] == 0 ? 0 : value(from[1], end[1], 3600, "hours");
            long minutes = end[2] == 0 ? 0 : value(from[2], end[2], 60, "minutes");
            long seconds = end[3] == 0 ? 0 : value(from[3], end[3], 1, "seconds");
            int nanos = 0;
            if (fraction > 0) {
                for (int i = 0; i < 9; i++) nanos = nanos * 10 + (fraction + i < at && digit(text.charAt(fraction + i)) ? text.charAt(fraction + i) - '0' : 0);
                if (text.charAt(from[3]) == '-') nanos = -nanos;
            }
            try {
                Duration sum = ofSeconds(Math.addExact(days, Math.addExact(hours, Math.addExact(minutes, seconds))), nanos);
                return negate ? sum.negated() : sum;
            } catch (ArithmeticException e) {
                throw wrong(": overflow", e);
            }
        }
    }

    public static Duration parse(CharSequence text) {
        return new Reader(Objects.requireNonNull(text, "text")).read();
    }

    public static Duration between(Temporal startInclusive, Temporal endExclusive) {
        try {
            return ofNanos(startInclusive.until(endExclusive, NANOS));
        } catch (DateTimeException | ArithmeticException e) {
            long seconds = startInclusive.until(endExclusive, SECONDS);
            long nanos;
            try {
                nanos = endExclusive.getLong(NANO_OF_SECOND) - startInclusive.getLong(NANO_OF_SECOND);
                if (seconds > 0 && nanos < 0) seconds++;
                else if (seconds < 0 && nanos > 0) seconds--;
            } catch (DateTimeException e2) {
                nanos = 0;
            }
            return ofSeconds(seconds, nanos);
        }
    }

    public long get(TemporalUnit unit) {
        if (unit == SECONDS) return seconds;
        if (unit == NANOS) return nanos;
        throw new UnsupportedTemporalTypeException("Unsupported unit: " + unit);
    }

    public List<TemporalUnit> getUnits() {
        return List.of(SECONDS, NANOS);
    }

    public boolean isZero() {
        return (seconds | nanos) == 0;
    }

    public boolean isNegative() {
        return seconds < 0;
    }

    public long getSeconds() {
        return seconds;
    }

    public int getNano() {
        return nanos;
    }

    public Duration withSeconds(long seconds) {
        return create(seconds, nanos);
    }

    public Duration withNanos(int nanoOfSecond) {
        NANO_OF_SECOND.checkValidIntValue(nanoOfSecond);
        return create(seconds, nanoOfSecond);
    }

    public Duration plus(Duration duration) {
        return plus(duration.seconds, duration.nanos);
    }

    public Duration plus(long amountToAdd, TemporalUnit unit) {
        Objects.requireNonNull(unit, "unit");
        if (unit == DAYS) return plus(Math.multiplyExact(amountToAdd, DAY), 0);
        if (unit.isDurationEstimated()) throw new UnsupportedTemporalTypeException("Unit must not have an estimated duration");
        if (amountToAdd == 0) return this;
        if (unit == NANOS) return plusNanos(amountToAdd);
        if (unit == MICROS) return plus(amountToAdd / 1000_000, amountToAdd % 1000_000 * 1000);
        if (unit == MILLIS) return plusMillis(amountToAdd);
        if (unit instanceof ChronoUnit) return plusSeconds(Math.multiplyExact(unit.getDuration().seconds, amountToAdd));
        Duration all = unit.getDuration().multipliedBy(amountToAdd);
        return plusSeconds(all.seconds).plusNanos(all.nanos);
    }

    public Duration plusDays(long daysToAdd) {
        return plus(Math.multiplyExact(daysToAdd, DAY), 0);
    }

    public Duration plusHours(long hoursToAdd) {
        return plus(Math.multiplyExact(hoursToAdd, 3600), 0);
    }

    public Duration plusMinutes(long minutesToAdd) {
        return plus(Math.multiplyExact(minutesToAdd, 60), 0);
    }

    public Duration plusSeconds(long secondsToAdd) {
        return plus(secondsToAdd, 0);
    }

    public Duration plusMillis(long millisToAdd) {
        return plus(millisToAdd / 1000, millisToAdd % 1000 * 1000_000);
    }

    public Duration plusNanos(long nanosToAdd) {
        return plus(0, nanosToAdd);
    }

    private Duration plus(long secondsToAdd, long nanosToAdd) {
        if ((secondsToAdd | nanosToAdd) == 0) return this;
        long sum = Math.addExact(Math.addExact(seconds, secondsToAdd), nanosToAdd / BILLION);
        return ofSeconds(sum, nanos + nanosToAdd % BILLION);
    }

    public Duration minus(Duration duration) {
        if (duration.seconds == Long.MIN_VALUE) return plus(Long.MAX_VALUE, -duration.nanos).plus(1, 0);
        return plus(-duration.seconds, -duration.nanos);
    }

    public Duration minus(long amountToSubtract, TemporalUnit unit) {
        return amountToSubtract == Long.MIN_VALUE ? plus(Long.MAX_VALUE, unit).plus(1, unit) : plus(-amountToSubtract, unit);
    }

    public Duration minusDays(long daysToSubtract) {
        return daysToSubtract == Long.MIN_VALUE ? plusDays(Long.MAX_VALUE).plusDays(1) : plusDays(-daysToSubtract);
    }

    public Duration minusHours(long hoursToSubtract) {
        return hoursToSubtract == Long.MIN_VALUE ? plusHours(Long.MAX_VALUE).plusHours(1) : plusHours(-hoursToSubtract);
    }

    public Duration minusMinutes(long minutesToSubtract) {
        return minutesToSubtract == Long.MIN_VALUE ? plusMinutes(Long.MAX_VALUE).plusMinutes(1) : plusMinutes(-minutesToSubtract);
    }

    public Duration minusSeconds(long secondsToSubtract) {
        return secondsToSubtract == Long.MIN_VALUE ? plusSeconds(Long.MAX_VALUE).plusSeconds(1) : plusSeconds(-secondsToSubtract);
    }

    public Duration minusMillis(long millisToSubtract) {
        return millisToSubtract == Long.MIN_VALUE ? plusMillis(Long.MAX_VALUE).plusMillis(1) : plusMillis(-millisToSubtract);
    }

    public Duration minusNanos(long nanosToSubtract) {
        return nanosToSubtract == Long.MIN_VALUE ? plusNanos(Long.MAX_VALUE).plusNanos(1) : plusNanos(-nanosToSubtract);
    }

    private BigInteger all() {
        return BigInteger.valueOf(seconds).multiply(BigInteger.valueOf(BILLION)).add(BigInteger.valueOf(nanos));
    }

    private static Duration of(BigInteger nanos) {
        BigInteger[] parts = nanos.divideAndRemainder(BigInteger.valueOf(BILLION));
        if (parts[0].bitLength() > 63) throw new ArithmeticException("Exceeds capacity of Duration: " + nanos);
        return ofSeconds(parts[0].longValue(), parts[1].intValue());
    }

    private boolean small(long factor) {
        return (int) factor == factor && (int) seconds == seconds;
    }

    public Duration multipliedBy(long multiplicand) {
        if (multiplicand == 0) return ZERO;
        if (multiplicand == 1) return this;
        if (small(multiplicand)) return ofSeconds(seconds * multiplicand, nanos * multiplicand);
        return of(all().multiply(BigInteger.valueOf(multiplicand)));
    }

    public Duration dividedBy(long divisor) {
        if (divisor == 0) throw new ArithmeticException("Cannot divide by zero");
        if (divisor == 1) return this;
        if (small(divisor)) return ofNanos((seconds * BILLION + nanos) / divisor);
        return of(all().divide(BigInteger.valueOf(divisor)));
    }

    public long dividedBy(Duration divisor) {
        Objects.requireNonNull(divisor, "divisor");
        if (divisor.isZero()) throw new ArithmeticException("Division by zero");
        BigInteger count = all().divide(divisor.all());
        if (count.bitLength() > 63) throw new ArithmeticException("Overflow");
        return count.longValue();
    }

    public Duration negated() {
        return multipliedBy(-1);
    }

    public Duration abs() {
        return isNegative() ? negated() : this;
    }

    public Temporal addTo(Temporal temporal) {
        if (seconds != 0) temporal = temporal.plus(seconds, SECONDS);
        if (nanos != 0) temporal = temporal.plus(nanos, NANOS);
        return temporal;
    }

    public Temporal subtractFrom(Temporal temporal) {
        if (seconds != 0) temporal = temporal.minus(seconds, SECONDS);
        if (nanos != 0) temporal = temporal.minus(nanos, NANOS);
        return temporal;
    }

    public long toDays() {
        return seconds / DAY;
    }

    public long toHours() {
        return seconds / 3600;
    }

    public long toMinutes() {
        return seconds / 60;
    }

    public long toSeconds() {
        return seconds;
    }

    /** A duration below zero is counted from the second above, so that the nearest one to the limit still fits. */
    private long count(int perSecond) {
        int each = (int) (BILLION / perSecond);
        if (seconds >= 0) return Math.addExact(Math.multiplyExact(seconds, (long) perSecond), nanos / each);
        return Math.addExact(Math.multiplyExact(seconds + 1, (long) perSecond), (nanos - BILLION) / each);
    }

    public long toMillis() {
        return count(1000);
    }

    public long toNanos() {
        return count((int) BILLION);
    }

    public long toDaysPart() {
        return seconds / DAY;
    }

    public int toHoursPart() {
        return (int) (toHours() % 24);
    }

    public int toMinutesPart() {
        return (int) (toMinutes() % 60);
    }

    public int toSecondsPart() {
        return (int) (seconds % 60);
    }

    public int toMillisPart() {
        return nanos / 1000_000;
    }

    public int toNanosPart() {
        return nanos;
    }

    public Duration truncatedTo(TemporalUnit unit) {
        Objects.requireNonNull(unit, "unit");
        if (unit == SECONDS && (seconds >= 0 || nanos == 0)) return new Duration(seconds, 0);
        if (unit == NANOS) return this;
        long each = LocalTime.partOfDay(unit);
        long now = seconds % DAY * BILLION + nanos;
        return plusNanos(now / each * each - now);
    }

    public int compareTo(Duration otherDuration) {
        int order = Long.compare(seconds, otherDuration.seconds);
        return order != 0 ? order : nanos - otherDuration.nanos;
    }

    public boolean equals(Object other) {
        return other instanceof Duration && seconds == ((Duration) other).seconds && nanos == ((Duration) other).nanos;
    }

    public int hashCode() {
        return Long.hashCode(seconds) + 51 * nanos;
    }

    public String toString() {
        if (this == ZERO) return "PT0S";
        // The part before the point is the one nearer to zero.
        long whole = seconds < 0 && nanos > 0 ? seconds + 1 : seconds;
        long hours = whole / 3600;
        int minutes = (int) (whole % 3600 / 60);
        int rest = (int) (whole % 60);
        StringBuilder text = new StringBuilder(24).append("PT");
        if (hours != 0) text.append(hours).append('H');
        if (minutes != 0) text.append(minutes).append('M');
        if (rest == 0 && nanos == 0 && text.length() > 2) return text.toString();
        if (seconds < 0 && nanos > 0 && rest == 0) text.append('-');
        text.append(rest);
        if (nanos > 0) {
            int point = text.length();
            text.append(seconds < 0 ? 2 * BILLION - nanos : BILLION + nanos);
            int end = text.length();
            while (text.charAt(end - 1) == '0') end--;
            text.setLength(end);
            text.setCharAt(point, '.');
        }
        return text.append('S').toString();
    }

    private Object writeReplace() {
        return new Ser(Ser.DURATION, this);
    }

    private void readObject(ObjectInputStream s) throws InvalidObjectException {
        throw new InvalidObjectException("Deserialization via serialization delegate");
    }
}
