package java.time.chrono;

import static java.time.temporal.ChronoField.*;

import java.io.Serializable;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.time.temporal.Temporal;
import java.time.temporal.TemporalAccessor;
import java.time.temporal.TemporalAdjuster;
import java.time.temporal.TemporalAmount;
import java.time.temporal.TemporalField;
import java.time.temporal.TemporalQueries;
import java.time.temporal.TemporalQuery;
import java.time.temporal.TemporalUnit;
import java.util.Comparator;
import java.util.Objects;

public interface ChronoLocalDateTime<D extends ChronoLocalDate> extends Temporal, TemporalAdjuster, Comparable<ChronoLocalDateTime<?>> {
    static Comparator<ChronoLocalDateTime<?>> timeLineOrder() {
        return (Comparator<ChronoLocalDateTime<?>> & Serializable) (a, b) -> a.order(b);
    }

    static ChronoLocalDateTime<?> from(TemporalAccessor temporal) {
        if (temporal instanceof ChronoLocalDateTime) return (ChronoLocalDateTime<?>) temporal;
        Objects.requireNonNull(temporal, "temporal");
        Chronology chrono = temporal.query(TemporalQueries.chronology());
        if (chrono == null) throw new DateTimeException("Unable to obtain ChronoLocalDateTime from TemporalAccessor: " + temporal.getClass());
        return chrono.localDateTime(temporal);
    }

    default Chronology getChronology() {
        return toLocalDate().getChronology();
    }

    D toLocalDate();

    LocalTime toLocalTime();

    boolean isSupported(TemporalField field);

    default boolean isSupported(TemporalUnit unit) {
        return unit instanceof ChronoUnit ? unit != ChronoUnit.FOREVER : unit != null && unit.isSupportedBy(this);
    }

    @SuppressWarnings("unchecked")
    private ChronoLocalDateTime<D> same(Temporal temporal) {
        ChronoLocalDateTime<D> other = (ChronoLocalDateTime<D>) temporal;
        AbstractChronology.check(getChronology(), other.getChronology());
        return other;
    }

    default ChronoLocalDateTime<D> with(TemporalAdjuster adjuster) {
        return same(Temporal.super.with(adjuster));
    }

    ChronoLocalDateTime<D> with(TemporalField field, long newValue);

    default ChronoLocalDateTime<D> plus(TemporalAmount amount) {
        return same(Temporal.super.plus(amount));
    }

    ChronoLocalDateTime<D> plus(long amountToAdd, TemporalUnit unit);

    default ChronoLocalDateTime<D> minus(TemporalAmount amount) {
        return same(Temporal.super.minus(amount));
    }

    default ChronoLocalDateTime<D> minus(long amountToSubtract, TemporalUnit unit) {
        return same(Temporal.super.minus(amountToSubtract, unit));
    }

    @SuppressWarnings("unchecked")
    default <R> R query(TemporalQuery<R> query) {
        if (query == TemporalQueries.zoneId() || query == TemporalQueries.zone() || query == TemporalQueries.offset()) return null;
        if (query == TemporalQueries.localTime()) return (R) toLocalTime();
        if (query == TemporalQueries.chronology()) return (R) getChronology();
        return query == TemporalQueries.precision() ? (R) ChronoUnit.NANOS : query.queryFrom(this);
    }

    default Temporal adjustInto(Temporal temporal) {
        return temporal.with(EPOCH_DAY, toLocalDate().toEpochDay()).with(NANO_OF_DAY, toLocalTime().toNanoOfDay());
    }

    default String format(DateTimeFormatter formatter) {
        Objects.requireNonNull(formatter, "formatter");
        return formatter.format(this);
    }

    ChronoZonedDateTime<D> atZone(ZoneId zone);

    default Instant toInstant(ZoneOffset offset) {
        return Instant.ofEpochSecond(toEpochSecond(offset), toLocalTime().getNano());
    }

    default long toEpochSecond(ZoneOffset offset) {
        Objects.requireNonNull(offset, "offset");
        return toLocalDate().toEpochDay() * 86400 + toLocalTime().toSecondOfDay() - offset.getTotalSeconds();
    }

    /** By the day and the time only. */
    private int order(ChronoLocalDateTime<?> other) {
        int order = Long.compare(toLocalDate().toEpochDay(), other.toLocalDate().toEpochDay());
        return order == 0 ? Long.compare(toLocalTime().toNanoOfDay(), other.toLocalTime().toNanoOfDay()) : order;
    }

    default int compareTo(ChronoLocalDateTime<?> other) {
        int order = toLocalDate().compareTo(other.toLocalDate());
        if (order == 0) order = toLocalTime().compareTo(other.toLocalTime());
        return order == 0 ? getChronology().compareTo(other.getChronology()) : order;
    }

    default boolean isAfter(ChronoLocalDateTime<?> other) {
        return order(other) > 0;
    }

    default boolean isBefore(ChronoLocalDateTime<?> other) {
        return order(other) < 0;
    }

    default boolean isEqual(ChronoLocalDateTime<?> other) {
        return order(other) == 0;
    }

    boolean equals(Object obj);

    int hashCode();

    String toString();
}
