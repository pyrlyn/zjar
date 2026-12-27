package java.time.chrono;

import static java.time.temporal.ChronoField.*;
import static java.time.temporal.ChronoUnit.*;

import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.format.ResolverStyle;
import java.time.temporal.ChronoField;
import java.time.temporal.TemporalAdjusters;
import java.time.temporal.TemporalField;
import java.util.List;
import java.util.Map;

public abstract class AbstractChronology implements Chronology {
    protected AbstractChronology() {}

    static void check(Chronology expected, Chronology actual) {
        if (!expected.equals(actual)) throw new ClassCastException("Chronology mismatch, expected: " + expected.getId() + ", actual: " + actual.getId());
    }

    /** Only the ISO calendar has classes for a date with a time and for a period. */
    static RuntimeException other(Chronology chrono) {
        return new UnsupportedOperationException("Not supported for the calendar " + chrono.getId());
    }

    public ChronoLocalDate resolveDate(Map<TemporalField, Long> fieldValues, ResolverStyle resolverStyle) {
        if (fieldValues.containsKey(EPOCH_DAY)) return dateEpochDay(fieldValues.remove(EPOCH_DAY));
        boolean lenient = resolverStyle == ResolverStyle.LENIENT;
        Long all = fieldValues.remove(PROLEPTIC_MONTH);
        if (all != null) {
            if (!lenient) PROLEPTIC_MONTH.checkValidValue(all);
            add(fieldValues, MONTH_OF_YEAR, Math.floorMod(all, 12) + 1);
            add(fieldValues, YEAR, Math.floorDiv(all, 12));
        }
        resolveEra(fieldValues, resolverStyle);
        if (!fieldValues.containsKey(YEAR)) return null;
        ChronoLocalDate date;
        if (fieldValues.containsKey(MONTH_OF_YEAR)) {
            if (fieldValues.containsKey(DAY_OF_MONTH)) return monthDay(fieldValues, resolverStyle);
            if (!fieldValues.containsKey(ALIGNED_WEEK_OF_MONTH)) return year(fieldValues, resolverStyle);
            TemporalField day = fieldValues.containsKey(ALIGNED_DAY_OF_WEEK_IN_MONTH) ? ALIGNED_DAY_OF_WEEK_IN_MONTH : DAY_OF_WEEK;
            if (!fieldValues.containsKey(day)) return year(fieldValues, resolverStyle);
            int year = take(fieldValues, YEAR);
            if (lenient) {
                long months = Math.subtractExact(fieldValues.remove(MONTH_OF_YEAR), 1);
                return weekDay(dateYearDay(year, 1).plus(months, MONTHS), fieldValues, ALIGNED_WEEK_OF_MONTH, day, true);
            }
            int month = take(fieldValues, MONTH_OF_YEAR);
            date = weekDay(date(year, month, 1), fieldValues, ALIGNED_WEEK_OF_MONTH, day, false);
            if (resolverStyle == ResolverStyle.STRICT && date.get(MONTH_OF_YEAR) != month) throw new DateTimeException("Strict mode rejected resolved date as it is in a different month");
            return date;
        }
        return year(fieldValues, resolverStyle);
    }

    /** From a year and the day or the week in it. */
    private ChronoLocalDate year(Map<TemporalField, Long> fieldValues, ResolverStyle resolverStyle) {
        boolean lenient = resolverStyle == ResolverStyle.LENIENT;
        if (fieldValues.containsKey(DAY_OF_YEAR)) {
            int year = take(fieldValues, YEAR);
            if (lenient) return dateYearDay(year, 1).plus(Math.subtractExact(fieldValues.remove(DAY_OF_YEAR), 1), DAYS);
            return dateYearDay(year, take(fieldValues, DAY_OF_YEAR));
        }
        if (!fieldValues.containsKey(ALIGNED_WEEK_OF_YEAR)) return null;
        TemporalField day = fieldValues.containsKey(ALIGNED_DAY_OF_WEEK_IN_YEAR) ? ALIGNED_DAY_OF_WEEK_IN_YEAR : DAY_OF_WEEK;
        if (!fieldValues.containsKey(day)) return null;
        int year = take(fieldValues, YEAR);
        ChronoLocalDate date = weekDay(dateYearDay(year, 1), fieldValues, ALIGNED_WEEK_OF_YEAR, day, lenient);
        if (resolverStyle == ResolverStyle.STRICT && date.get(YEAR) != year) throw new DateTimeException("Strict mode rejected resolved date as it is in a different year");
        return date;
    }

