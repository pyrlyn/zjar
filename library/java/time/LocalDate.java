package java.time;

import static java.time.temporal.ChronoField.*;

import java.io.InvalidObjectException;
import java.io.ObjectInputStream;
import java.io.Serializable;
import java.time.chrono.ChronoLocalDate;
import java.time.chrono.IsoChronology;
import java.time.chrono.IsoEra;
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
import java.time.zone.ZoneOffsetTransition;
import java.time.zone.ZoneRules;
import java.util.Objects;
import java.util.stream.LongStream;
import java.util.stream.Stream;

public final class LocalDate implements Temporal, TemporalAdjuster, ChronoLocalDate, Serializable {
    private static final long serialVersionUID = 1;

    public static final LocalDate MIN = new LocalDate(Year.MIN_VALUE, 1, 1);
    public static final LocalDate MAX = new LocalDate(Year.MAX_VALUE, 12, 31);
    public static final LocalDate EPOCH = new LocalDate(1970, 1, 1);

    private final int year;
    private final byte month;
    private final byte day;

    private LocalDate(int year, int month, int dayOfMonth) {
        this.year = year;
        this.month = (byte) month;
        day = (byte) dayOfMonth;
    }

    public static LocalDate now() {
        return now(Clock.systemDefaultZone());
    }

    public static LocalDate now(ZoneId zone) {
        return now(Clock.system(zone));
    }

    public static LocalDate now(Clock clock) {
        Objects.requireNonNull(clock, "clock");
        return ofInstant(clock.instant(), clock.getZone());
    }

    /** For the methods `from`. */
    static DateTimeException unable(String type, TemporalAccessor temporal, DateTimeException cause) {
        return new DateTimeException("Unable to obtain " + type + " from TemporalAccessor: " + temporal + " of type " + temporal.getClass().getName(), cause);
    }

    static boolean leap(long year) {
        return (year & 3) == 0 && (year % 100 != 0 || year % 400 == 0);
    }

    private static int daysOf(int year, int month) {
        return month == 2 ? leap(year) ? 29 : 28 : 30 + (month + (month >> 3) & 1);
    }

    public static LocalDate of(int year, Month month, int dayOfMonth) {
        YEAR.checkValidValue(year);
        Objects.requireNonNull(month, "month");
        DAY_OF_MONTH.checkValidValue(dayOfMonth);
        return checked(year, month.getValue(), dayOfMonth);
    }

    public static LocalDate of(int year, int month, int dayOfMonth) {
        YEAR.checkValidValue(year);
        MONTH_OF_YEAR.checkValidValue(month);
        DAY_OF_MONTH.checkValidValue(dayOfMonth);
        return checked(year, month, dayOfMonth);
    }

    private static LocalDate checked(int year, int month, int day) {
        if (day > 28 && day > daysOf(year, month)) {
            if (day == 29) throw new DateTimeException("Invalid date 'February 29' as '" + year + "' is not a leap year");
            throw new DateTimeException("Invalid date '" + Month.of(month).name() + " " + day + "'");
        }
        return new LocalDate(year, month, day);
    }

    public static LocalDate ofYearDay(int year, int dayOfYear) {
        YEAR.checkValidValue(year);
        DAY_OF_YEAR.checkValidValue(dayOfYear);
        boolean leap = leap(year);
        if (dayOfYear == 366 && !leap) throw new DateTimeException("Invalid date 'DayOfYear 366' as '" + year + "' is not a leap year");
        Month month = Month.of((dayOfYear - 1) / 31 + 1);
        if (dayOfYear >= month.firstDayOfYear(leap) + month.length(leap)) month = month.plus(1);
        return new LocalDate(year, month.getValue(), dayOfYear - month.firstDayOfYear(leap) + 1);
    }

