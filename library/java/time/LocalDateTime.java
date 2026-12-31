package java.time;

import static java.time.temporal.ChronoField.NANO_OF_SECOND;

import java.io.InvalidObjectException;
import java.io.ObjectInputStream;
import java.io.Serializable;
import java.time.chrono.ChronoLocalDateTime;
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
import java.time.temporal.ValueRange;
import java.util.Objects;

public final class LocalDateTime implements Temporal, TemporalAdjuster, ChronoLocalDateTime<LocalDate>, Serializable {
    private static final long serialVersionUID = 1;

    private static final long DAY = LocalTime.DAY;

    public static final LocalDateTime MIN = new LocalDateTime(LocalDate.MIN, LocalTime.MIN);
    public static final LocalDateTime MAX = new LocalDateTime(LocalDate.MAX, LocalTime.MAX);

    private final LocalDate date;
    private final LocalTime time;

    private LocalDateTime(LocalDate date, LocalTime time) {
        this.date = date;
        this.time = time;
    }

    public static LocalDateTime now() {
        return now(Clock.systemDefaultZone());
    }

    public static LocalDateTime now(ZoneId zone) {
        return now(Clock.system(zone));
    }

    public static LocalDateTime now(Clock clock) {
        Objects.requireNonNull(clock, "clock");
        Instant now = clock.instant();
        return ofEpochSecond(now.getEpochSecond(), now.getNano(), clock.getZone().getRules().getOffset(now));
    }

    public static LocalDateTime of(int year, Month month, int dayOfMonth, int hour, int minute) {
        return new LocalDateTime(LocalDate.of(year, month, dayOfMonth), LocalTime.of(hour, minute));
    }

    public static LocalDateTime of(int year, Month month, int dayOfMonth, int hour, int minute, int second) {
        return new LocalDateTime(LocalDate.of(year, month, dayOfMonth), LocalTime.of(hour, minute, second));
    }

    public static LocalDateTime of(int year, Month month, int dayOfMonth, int hour, int minute, int second, int nanoOfSecond) {
        return new LocalDateTime(LocalDate.of(year, month, dayOfMonth), LocalTime.of(hour, minute, second, nanoOfSecond));
    }

    public static LocalDateTime of(int year, int month, int dayOfMonth, int hour, int minute) {
        return new LocalDateTime(LocalDate.of(year, month, dayOfMonth), LocalTime.of(hour, minute));
    }

    public static LocalDateTime of(int year, int month, int dayOfMonth, int hour, int minute, int second) {
        return new LocalDateTime(LocalDate.of(year, month, dayOfMonth), LocalTime.of(hour, minute, second));
    }

    public static LocalDateTime of(int year, int month, int dayOfMonth, int hour, int minute, int second, int nanoOfSecond) {
        return new LocalDateTime(LocalDate.of(year, month, dayOfMonth), LocalTime.of(hour, minute, second, nanoOfSecond));
    }

    public static LocalDateTime of(LocalDate date, LocalTime time) {
        Objects.requireNonNull(date, "date");
        Objects.requireNonNull(time, "time");
        return new LocalDateTime(date, time);
    }

    public static LocalDateTime ofInstant(Instant instant, ZoneId zone) {
        Objects.requireNonNull(instant, "instant");
        Objects.requireNonNull(zone, "zone");
        return ofEpochSecond(instant.getEpochSecond(), instant.getNano(), zone.getRules().getOffset(instant));
    }

    public static LocalDateTime ofEpochSecond(long epochSecond, int nanoOfSecond, ZoneOffset offset) {
        Objects.requireNonNull(offset, "offset");
        NANO_OF_SECOND.checkValidValue(nanoOfSecond);
        long local = epochSecond + offset.getTotalSeconds();
        LocalDate date = LocalDate.ofEpochDay(Math.floorDiv(local, 86400));
        return new LocalDateTime(date, LocalTime.ofNanoOfDay(Math.floorMod(local, 86400) * LocalTime.BILLION + nanoOfSecond));
    }

