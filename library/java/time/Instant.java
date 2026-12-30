package java.time;

import static java.time.temporal.ChronoField.*;
import static java.time.temporal.ChronoUnit.*;

import java.io.InvalidObjectException;
import java.io.ObjectInputStream;
import java.io.Serializable;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoField;
import java.time.temporal.ChronoUnit;
import java.time.temporal.Temporal;
import java.time.temporal.TemporalAccessor;
import java.time.temporal.TemporalAdjuster;
import java.time.temporal.TemporalAmount;
import java.time.temporal.TemporalField;
import java.time.temporal.TemporalQueries;
import java.time.temporal.TemporalQuery;
import java.time.temporal.TemporalUnit;
import java.time.temporal.UnsupportedTemporalTypeException;
import java.time.temporal.ValueRange;
import java.util.Objects;

public final class Instant implements Temporal, TemporalAdjuster, Comparable<Instant>, Serializable {
    private static final long serialVersionUID = 1;

    private static final long BILLION = LocalTime.BILLION;
    private static final long FIRST = -31557014167219200L;
    private static final long LAST = 31556889864403199L;

    public static final Instant EPOCH = new Instant(0, 0);
    public static final Instant MIN = new Instant(FIRST, 0);
    public static final Instant MAX = new Instant(LAST, 999_999_999);

    private final long seconds;
    private final int nanos;

    private Instant(long epochSecond, int nanos) {
        seconds = epochSecond;
        this.nanos = nanos;
    }

    private static Instant create(long seconds, int nanoOfSecond) {
        if ((seconds | nanoOfSecond) == 0) return EPOCH;
        if (seconds < FIRST || seconds > LAST) throw new DateTimeException("Instant exceeds minimum or maximum instant");
        return new Instant(seconds, nanoOfSecond);
    }

    public static Instant now() {
        return Clock.now();
    }

    public static Instant now(Clock clock) {
        Objects.requireNonNull(clock, "clock");
        return clock.instant();
    }

    public static Instant ofEpochSecond(long epochSecond) {
        return create(epochSecond, 0);
    }

    public static Instant ofEpochSecond(long epochSecond, long nanoAdjustment) {
        return create(Math.addExact(epochSecond, Math.floorDiv(nanoAdjustment, BILLION)), (int) Math.floorMod(nanoAdjustment, BILLION));
    }

    public static Instant ofEpochMilli(long epochMilli) {
        return create(Math.floorDiv(epochMilli, 1000), Math.floorMod(epochMilli, 1000) * 1000_000);
    }

    public static Instant from(TemporalAccessor temporal) {
        if (temporal instanceof Instant) return (Instant) temporal;
        Objects.requireNonNull(temporal, "temporal");
        try {
            return ofEpochSecond(temporal.getLong(INSTANT_SECONDS), temporal.get(NANO_OF_SECOND));
        } catch (DateTimeException e) {
            throw LocalDate.unable("Instant", temporal, e);
        }
    }

    public static Instant parse(CharSequence text) {
        return DateTimeFormatter.ISO_INSTANT.parse(text, Instant::from);
    }

    public boolean isSupported(TemporalField field) {
        if (field instanceof ChronoField) return field == INSTANT_SECONDS || field == NANO_OF_SECOND || field == MICRO_OF_SECOND || field == MILLI_OF_SECOND;
        return field != null && field.isSupportedBy(this);
    }

    public boolean isSupported(TemporalUnit unit) {
        return unit instanceof ChronoUnit ? unit.isTimeBased() || unit == DAYS : unit != null && unit.isSupportedBy(this);
    }

    public ValueRange range(TemporalField field) {
        return Temporal.super.range(field);
    }

    public int get(TemporalField field) {
        if (!(field instanceof ChronoField)) return range(field).checkValidIntValue(field.getFrom(this), field);
        if (field == INSTANT_SECONDS) throw new UnsupportedTemporalTypeException("Unsupported field: " + field);
        return (int) getLong(field);
    }