    public static LocalDate ofInstant(Instant instant, ZoneId zone) {
        Objects.requireNonNull(instant, "instant");
        Objects.requireNonNull(zone, "zone");
        return ofEpochDay(Math.floorDiv(instant.getEpochSecond() + zone.getRules().getOffset(instant).getTotalSeconds(), 86400));
    }

    /** Counts years that begin on the first of March, so that a leap day is the last one, in cycles of 400. */
    public static LocalDate ofEpochDay(long epochDay) {
        EPOCH_DAY.checkValidValue(epochDay);
        long all = epochDay + 719468;
        long cycle = Math.floorDiv(all, 146097);
        int rest = (int) (all - cycle * 146097);
        int years = (rest - rest / 1460 + rest / 36524 - rest / 146096) / 365;
        int day = rest - (365 * years + years / 4 - years / 100);
        int month = (5 * day + 2) / 153;
        int year = (int) (cycle * 400) + years + (month > 9 ? 1 : 0);
        return new LocalDate(year, month > 9 ? month - 9 : month + 3, day - (153 * month + 2) / 5 + 1);
    }

    public static LocalDate from(TemporalAccessor temporal) {
        Objects.requireNonNull(temporal, "temporal");
        LocalDate date = temporal.query(TemporalQueries.localDate());
        if (date == null) throw unable("LocalDate", temporal, null);
        return date;
    }

    public static LocalDate parse(CharSequence text) {
        return parse(text, DateTimeFormatter.ISO_LOCAL_DATE);
    }

    public static LocalDate parse(CharSequence text, DateTimeFormatter formatter) {
        Objects.requireNonNull(formatter, "formatter");
        return formatter.parse(text, LocalDate::from);
    }

    public boolean isSupported(TemporalField field) {
        return ChronoLocalDate.super.isSupported(field);
    }

    public boolean isSupported(TemporalUnit unit) {
        return ChronoLocalDate.super.isSupported(unit);
    }

    public ValueRange range(TemporalField field) {
        if (!(field instanceof ChronoField)) return field.rangeRefinedBy(this);
        if (!field.isDateBased()) throw new UnsupportedTemporalTypeException("Unsupported field: " + field);
        switch ((ChronoField) field) {
            case DAY_OF_MONTH:
                return ValueRange.of(1, lengthOfMonth());
            case DAY_OF_YEAR:
                return ValueRange.of(1, lengthOfYear());
            case ALIGNED_WEEK_OF_MONTH:
                return ValueRange.of(1, lengthOfMonth() == 28 ? 4 : 5);
            case YEAR_OF_ERA:
                return ValueRange.of(1, year <= 0 ? Year.MAX_VALUE + 1 : Year.MAX_VALUE);
            default:
                return field.range();
        }
    }

    public int get(TemporalField field) {
        return field instanceof ChronoField ? value(field) : ChronoLocalDate.super.get(field);
    }

    public long getLong(TemporalField field) {
        if (field == EPOCH_DAY) return toEpochDay();
        if (field == PROLEPTIC_MONTH) return allMonths();
        return field instanceof ChronoField ? value(field) : field.getFrom(this);
    }

    private int value(TemporalField field) {
        switch ((ChronoField) field) {
            case DAY_OF_WEEK:
                return getDayOfWeek().getValue();
            case ALIGNED_DAY_OF_WEEK_IN_MONTH:
                return (day - 1) % 7 + 1;
            case ALIGNED_DAY_OF_WEEK_IN_YEAR:
                return (getDayOfYear() - 1) % 7 + 1;
            case DAY_OF_MONTH:
                return day;
            case DAY_OF_YEAR:
                return getDayOfYear();
            case ALIGNED_WEEK_OF_MONTH:
                return (day - 1) / 7 + 1;
            case ALIGNED_WEEK_OF_YEAR:
                return (getDayOfYear() - 1) / 7 + 1;
            case MONTH_OF_YEAR:
                return month;
            case YEAR_OF_ERA:
                return year >= 1 ? year : 1 - year;
            case YEAR:
                return year;
            case ERA:
                return year >= 1 ? 1 : 0;
            case EPOCH_DAY:
            case PROLEPTIC_MONTH:
                throw new UnsupportedTemporalTypeException("Invalid field '" + field + "' for get() method, use getLong() instead");
            default:
                throw new UnsupportedTemporalTypeException("Unsupported field: " + field);
        }
    }