    public static LocalDateTime from(TemporalAccessor temporal) {
        if (temporal instanceof LocalDateTime) return (LocalDateTime) temporal;
        if (temporal instanceof ZonedDateTime) return ((ZonedDateTime) temporal).toLocalDateTime();
        if (temporal instanceof OffsetDateTime) return ((OffsetDateTime) temporal).toLocalDateTime();
        try {
            return new LocalDateTime(LocalDate.from(temporal), LocalTime.from(temporal));
        } catch (DateTimeException e) {
            throw LocalDate.unable("LocalDateTime", temporal, e);
        }
    }

    public static LocalDateTime parse(CharSequence text) {
        return parse(text, DateTimeFormatter.ISO_LOCAL_DATE_TIME);
    }

    public static LocalDateTime parse(CharSequence text, DateTimeFormatter formatter) {
        Objects.requireNonNull(formatter, "formatter");
        return formatter.parse(text, LocalDateTime::from);
    }

    private LocalDateTime with(LocalDate newDate, LocalTime newTime) {
        return date == newDate && time == newTime ? this : new LocalDateTime(newDate, newTime);
    }

    public boolean isSupported(TemporalField field) {
        return field instanceof ChronoField ? field.isDateBased() || field.isTimeBased() : field != null && field.isSupportedBy(this);
    }

    public boolean isSupported(TemporalUnit unit) {
        return ChronoLocalDateTime.super.isSupported(unit);
    }

    public ValueRange range(TemporalField field) {
        if (!(field instanceof ChronoField)) return field.rangeRefinedBy(this);
        return field.isTimeBased() ? time.range(field) : date.range(field);
    }

    public int get(TemporalField field) {
        if (!(field instanceof ChronoField)) return ChronoLocalDateTime.super.get(field);
        return field.isTimeBased() ? time.get(field) : date.get(field);
    }

    public long getLong(TemporalField field) {
        if (!(field instanceof ChronoField)) return field.getFrom(this);
        return field.isTimeBased() ? time.getLong(field) : date.getLong(field);
    }

    public LocalDate toLocalDate() {
        return date;
    }

    public int getYear() {
        return date.getYear();
    }

    public int getMonthValue() {
        return date.getMonthValue();
    }

    public Month getMonth() {
        return date.getMonth();
    }

    public int getDayOfMonth() {
        return date.getDayOfMonth();
    }

    public int getDayOfYear() {
        return date.getDayOfYear();
    }

    public DayOfWeek getDayOfWeek() {
        return date.getDayOfWeek();
    }

    public LocalTime toLocalTime() {
        return time;
    }

    public int getHour() {
        return time.getHour();
    }

    public int getMinute() {
        return time.getMinute();
    }

    public int getSecond() {
        return time.getSecond();
    }

    public int getNano() {
        return time.getNano();
    }

    public LocalDateTime with(TemporalAdjuster adjuster) {
        if (adjuster instanceof LocalDate) return with((LocalDate) adjuster, time);
        if (adjuster instanceof LocalTime) return with(date, (LocalTime) adjuster);
        return adjuster instanceof LocalDateTime ? (LocalDateTime) adjuster : (LocalDateTime) adjuster.adjustInto(this);
    }

    public LocalDateTime with(TemporalField field, long newValue) {
        if (!(field instanceof ChronoField)) return field.adjustInto(this, newValue);
        return field.isTimeBased() ? with(date, time.with(field, newValue)) : with(date.with(field, newValue), time);
    }

    public LocalDateTime withYear(int year) {
        return with(date.withYear(year), time);
    }

    public LocalDateTime withMonth(int month) {
        return with(date.withMonth(month), time);
    }

    public LocalDateTime withDayOfMonth(int dayOfMonth) {
        return with(date.withDayOfMonth(dayOfMonth), time);
    }

    public LocalDateTime withDayOfYear(int dayOfYear) {
        return with(date.withDayOfYear(dayOfYear), time);
    }

    public LocalDateTime withHour(int hour) {
        return with(date, time.withHour(hour));
    }

    public LocalDateTime withMinute(int minute) {
        return with(date, time.withMinute(minute));
    }

