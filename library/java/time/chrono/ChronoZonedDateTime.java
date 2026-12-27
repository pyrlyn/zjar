package java.time.chrono;

import static java.time.temporal.ChronoField.*;

import java.io.Serializable;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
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
import java.util.Comparator;
import java.util.Objects;

public interface ChronoZonedDateTime<D extends ChronoLocalDate> extends Temporal, Comparable<ChronoZonedDateTime<?>> {
    static Comparator<ChronoZonedDateTime<?>> timeLineOrder() {
        return (Comparator<ChronoZonedDateTime<?>> & Serializable) (a, b) -> a.order(b);
    }

    static ChronoZonedDateTime<?> from(TemporalAccessor temporal) {
        if (temporal instanceof ChronoZonedDateTime) return (ChronoZonedDateTime<?>) temporal;
        Objects.requireNonNull(temporal, "temporal");
        Chronology chrono = temporal.query(TemporalQueries.chronology());
        if (chrono == null) throw new DateTimeException("Unable to obtain ChronoZonedDateTime from TemporalAccessor: " + temporal.getClass());
        return chrono.zonedDateTime(temporal);
    }

    default ValueRange range(TemporalField field) {
        if (!(field instanceof ChronoField)) return field.rangeRefinedBy(this);
        return field == INSTANT_SECONDS || field == OFFSET_SECONDS ? field.range() : toLocalDateTime().range(field);
    }

    default int get(TemporalField field) {
        if (!(field instanceof ChronoField)) return Temporal.super.get(field);
        if (field == INSTANT_SECONDS) throw new UnsupportedTemporalTypeException("Invalid field 'InstantSeconds' for get() method, use getLong() instead");
        return field == OFFSET_SECONDS ? getOffset().getTotalSeconds() : toLocalDateTime().get(field);
    }

    default long getLong(TemporalField field) {
        if (!(field instanceof ChronoField)) return field.getFrom(this);
        if (field == INSTANT_SECONDS) return toEpochSecond();
        return field == OFFSET_SECONDS ? getOffset().getTotalSeconds() : toLocalDateTime().getLong(field);
    }

    default D toLocalDate() {
        return toLocalDateTime().toLocalDate();
    }

    default LocalTime toLocalTime() {
        return toLocalDateTime().toLocalTime();
    }

    ChronoLocalDateTime<D> toLocalDateTime();

    default Chronology getChronology() {
        return toLocalDate().getChronology();
    }

    ZoneOffset getOffset();

    ZoneId getZone();

    ChronoZonedDateTime<D> withEarlierOffsetAtOverlap();

    ChronoZonedDateTime<D> withLaterOffsetAtOverlap();

    ChronoZonedDateTime<D> withZoneSameLocal(ZoneId zone);

    ChronoZonedDateTime<D> withZoneSameInstant(ZoneId zone);

    boolean isSupported(TemporalField field);

    default boolean isSupported(TemporalUnit unit) {
        return unit instanceof ChronoUnit ? unit != ChronoUnit.FOREVER : unit != null && unit.isSupportedBy(this);
    }

    @SuppressWarnings("unchecked")
    private ChronoZonedDateTime<D> same(Temporal temporal) {
        ChronoZonedDateTime<D> other = (ChronoZonedDateTime<D>) temporal;
        AbstractChronology.check(getChronology(), other.getChronology());
        return other;
    }

    default ChronoZonedDateTime<D> with(TemporalAdjuster adjuster) {
        return same(Temporal.super.with(adjuster));
    }

    ChronoZonedDateTime<D> with(TemporalField field, long newValue);

    default ChronoZonedDateTime<D> plus(TemporalAmount amount) {
        return same(Temporal.super.plus(amount));
    }

    ChronoZonedDateTime<D> plus(long amountToAdd, TemporalUnit unit);

    default ChronoZonedDateTime<D> minus(TemporalAmount amount) {
        return same(Temporal.super.minus(amount));
    }

    default ChronoZonedDateTime<D> minus(long amountToSubtract, TemporalUnit unit) {
        return same(Temporal.super.minus(amountToSubtract, unit));
    }

    @SuppressWarnings("unchecked")
    default <R> R query(TemporalQuery<R> query) {
        if (query == TemporalQueries.zone() || query == TemporalQueries.zoneId()) return (R) getZone();
        if (query == TemporalQueries.offset()) return (R) getOffset();
        if (query == TemporalQueries.localTime()) return (R) toLocalTime();
        if (query == TemporalQueries.chronology()) return (R) getChronology();
        return query == TemporalQueries.precision() ? (R) ChronoUnit.NANOS : query.queryFrom(this);
    }

    default String format(DateTimeFormatter formatter) {
        Objects.requireNonNull(formatter, "formatter");
        return formatter.format(this);
    }

    default Instant toInstant() {
        return Instant.ofEpochSecond(toEpochSecond(), toLocalTime().getNano());
    }

    default long toEpochSecond() {
        return toLocalDate().toEpochDay() * 86400 + toLocalTime().toSecondOfDay() - getOffset().getTotalSeconds();
    }

    /** By the instant only. */
    private int order(ChronoZonedDateTime<?> other) {
        int order = Long.compare(toEpochSecond(), other.toEpochSecond());
        return order == 0 ? toLocalTime().getNano() - other.toLocalTime().getNano() : order;
    }

    default int compareTo(ChronoZonedDateTime<?> other) {
        int order = order(other);
        if (order == 0) order = toLocalDateTime().compareTo(other.toLocalDateTime());
        if (order == 0) order = getZone().getId().compareTo(other.getZone().getId());
        return order == 0 ? getChronology().compareTo(other.getChronology()) : order;
    }

    default boolean isBefore(ChronoZonedDateTime<?> other) {
        return order(other) < 0;
    }

    default boolean isAfter(ChronoZonedDateTime<?> other) {
        return order(other) > 0;
    }

    default boolean isEqual(ChronoZonedDateTime<?> other) {
        return order(other) == 0;
    }

    boolean equals(Object obj);

    int hashCode();

    String toString();
}