    private long allMonths() {
        return year * 12L + month - 1;
    }

    public IsoChronology getChronology() {
        return IsoChronology.INSTANCE;
    }

    public IsoEra getEra() {
        return year >= 1 ? IsoEra.CE : IsoEra.BCE;
    }

    public int getYear() {
        return year;
    }

    public int getMonthValue() {
        return month;
    }

    public Month getMonth() {
        return Month.of(month);
    }

    public int getDayOfMonth() {
        return day;
    }

    public int getDayOfYear() {
        return getMonth().firstDayOfYear(isLeapYear()) + day - 1;
    }

    public DayOfWeek getDayOfWeek() {
        return DayOfWeek.of((int) Math.floorMod(toEpochDay() + 3, 7L) + 1);
    }

    public boolean isLeapYear() {
        return leap(year);
    }

    public int lengthOfMonth() {
        return daysOf(year, month);
    }

    public int lengthOfYear() {
        return isLeapYear() ? 366 : 365;
    }

    public LocalDate with(TemporalAdjuster adjuster) {
        return adjuster instanceof LocalDate ? (LocalDate) adjuster : (LocalDate) adjuster.adjustInto(this);
    }

    public LocalDate with(TemporalField field, long newValue) {
        if (!(field instanceof ChronoField)) return field.adjustInto(this, newValue);
        ((ChronoField) field).checkValidValue(newValue);
        switch ((ChronoField) field) {
            case DAY_OF_WEEK:
            case ALIGNED_DAY_OF_WEEK_IN_MONTH:
            case ALIGNED_DAY_OF_WEEK_IN_YEAR:
                return plusDays(newValue - value(field));
            case DAY_OF_MONTH:
                return withDayOfMonth((int) newValue);
            case DAY_OF_YEAR:
                return withDayOfYear((int) newValue);
            case EPOCH_DAY:
                return ofEpochDay(newValue);
            case ALIGNED_WEEK_OF_MONTH:
            case ALIGNED_WEEK_OF_YEAR:
                return plusWeeks(newValue - value(field));
            case MONTH_OF_YEAR:
                return withMonth((int) newValue);
            case PROLEPTIC_MONTH:
                return plusMonths(newValue - allMonths());
            case YEAR_OF_ERA:
                return withYear((int) (year >= 1 ? newValue : 1 - newValue));
            case YEAR:
                return withYear((int) newValue);
            case ERA:
                return value(field) == newValue ? this : withYear(1 - year);
            default:
                throw new UnsupportedTemporalTypeException("Unsupported field: " + field);
        }
    }

    /** The day becomes the last one of its month if the month is shorter. */
    private static LocalDate nearest(int year, int month, int day) {
        return new LocalDate(year, month, day > 28 ? Math.min(day, daysOf(year, month)) : day);
    }

    public LocalDate withYear(int year) {
        if (this.year == year) return this;
        YEAR.checkValidValue(year);
        return nearest(year, month, day);
    }

    public LocalDate withMonth(int month) {
        if (this.month == month) return this;
        MONTH_OF_YEAR.checkValidValue(month);
        return nearest(year, month, day);
    }

    public LocalDate withDayOfMonth(int dayOfMonth) {
        return day == dayOfMonth ? this : of(year, month, dayOfMonth);
    }

    public LocalDate withDayOfYear(int dayOfYear) {
        return getDayOfYear() == dayOfYear ? this : ofYearDay(year, dayOfYear);
    }