    public LocalDateTime withSecond(int second) {
        return with(date, time.withSecond(second));
    }

    public LocalDateTime withNano(int nanoOfSecond) {
        return with(date, time.withNano(nanoOfSecond));
    }

    public LocalDateTime truncatedTo(TemporalUnit unit) {
        return with(date, time.truncatedTo(unit));
    }

    public LocalDateTime plus(TemporalAmount amountToAdd) {
        if (amountToAdd instanceof Period) return with(date.plus(amountToAdd), time);
        return (LocalDateTime) Objects.requireNonNull(amountToAdd, "amountToAdd").addTo(this);
    }

    public LocalDateTime plus(long amountToAdd, TemporalUnit unit) {
        if (!(unit instanceof ChronoUnit)) return unit.addTo(this, amountToAdd);
        if (!unit.isTimeBased()) return with(date.plus(amountToAdd, unit), time);
        // As in Java, 256 half days are taken for 256 days.
        if (unit == ChronoUnit.HALF_DAYS) return plusDays(amountToAdd / 256).plusHours(amountToAdd % 256 * 12);
        long nanos = unit.getDuration().toNanos();
        if (unit != ChronoUnit.MICROS && unit != ChronoUnit.MILLIS) return plusTime(amountToAdd, nanos);
        return plusDays(amountToAdd / (DAY / nanos)).plusNanos(amountToAdd % (DAY / nanos) * nanos);
    }

    /** Adds an amount of a unit that is a part of a day. */
    private LocalDateTime plusTime(long amount, long nanosEach) {
        if (amount == 0) return this;
        long perDay = DAY / nanosEach;
        long nanos = time.toNanoOfDay() + amount % perDay * nanosEach;
        long next = Math.floorMod(nanos, DAY);
        return with(date.plusDays(amount / perDay + Math.floorDiv(nanos, DAY)), next == time.toNanoOfDay() ? time : LocalTime.ofNanoOfDay(next));
    }

    public LocalDateTime plusYears(long years) {
        return with(date.plusYears(years), time);
    }

    public LocalDateTime plusMonths(long months) {
        return with(date.plusMonths(months), time);
    }

    public LocalDateTime plusWeeks(long weeks) {
        return with(date.plusWeeks(weeks), time);
    }

    public LocalDateTime plusDays(long days) {
        return with(date.plusDays(days), time);
    }

    public LocalDateTime plusHours(long hours) {
        return plusTime(hours, 3600 * LocalTime.BILLION);
    }

    public LocalDateTime plusMinutes(long minutes) {
        return plusTime(minutes, 60 * LocalTime.BILLION);
    }

    public LocalDateTime plusSeconds(long seconds) {
        return plusTime(seconds, LocalTime.BILLION);
    }

    public LocalDateTime plusNanos(long nanos) {
        return plusTime(nanos, 1);
    }

    public LocalDateTime minus(TemporalAmount amountToSubtract) {
        if (amountToSubtract instanceof Period) return with(date.minus(amountToSubtract), time);
        return (LocalDateTime) Objects.requireNonNull(amountToSubtract, "amountToSubtract").subtractFrom(this);
    }

    public LocalDateTime minus(long amountToSubtract, TemporalUnit unit) {
        return amountToSubtract == Long.MIN_VALUE ? plus(Long.MAX_VALUE, unit).plus(1, unit) : plus(-amountToSubtract, unit);
    }

    public LocalDateTime minusYears(long years) {
        return years == Long.MIN_VALUE ? plusYears(Long.MAX_VALUE).plusYears(1) : plusYears(-years);
    }

    public LocalDateTime minusMonths(long months) {
        return months == Long.MIN_VALUE ? plusMonths(Long.MAX_VALUE).plusMonths(1) : plusMonths(-months);
    }

    public LocalDateTime minusWeeks(long weeks) {
        return weeks == Long.MIN_VALUE ? plusWeeks(Long.MAX_VALUE).plusWeeks(1) : plusWeeks(-weeks);
    }

    public LocalDateTime minusDays(long days) {
        return days == Long.MIN_VALUE ? plusDays(Long.MAX_VALUE).plusDays(1) : plusDays(-days);
    }