    private ChronoLocalDate monthDay(Map<TemporalField, Long> fieldValues, ResolverStyle resolverStyle) {
        int year = take(fieldValues, YEAR);
        if (resolverStyle == ResolverStyle.LENIENT) {
            long months = Math.subtractExact(fieldValues.remove(MONTH_OF_YEAR), 1);
            long days = Math.subtractExact(fieldValues.remove(DAY_OF_MONTH), 1);
            return date(year, 1, 1).plus(months, MONTHS).plus(days, DAYS);
        }
        int month = take(fieldValues, MONTH_OF_YEAR);
        int day = take(fieldValues, DAY_OF_MONTH);
        if (resolverStyle == ResolverStyle.STRICT) return date(year, month, day);
        // The last day of the month, if it has no such day.
        ChronoLocalDate first = date(year, month, 1);
        return day > first.lengthOfMonth() ? first.with(TemporalAdjusters.lastDayOfMonth()) : date(year, month, day);
    }

    /** The day in a week that is counted from `first`. */
    private ChronoLocalDate weekDay(ChronoLocalDate first, Map<TemporalField, Long> fieldValues, ChronoField week, TemporalField day, boolean lenient) {
        if (!lenient) {
            ChronoLocalDate date = first.plus((take(fieldValues, week) - 1) * 7, DAYS);
            int number = take(fieldValues, (ChronoField) day);
            return day == DAY_OF_WEEK ? date.with(TemporalAdjusters.nextOrSame(DayOfWeek.of(number))) : date.plus(number - 1, DAYS);
        }
        ChronoLocalDate date = first.plus(Math.subtractExact(fieldValues.remove(week), 1), WEEKS);
        long days = Math.subtractExact(fieldValues.remove(day), 1);
        if (day != DAY_OF_WEEK) return date.plus(days, DAYS);
        return date.plus(Math.floorDiv(days, 7), WEEKS).with(TemporalAdjusters.nextOrSame(DayOfWeek.of(Math.floorMod(days, 7) + 1)));
    }

    void resolveEra(Map<TemporalField, Long> fieldValues, ResolverStyle resolverStyle) {
        Long year = fieldValues.remove(YEAR_OF_ERA);
        Long era = fieldValues.remove(ERA);
        if (year == null) {
            if (era != null) {
                range(ERA).checkValidValue(era, ERA);
                fieldValues.put(ERA, era);
            }
            return;
        }
        int number = resolverStyle == ResolverStyle.LENIENT ? Math.toIntExact(year) : range(YEAR_OF_ERA).checkValidIntValue(year, YEAR_OF_ERA);
        List<Era> eras = eras();
        if (era != null) add(fieldValues, YEAR, prolepticYear(eraOf(range(ERA).checkValidIntValue(era, ERA)), number));
        else if (resolverStyle == ResolverStyle.STRICT) fieldValues.put(YEAR_OF_ERA, year);
        else add(fieldValues, YEAR, eras.isEmpty() ? number : prolepticYear(eras.get(eras.size() - 1), number));
    }

    private int take(Map<TemporalField, Long> fieldValues, ChronoField field) {
        return range(field).checkValidIntValue(fieldValues.remove(field), field);
    }

    static void add(Map<TemporalField, Long> fieldValues, ChronoField field, long value) {
        Long old = fieldValues.put(field, value);
        if (old != null && old != value) throw new DateTimeException("Conflict found: " + field + " " + old + " differs from " + field + " " + value);
    }

    public int compareTo(Chronology other) {
        return getId().compareTo(other.getId());
    }

    public boolean equals(Object obj) {
        return obj == this || obj instanceof AbstractChronology && compareTo((AbstractChronology) obj) == 0;
    }

    public int hashCode() {
        return getClass().hashCode() ^ getId().hashCode();
    }

    public String toString() {
        return getId();
    }
}