    public LocalDate plus(TemporalAmount amountToAdd) {
        if (amountToAdd instanceof Period) return plusMonths(((Period) amountToAdd).toTotalMonths()).plusDays(((Period) amountToAdd).getDays());
        return (LocalDate) Objects.requireNonNull(amountToAdd, "amountToAdd").addTo(this);
    }

    public LocalDate plus(long amountToAdd, TemporalUnit unit) {
        if (!(unit instanceof ChronoUnit)) return unit.addTo(this, amountToAdd);
        switch ((ChronoUnit) unit) {
            case DAYS:
                return plusDays(amountToAdd);
            case WEEKS:
                return plusWeeks(amountToAdd);
            case MONTHS:
                return plusMonths(amountToAdd);
            case YEARS:
                return plusYears(amountToAdd);
            case DECADES:
                return plusYears(Math.multiplyExact(amountToAdd, 10L));
            case CENTURIES:
                return plusYears(Math.multiplyExact(amountToAdd, 100L));
            case MILLENNIA:
                return plusYears(Math.multiplyExact(amountToAdd, 1000L));
            case ERAS:
                return with(ERA, Math.addExact(getLong(ERA), amountToAdd));
            default:
                throw new UnsupportedTemporalTypeException("Unsupported unit: " + unit);
        }
    }

    public LocalDate plusYears(long yearsToAdd) {
        return yearsToAdd == 0 ? this : nearest(YEAR.checkValidIntValue(year + yearsToAdd), month, day);
    }

    public LocalDate plusMonths(long monthsToAdd) {
        if (monthsToAdd == 0) return this;
        long all = allMonths() + monthsToAdd;
        return nearest(YEAR.checkValidIntValue(Math.floorDiv(all, 12)), Math.floorMod(all, 12) + 1, day);
    }

    public LocalDate plusWeeks(long weeksToAdd) {
        return plusDays(Math.multiplyExact(weeksToAdd, 7));
    }

    public LocalDate plusDays(long daysToAdd) {
        if (daysToAdd == 0) return this;
        long next = day + daysToAdd;
        if (next > 0 && next <= 59) {
            int length = next <= 28 ? 28 : lengthOfMonth();
            if (next <= length) return new LocalDate(year, month, (int) next);
            if (month < 12) return new LocalDate(year, month + 1, (int) next - length);
            YEAR.checkValidValue(year + 1);
            return new LocalDate(year + 1, 1, (int) next - length);
        }
        return ofEpochDay(Math.addExact(toEpochDay(), daysToAdd));
    }

    public LocalDate minus(TemporalAmount amountToSubtract) {
        if (amountToSubtract instanceof Period) return minusMonths(((Period) amountToSubtract).toTotalMonths()).minusDays(((Period) amountToSubtract).getDays());
        return (LocalDate) Objects.requireNonNull(amountToSubtract, "amountToSubtract").subtractFrom(this);
    }

    public LocalDate minus(long amountToSubtract, TemporalUnit unit) {
        return amountToSubtract == Long.MIN_VALUE ? plus(Long.MAX_VALUE, unit).plus(1, unit) : plus(-amountToSubtract, unit);
    }

    public LocalDate minusYears(long yearsToSubtract) {
        return yearsToSubtract == Long.MIN_VALUE ? plusYears(Long.MAX_VALUE).plusYears(1) : plusYears(-yearsToSubtract);
    }

    public LocalDate minusMonths(long monthsToSubtract) {
        return monthsToSubtract == Long.MIN_VALUE ? plusMonths(Long.MAX_VALUE).plusMonths(1) : plusMonths(-monthsToSubtract);
    }

    public LocalDate minusWeeks(long weeksToSubtract) {
        return weeksToSubtract == Long.MIN_VALUE ? plusWeeks(Long.MAX_VALUE).plusWeeks(1) : plusWeeks(-weeksToSubtract);
    }

    public LocalDate minusDays(long daysToSubtract) {
        return daysToSubtract == Long.MIN_VALUE ? plusDays(Long.MAX_VALUE).plusDays(1) : plusDays(-daysToSubtract);
    }