    private LocalDateTime minusTime(long amount, long nanosEach) {
        return amount == Long.MIN_VALUE ? plusTime(Long.MAX_VALUE, nanosEach).plusTime(1, nanosEach) : plusTime(-amount, nanosEach);
    }

    public LocalDateTime minusHours(long hours) {
        return minusTime(hours, 3600 * LocalTime.BILLION);
    }

    public LocalDateTime minusMinutes(long minutes) {
        return minusTime(minutes, 60 * LocalTime.BILLION);
    }

    public LocalDateTime minusSeconds(long seconds) {
        return minusTime(seconds, LocalTime.BILLION);
    }

    public LocalDateTime minusNanos(long nanos) {
        return minusTime(nanos, 1);
    }

    @SuppressWarnings("unchecked")
    public <R> R query(TemporalQuery<R> query) {
        return query == TemporalQueries.localDate() ? (R) date : ChronoLocalDateTime.super.query(query);
    }

    public Temporal adjustInto(Temporal temporal) {
        return ChronoLocalDateTime.super.adjustInto(temporal);
    }

    public long until(Temporal endExclusive, TemporalUnit unit) {
        LocalDateTime end = from(endExclusive);
        if (!(unit instanceof ChronoUnit)) return unit.between(this, end);
        if (!unit.isTimeBased()) {
            // A day that is not complete does not count.
            LocalDate last = end.date;
            if (last.isAfter(date) && end.time.isBefore(time)) last = last.minusDays(1);
            else if (last.isBefore(date) && end.time.isAfter(time)) last = last.plusDays(1);
            return date.until(last, unit);
        }
        long days = date.daysUntil(end.date);
        if (days == 0) return time.until(end.time, unit);
        long rest = end.time.toNanoOfDay() - time.toNanoOfDay();
        if (days > 0) {
            days--;
            rest += DAY;
        } else {
            days++;
            rest -= DAY;
        }
        long nanosEach = unit.getDuration().toNanos();
        return Math.addExact(Math.multiplyExact(days, DAY / nanosEach), rest / nanosEach);
    }

    public String format(DateTimeFormatter formatter) {
        Objects.requireNonNull(formatter, "formatter");
        return formatter.format(this);
    }

    public OffsetDateTime atOffset(ZoneOffset offset) {
        return OffsetDateTime.of(this, offset);
    }

    public ZonedDateTime atZone(ZoneId zone) {
        return ZonedDateTime.of(this, zone);
    }

    public int compareTo(ChronoLocalDateTime<?> other) {
        return other instanceof LocalDateTime ? order((LocalDateTime) other) : ChronoLocalDateTime.super.compareTo(other);
    }

    private int order(LocalDateTime other) {
        int order = date.order(other.date);
        return order == 0 ? time.compareTo(other.time) : order;
    }

    public boolean isAfter(ChronoLocalDateTime<?> other) {
        return other instanceof LocalDateTime ? order((LocalDateTime) other) > 0 : ChronoLocalDateTime.super.isAfter(other);
    }

    public boolean isBefore(ChronoLocalDateTime<?> other) {
        return other instanceof LocalDateTime ? order((LocalDateTime) other) < 0 : ChronoLocalDateTime.super.isBefore(other);
    }

    public boolean isEqual(ChronoLocalDateTime<?> other) {
        return other instanceof LocalDateTime ? order((LocalDateTime) other) == 0 : ChronoLocalDateTime.super.isEqual(other);
    }

    public boolean equals(Object obj) {
        return obj instanceof LocalDateTime && date.equals(((LocalDateTime) obj).date) && time.equals(((LocalDateTime) obj).time);
    }

    public int hashCode() {
        return date.hashCode() ^ time.hashCode();
    }

    public String toString() {
        return date.toString() + 'T' + time.toString();
    }

    private Object writeReplace() {
        return new Ser(Ser.LOCAL_DATE_TIME, this);
    }

    private void readObject(ObjectInputStream s) throws InvalidObjectException {
        throw new InvalidObjectException("Deserialization via serialization delegate");
    }
}