    public long getLong(TemporalField field) {
        if (!(field instanceof ChronoField)) return field.getFrom(this);
        if (field == NANO_OF_SECOND) return nanos;
        if (field == MICRO_OF_SECOND) return nanos / 1000;
        if (field == MILLI_OF_SECOND) return nanos / 1000_000;
        if (field == INSTANT_SECONDS) return seconds;
        throw new UnsupportedTemporalTypeException("Unsupported field: " + field);
    }

    public long getEpochSecond() {
        return seconds;
    }

    public int getNano() {
        return nanos;
    }

    public Instant with(TemporalAdjuster adjuster) {
        return (Instant) adjuster.adjustInto(this);
    }

    public Instant with(TemporalField field, long newValue) {
        if (!(field instanceof ChronoField)) return field.adjustInto(this, newValue);
        ((ChronoField) field).checkValidValue(newValue);
        if (field == INSTANT_SECONDS) return newValue == seconds ? this : create(newValue, nanos);
        if (field != NANO_OF_SECOND && field != MICRO_OF_SECOND && field != MILLI_OF_SECOND) throw new UnsupportedTemporalTypeException("Unsupported field: " + field);
        int next = (int) newValue * (field == NANO_OF_SECOND ? 1 : field == MICRO_OF_SECOND ? 1000 : 1000_000);
        return next == nanos ? this : create(seconds, next);
    }

    public Instant truncatedTo(TemporalUnit unit) {
        if (unit == NANOS) return this;
        long each = LocalTime.partOfDay(unit);
        long now = seconds % 86400 * BILLION + nanos;
        return plusNanos(Math.floorDiv(now, each) * each - now);
    }

    public Instant plus(TemporalAmount amountToAdd) {
        return (Instant) amountToAdd.addTo(this);
    }

    public Instant plus(long amountToAdd, TemporalUnit unit) {
        if (!(unit instanceof ChronoUnit)) return unit.addTo(this, amountToAdd);
        switch ((ChronoUnit) unit) {
            case NANOS:
                return plusNanos(amountToAdd);
            case MICROS:
                return plus(amountToAdd / 1000_000, amountToAdd % 1000_000 * 1000);
            case MILLIS:
                return plusMillis(amountToAdd);
            case SECONDS:
                return plusSeconds(amountToAdd);
            case MINUTES:
            case HOURS:
            case HALF_DAYS:
            case DAYS:
                return plusSeconds(Math.multiplyExact(amountToAdd, unit.getDuration().getSeconds()));
            default:
                throw new UnsupportedTemporalTypeException("Unsupported unit: " + unit);
        }
    }

    public Instant plusSeconds(long secondsToAdd) {
        return plus(secondsToAdd, 0);
    }

    public Instant plusMillis(long millisToAdd) {
        return plus(millisToAdd / 1000, millisToAdd % 1000 * 1000_000);
    }

    public Instant plusNanos(long nanosToAdd) {
        return plus(0, nanosToAdd);
    }

    private Instant plus(long secondsToAdd, long nanosToAdd) {
        if ((secondsToAdd | nanosToAdd) == 0) return this;
        long sum = Math.addExact(Math.addExact(seconds, secondsToAdd), nanosToAdd / BILLION);
        return ofEpochSecond(sum, nanos + nanosToAdd % BILLION);
    }

    public Instant minus(TemporalAmount amountToSubtract) {
        return (Instant) amountToSubtract.subtractFrom(this);
    }

    public Instant minus(long amountToSubtract, TemporalUnit unit) {
        return amountToSubtract == Long.MIN_VALUE ? plus(Long.MAX_VALUE, unit).plus(1, unit) : plus(-amountToSubtract, unit);
    }

    public Instant minusSeconds(long secondsToSubtract) {
        return secondsToSubtract == Long.MIN_VALUE ? plusSeconds(Long.MAX_VALUE).plusSeconds(1) : plusSeconds(-secondsToSubtract);
    }

    public Instant minusMillis(long millisToSubtract) {
        return millisToSubtract == Long.MIN_VALUE ? plusMillis(Long.MAX_VALUE).plusMillis(1) : plusMillis(-millisToSubtract);
    }