    @SuppressWarnings("unchecked")
    public <R> R query(TemporalQuery<R> query) {
        return query == TemporalQueries.localDate() ? (R) this : ChronoLocalDate.super.query(query);
    }

    public Temporal adjustInto(Temporal temporal) {
        return ChronoLocalDate.super.adjustInto(temporal);
    }

    private long monthsUntil(LocalDate end) {
        return ((end.allMonths() - allMonths()) * 32 + (end.day - day)) / 32;
    }

    public long until(Temporal endExclusive, TemporalUnit unit) {
        LocalDate end = from(endExclusive);
        if (!(unit instanceof ChronoUnit)) return unit.between(this, end);
        switch ((ChronoUnit) unit) {
            case DAYS:
                return daysUntil(end);
            case WEEKS:
                return daysUntil(end) / 7;
            case MONTHS:
                return monthsUntil(end);
            case YEARS:
                return monthsUntil(end) / 12;
            case DECADES:
                return monthsUntil(end) / 120;
            case CENTURIES:
                return monthsUntil(end) / 1200;
            case MILLENNIA:
                return monthsUntil(end) / 12000;
            case ERAS:
                return end.value(ERA) - value(ERA);
            default:
                throw new UnsupportedTemporalTypeException("Unsupported unit: " + unit);
        }
    }

    long daysUntil(LocalDate end) {
        return end.toEpochDay() - toEpochDay();
    }

    public Period until(ChronoLocalDate endDateExclusive) {
        LocalDate end = from(endDateExclusive);
        long months = end.allMonths() - allMonths();
        int days = end.day - day;
        if (months > 0 && days < 0) {
            months--;
            days = (int) plusMonths(months).daysUntil(end);
        } else if (months < 0 && days > 0) {
            months++;
            days -= end.lengthOfMonth();
        }
        return Period.of(Math.toIntExact(months / 12), (int) (months % 12), days);
    }

    public Stream<LocalDate> datesUntil(LocalDate endExclusive) {
        long end = endExclusive.toEpochDay();
        long start = toEpochDay();
        if (end < start) throw new IllegalArgumentException(endExclusive + " < " + this);
        return LongStream.range(start, end).mapToObj(LocalDate::ofEpochDay);
    }

    public Stream<LocalDate> datesUntil(LocalDate endExclusive, Period step) {
        if (step.isZero()) throw new IllegalArgumentException("step is zero");
        long end = endExclusive.toEpochDay();
        long start = toEpochDay();
        long until = end - start;
        long months = step.toTotalMonths();
        long days = step.getDays();
        if (months < 0 && days > 0 || months > 0 && days < 0) throw new IllegalArgumentException("period months and days are of opposite sign");
        if (until == 0) return Stream.empty();
        int sign = months > 0 || days > 0 ? 1 : -1;
        if (sign < 0 ^ until < 0) throw new IllegalArgumentException(endExclusive + (sign < 0 ? " > " : " < ") + this);
        if (months == 0) return LongStream.rangeClosed(0, (until - sign) / days).mapToObj(n -> ofEpochDay(start + n * days));
        // The last step is the last one before the end. It is near the length divided by that of a mean step.
        long most = (sign > 0 ? MAX.allMonths() - allMonths() : allMonths() - MIN.allMonths()) / Math.abs(months);
        long last = Math.min(most, Math.abs(until) * 1600 / (Math.abs(months) * 48699 + Math.abs(days) * 1600) + 1);
        while (last > 0 && (plusMonths(months * last).toEpochDay() + days * last) * sign >= end * sign) last--;
        return LongStream.rangeClosed(0, last).mapToObj(n -> plusMonths(months * n).plusDays(days * n));
    }

    public String format(DateTimeFormatter formatter) {
        Objects.requireNonNull(formatter, "formatter");
        return formatter.format(this);
    }

    public LocalDateTime atTime(LocalTime time) {
        return LocalDateTime.of(this, time);
    }

    public LocalDateTime atTime(int hour, int minute) {
        return atTime(LocalTime.of(hour, minute));
    }

    public LocalDateTime atTime(int hour, int minute, int second) {
        return atTime(LocalTime.of(hour, minute, second));
    }

    public LocalDateTime atTime(int hour, int minute, int second, int nanoOfSecond) {
        return atTime(LocalTime.of(hour, minute, second, nanoOfSecond));
    }

    public OffsetDateTime atTime(OffsetTime time) {
        return OffsetDateTime.of(LocalDateTime.of(this, time.toLocalTime()), time.getOffset());
    }

    public LocalDateTime atStartOfDay() {
        return LocalDateTime.of(this, LocalTime.MIDNIGHT);
    }

    public ZonedDateTime atStartOfDay(ZoneId zone) {
        Objects.requireNonNull(zone, "zone");
        LocalDateTime start = atTime(LocalTime.MIDNIGHT);
        if (!(zone instanceof ZoneOffset)) {
            ZoneRules rules = zone.getRules();
            ZoneOffsetTransition trans = rules.getTransition(start);
            if (trans != null && trans.isGap()) start = trans.getDateTimeAfter();
        }
        return ZonedDateTime.of(start, zone);
    }

    public long toEpochDay() {
        // Years from the first of March, as in ofEpochDay.
        long years = month > 2 ? year : year - 1L;
        int months = month > 2 ? month - 3 : month + 9;
        return years * 365 + Math.floorDiv(years, 4) - Math.floorDiv(years, 100) + Math.floorDiv(years, 400) + (153 * months + 2) / 5 + day - 1 - 719468;
    }

    public long toEpochSecond(LocalTime time, ZoneOffset offset) {
        Objects.requireNonNull(time, "time");
        Objects.requireNonNull(offset, "offset");
        return toEpochDay() * 86400 + time.toSecondOfDay() - offset.getTotalSeconds();
    }

    public int compareTo(ChronoLocalDate other) {
        return other instanceof LocalDate ? order((LocalDate) other) : ChronoLocalDate.super.compareTo(other);
    }

    int order(LocalDate other) {
        int order = year - other.year;
        if (order == 0) order = month - other.month;
        return order == 0 ? day - other.day : order;
    }

    public boolean isAfter(ChronoLocalDate other) {
        return other instanceof LocalDate ? order((LocalDate) other) > 0 : ChronoLocalDate.super.isAfter(other);
    }

    public boolean isBefore(ChronoLocalDate other) {
        return other instanceof LocalDate ? order((LocalDate) other) < 0 : ChronoLocalDate.super.isBefore(other);
    }

    public boolean isEqual(ChronoLocalDate other) {
        return other instanceof LocalDate ? order((LocalDate) other) == 0 : ChronoLocalDate.super.isEqual(other);
    }

    public boolean equals(Object obj) {
        return obj instanceof LocalDate && order((LocalDate) obj) == 0;
    }

    public int hashCode() {
        return year & 0xfffff800 ^ (year << 11) + (month << 6) + day;
    }

    /** At least four digits, with a sign if there are more. */
    static StringBuilder year(StringBuilder text, int year) {
        int digits = Math.abs(year);
        if (year < 0) text.append('-');
        else if (digits > 9999) text.append('+');
        for (int least = 1000; least > digits && least > 1; least /= 10) text.append('0');
        return text.append(digits);
    }

    public String toString() {
        StringBuilder text = year(new StringBuilder(10), year);
        return text.append(month < 10 ? "-0" : "-").append(month).append(day < 10 ? "-0" : "-").append(day).toString();
    }

    private Object writeReplace() {
        return new Ser(Ser.LOCAL_DATE, this);
    }

    private void readObject(ObjectInputStream s) throws InvalidObjectException {
        throw new InvalidObjectException("Deserialization via serialization delegate");
    }
}