    public Instant minusNanos(long nanosToSubtract) {
        return nanosToSubtract == Long.MIN_VALUE ? plusNanos(Long.MAX_VALUE).plusNanos(1) : plusNanos(-nanosToSubtract);
    }

    @SuppressWarnings("unchecked")
    public <R> R query(TemporalQuery<R> query) {
        if (query == TemporalQueries.precision()) return (R) NANOS;
        if (query == TemporalQueries.chronology() || query == TemporalQueries.zoneId() || query == TemporalQueries.zone() || query == TemporalQueries.offset() || query == TemporalQueries.localDate() || query == TemporalQueries.localTime()) return null;
        return query.queryFrom(this);
    }

    public Temporal adjustInto(Temporal temporal) {
        return temporal.with(INSTANT_SECONDS, seconds).with(NANO_OF_SECOND, nanos);
    }

    public long until(Temporal endExclusive, TemporalUnit unit) {
        Instant end = from(endExclusive);
        if (!(unit instanceof ChronoUnit)) return unit.between(this, end);
        switch ((ChronoUnit) unit) {
            case NANOS:
                return nanosUntil(end);
            case MICROS:
                return nanosUntil(end) / 1000;
            case MILLIS:
                return Math.subtractExact(end.toEpochMilli(), toEpochMilli());
            case SECONDS:
            case MINUTES:
            case HOURS:
            case HALF_DAYS:
            case DAYS:
                return secondsUntil(end) / unit.getDuration().getSeconds();
            default:
                throw new UnsupportedTemporalTypeException("Unsupported unit: " + unit);
        }
    }

    private long nanosUntil(Instant end) {
        return Math.addExact(Math.multiplyExact(Math.subtractExact(end.seconds, seconds), BILLION), end.nanos - nanos);
    }

    private long secondsUntil(Instant end) {
        long all = Math.subtractExact(end.seconds, seconds);
        int rest = end.nanos - nanos;
        return all > 0 && rest < 0 ? all - 1 : all < 0 && rest > 0 ? all + 1 : all;
    }

    public OffsetDateTime atOffset(ZoneOffset offset) {
        return OffsetDateTime.ofInstant(this, offset);
    }

    public ZonedDateTime atZone(ZoneId zone) {
        return ZonedDateTime.ofInstant(this, zone);
    }

    public long toEpochMilli() {
        if (seconds < 0 && nanos > 0) return Math.addExact(Math.multiplyExact(seconds + 1, 1000), nanos / 1000_000 - 1000);
        return Math.addExact(Math.multiplyExact(seconds, 1000), nanos / 1000_000);
    }

    public int compareTo(Instant otherInstant) {
        int order = Long.compare(seconds, otherInstant.seconds);
        return order != 0 ? order : nanos - otherInstant.nanos;
    }

    public boolean isAfter(Instant otherInstant) {
        return compareTo(otherInstant) > 0;
    }

    public boolean isBefore(Instant otherInstant) {
        return compareTo(otherInstant) < 0;
    }

    public boolean equals(Object other) {
        return other instanceof Instant && seconds == ((Instant) other).seconds && nanos == ((Instant) other).nanos;
    }

    public int hashCode() {
        return Long.hashCode(seconds) + 51 * nanos;
    }

    /** What `DateTimeFormatter.ISO_INSTANT` gives. */
    public String toString() {
        // An instant can be a year before or after the last date, so the years are counted from another one.
        long shift = seconds < 0 ? 400 : -400;
        LocalDateTime there = LocalDateTime.ofEpochSecond(seconds + shift / 400 * 146097 * 86400, nanos, ZoneOffset.UTC);
        StringBuilder text = LocalDate.year(new StringBuilder(30), (int) (there.getYear() - shift));
        String rest = there.withYear(2000).toString();
        text.append(rest, 4, rest.length());
        if (there.getSecond() == 0 && nanos == 0) text.append(":00");
        return text.append('Z').toString();
    }

    private Object writeReplace() {
        return new Ser(Ser.INSTANT, this);
    }

    private void readObject(ObjectInputStream s) throws InvalidObjectException {
        throw new InvalidObjectException("Deserialization via serialization delegate");
    }
}
