package java.time.temporal;

import static java.time.temporal.ChronoField.*;
import static java.time.temporal.ChronoUnit.*;

import java.io.IOException;
import java.io.InvalidObjectException;
import java.io.ObjectInputStream;
import java.io.Serializable;
import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.chrono.ChronoLocalDate;
import java.time.chrono.Chronology;
import java.time.format.ResolverStyle;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import sun.util.resources.Numbers;

public final class WeekFields implements Serializable {
    private static final long serialVersionUID = 1;
    private static final ConcurrentHashMap<String, WeekFields> CACHE = new ConcurrentHashMap<>();

    public static final WeekFields ISO = of(DayOfWeek.MONDAY, 4);
    public static final WeekFields SUNDAY_START = of(DayOfWeek.SUNDAY, 1);
    public static final TemporalUnit WEEK_BASED_YEARS = IsoFields.WEEK_BASED_YEARS;

    private final DayOfWeek firstDayOfWeek;
    private final int minimalDays;
    private final transient TemporalField dayOfWeek;
    private final transient TemporalField weekOfMonth;
    private final transient TemporalField weekOfYear;
    private final transient TemporalField weekOfWeekBasedYear;
    private final transient TemporalField weekBasedYear;

    private WeekFields(DayOfWeek firstDayOfWeek, int minimalDaysInFirstWeek) {
        Objects.requireNonNull(firstDayOfWeek, "firstDayOfWeek");
        if (minimalDaysInFirstWeek < 1 || minimalDaysInFirstWeek > 7) throw new IllegalArgumentException("Minimal number of days is invalid");
        this.firstDayOfWeek = firstDayOfWeek;
        minimalDays = minimalDaysInFirstWeek;
        dayOfWeek = new Field("DayOfWeek", firstDayOfWeek, minimalDays, DAYS, WEEKS, ValueRange.of(1, 7));
        weekOfMonth = new Field("WeekOfMonth", firstDayOfWeek, minimalDays, WEEKS, MONTHS, ValueRange.of(0, 1, 4, 6));
        weekOfYear = new Field("WeekOfYear", firstDayOfWeek, minimalDays, WEEKS, YEARS, ValueRange.of(0, 1, 52, 54));
        weekOfWeekBasedYear = new Field("WeekOfWeekBasedYear", firstDayOfWeek, minimalDays, WEEKS, IsoFields.WEEK_BASED_YEARS, ValueRange.of(1, 52, 53));
        weekBasedYear = new Field("WeekBasedYear", firstDayOfWeek, minimalDays, IsoFields.WEEK_BASED_YEARS, FOREVER, YEAR.range());
    }

    public static WeekFields of(Locale locale) {
        Objects.requireNonNull(locale, "locale");
        int rule = Numbers.week(locale);
        return of(DayOfWeek.of(rule / 10), rule % 10);
    }

    public static WeekFields of(DayOfWeek firstDayOfWeek, int minimalDaysInFirstWeek) {
        String key = firstDayOfWeek.toString() + minimalDaysInFirstWeek;
        WeekFields fields = CACHE.get(key);
        if (fields != null) return fields;
        CACHE.putIfAbsent(key, new WeekFields(firstDayOfWeek, minimalDaysInFirstWeek));
        return CACHE.get(key);
    }

    public DayOfWeek getFirstDayOfWeek() {
        return firstDayOfWeek;
    }

    public int getMinimalDaysInFirstWeek() {
        return minimalDays;
    }

    public TemporalField dayOfWeek() {
        return dayOfWeek;
    }

    public TemporalField weekOfMonth() {
        return weekOfMonth;
    }

    public TemporalField weekOfYear() {
        return weekOfYear;
    }

    public TemporalField weekOfWeekBasedYear() {
        return weekOfWeekBasedYear;
    }

    public TemporalField weekBasedYear() {
        return weekBasedYear;
    }

    public boolean equals(Object object) {
        return this == object || object instanceof WeekFields && hashCode() == object.hashCode();
    }

    public int hashCode() {
        return firstDayOfWeek.ordinal() * 7 + minimalDays;
    }

    public String toString() {
        return text(firstDayOfWeek, minimalDays);
    }

    private static String text(DayOfWeek first, int least) {
        return "WeekFields[" + first + ',' + least + ']';
    }

    /**
     * It finds the other fields of its weeks in the cache, since an object
     * that they and it refer to would make a circle.
     */
    private static final class Field implements TemporalField {
        private final String name;
        private final DayOfWeek first;
        /** The days that the first week of a month or a year has at least. */
        private final int least;
        private final TemporalUnit baseUnit;
        private final TemporalUnit rangeUnit;
        private final ValueRange range;

        Field(String name, DayOfWeek first, int least, TemporalUnit baseUnit, TemporalUnit rangeUnit, ValueRange range) {
            this.name = name;
            this.first = first;
            this.least = least;
            this.baseUnit = baseUnit;
            this.rangeUnit = rangeUnit;
            this.range = range;
        }

        private WeekFields weeks() {
            return of(first, least);
        }

        private int day(int isoDay) {
            return Math.floorMod(isoDay - first.getValue(), 7) + 1;
        }

        private int day(TemporalAccessor temporal) {
            return day(temporal.get(DAY_OF_WEEK));
        }

        /** From day 1 to the start of week 1, for the day of a month or a year and its day of the week. */
        private int offset(int day, int dayOfWeek) {
            int start = Math.floorMod(day - dayOfWeek, 7);
            return start + 1 > least ? 7 - start : -start;
        }

        private static int week(int offset, int day) {
            return (7 + offset + day - 1) / 7;
        }

        private int week(TemporalAccessor temporal, ChronoField days) {
            int dayOfWeek = day(temporal);
            int day = temporal.get(days);
            return week(offset(day, dayOfWeek), day);
        }

        /** The first week after the last one of the year. */
        private int weekAfter(TemporalAccessor temporal) {
            int offset = offset(temporal.get(DAY_OF_YEAR), day(temporal));
            return week(offset, (int) temporal.range(DAY_OF_YEAR).getMaximum() + least);
        }

        private int yearOfWeek(TemporalAccessor temporal) {
            int dayOfWeek = day(temporal);
            int year = temporal.get(YEAR);
            int day = temporal.get(DAY_OF_YEAR);
            int week = week(offset(day, dayOfWeek), day);
            return year + (week == 0 ? -1 : week >= weekAfter(temporal) ? 1 : 0);
        }

        private int weekOfYear(TemporalAccessor temporal) {
            int week = week(temporal, DAY_OF_YEAR);
            if (week == 0) return weekOfYear(Chronology.from(temporal).date(temporal).minus(temporal.get(DAY_OF_YEAR), DAYS));
            if (week <= 50) return week;
            int after = weekAfter(temporal);
            return week >= after ? week - after + 1 : week;
        }

        private ChronoLocalDate date(Chronology chrono, int year, int week, int day) {
            ChronoLocalDate date = chrono.date(year, 1, 1);
            int offset = offset(1, day(date));
            week = Math.min(week, weekAfter(date) - 1);
            return date.plus(-offset + day - 1 + (week - 1) * 7, DAYS);
        }

        public long getFrom(TemporalAccessor temporal) {
            if (rangeUnit == WEEKS) return day(temporal);
            if (rangeUnit == MONTHS) return week(temporal, DAY_OF_MONTH);
            if (rangeUnit == YEARS) return week(temporal, DAY_OF_YEAR);
            return rangeUnit == FOREVER ? yearOfWeek(temporal) : weekOfYear(temporal);
        }

        @SuppressWarnings("unchecked")
        public <R extends Temporal> R adjustInto(R temporal, long newValue) {
            int value = range.checkValidIntValue(newValue, this);
            int current = temporal.get(this);
            if (value == current) return temporal;
            if (rangeUnit != FOREVER) return (R) temporal.plus(value - current, baseUnit);
            return (R) date(Chronology.from(temporal), value, temporal.get(weeks().weekOfWeekBasedYear), temporal.get(weeks().dayOfWeek));
        }

        public ChronoLocalDate resolve(Map<TemporalField, Long> fieldValues, TemporalAccessor partialTemporal, ResolverStyle resolverStyle) {
            long value = fieldValues.get(this);
            int newValue = Math.toIntExact(value);
            if (rangeUnit == WEEKS) {
                int day = range.checkValidIntValue(value, this);
                fieldValues.remove(this);
                fieldValues.put(DAY_OF_WEEK, (long) Math.floorMod(first.getValue() - 1 + day - 1, 7) + 1);
                return null;
            }
            if (!fieldValues.containsKey(DAY_OF_WEEK)) return null;
            int day = day(DAY_OF_WEEK.checkValidIntValue(fieldValues.get(DAY_OF_WEEK)));
            Chronology chrono = Chronology.from(partialTemporal);
            if (fieldValues.containsKey(YEAR)) {
                int year = YEAR.checkValidIntValue(fieldValues.get(YEAR));
                if (rangeUnit == MONTHS && fieldValues.containsKey(MONTH_OF_YEAR)) return inMonth(fieldValues, chrono, year, fieldValues.get(MONTH_OF_YEAR), newValue, day, resolverStyle);
                return rangeUnit == YEARS ? inYear(fieldValues, chrono, year, newValue, day, resolverStyle) : null;
            }
            WeekFields weeks = weeks();
            if (rangeUnit != IsoFields.WEEK_BASED_YEARS && rangeUnit != FOREVER || !fieldValues.containsKey(weeks.weekBasedYear) || !fieldValues.containsKey(weeks.weekOfWeekBasedYear)) return null;
            int year = weeks.weekBasedYear.range().checkValidIntValue(fieldValues.get(weeks.weekBasedYear), weeks.weekBasedYear);
            long week = fieldValues.get(weeks.weekOfWeekBasedYear);
            ChronoLocalDate date;
            if (resolverStyle == ResolverStyle.LENIENT) {
                date = date(chrono, year, 1, day).plus(Math.subtractExact(week, 1), WEEKS);
            } else {
                date = date(chrono, year, weeks.weekOfWeekBasedYear.range().checkValidIntValue(week, weeks.weekOfWeekBasedYear), day);
                if (resolverStyle == ResolverStyle.STRICT && yearOfWeek(date) != year) throw new DateTimeException("Strict mode rejected resolved date as it is in a different week-based-year");
            }
            fieldValues.remove(this);
            fieldValues.remove(weeks.weekBasedYear);
            fieldValues.remove(weeks.weekOfWeekBasedYear);
            fieldValues.remove(DAY_OF_WEEK);
            return date;
        }

        /** From the first day of a month or a year to the week and the day. */
        private ChronoLocalDate moved(ChronoLocalDate start, long week, int day, ChronoField days) {
            long weeks = Math.subtractExact(week, week(start, days));
            return start.plus(Math.addExact(Math.multiplyExact(weeks, 7), day - day(start)), DAYS);
        }

        private ChronoLocalDate inMonth(Map<TemporalField, Long> fieldValues, Chronology chrono, int year, long month, long week, int day, ResolverStyle resolverStyle) {
            ChronoLocalDate date;
            if (resolverStyle == ResolverStyle.LENIENT) {
                date = moved(chrono.date(year, 1, 1).plus(Math.subtractExact(month, 1), MONTHS), week, day, DAY_OF_MONTH);
            } else {
                ChronoLocalDate start = chrono.date(year, MONTH_OF_YEAR.checkValidIntValue(month), 1);
                date = moved(start, range.checkValidIntValue(week, this), day, DAY_OF_MONTH);
                if (resolverStyle == ResolverStyle.STRICT && date.getLong(MONTH_OF_YEAR) != month) throw new DateTimeException("Strict mode rejected resolved date as it is in a different month");
            }
            fieldValues.remove(this);
            fieldValues.remove(YEAR);
            fieldValues.remove(MONTH_OF_YEAR);
            fieldValues.remove(DAY_OF_WEEK);
            return date;
        }

        private ChronoLocalDate inYear(Map<TemporalField, Long> fieldValues, Chronology chrono, int year, long week, int day, ResolverStyle resolverStyle) {
            if (resolverStyle != ResolverStyle.LENIENT) range.checkValidIntValue(week, this);
            ChronoLocalDate date = moved(chrono.date(year, 1, 1), week, day, DAY_OF_YEAR);
            if (resolverStyle == ResolverStyle.STRICT && date.getLong(YEAR) != year) throw new DateTimeException("Strict mode rejected resolved date as it is in a different year");
            fieldValues.remove(this);
            fieldValues.remove(YEAR);
            fieldValues.remove(DAY_OF_WEEK);
            return date;
        }

        public String getDisplayName(Locale locale) {
            Objects.requireNonNull(locale, "locale");
            return rangeUnit == YEARS ? locale.getLanguage().isEmpty() ? "Week" : "week" : name;
        }

        public TemporalUnit getBaseUnit() {
            return baseUnit;
        }

        public TemporalUnit getRangeUnit() {
            return rangeUnit;
        }

        public boolean isDateBased() {
            return true;
        }

        public boolean isTimeBased() {
            return false;
        }

        public ValueRange range() {
            return range;
        }

        public boolean isSupportedBy(TemporalAccessor temporal) {
            if (!temporal.isSupported(DAY_OF_WEEK)) return false;
            if (rangeUnit == WEEKS) return true;
            return temporal.isSupported(rangeUnit == MONTHS ? DAY_OF_MONTH : rangeUnit == FOREVER ? YEAR : DAY_OF_YEAR);
        }

        public ValueRange rangeRefinedBy(TemporalAccessor temporal) {
            if (rangeUnit == WEEKS) return range;
            if (rangeUnit == MONTHS) return weeksOf(temporal, DAY_OF_MONTH);
            if (rangeUnit == YEARS) return weeksOf(temporal, DAY_OF_YEAR);
            return rangeUnit == FOREVER ? YEAR.range() : weeksOfYear(temporal);
        }

        private ValueRange weeksOf(TemporalAccessor temporal, ChronoField days) {
            int dayOfWeek = day(temporal);
            int offset = offset(temporal.get(days), dayOfWeek);
            ValueRange all = temporal.range(days);
            return ValueRange.of(week(offset, (int) all.getMinimum()), week(offset, (int) all.getMaximum()));
        }

        private ValueRange weeksOfYear(TemporalAccessor temporal) {
            if (!temporal.isSupported(DAY_OF_YEAR)) return range;
            int day = temporal.get(DAY_OF_YEAR);
            int week = week(temporal, DAY_OF_YEAR);
            int after = weekAfter(temporal);
            ChronoLocalDate date = Chronology.from(temporal).date(temporal);
            if (week == 0) return weeksOfYear(date.minus(day + 7L, DAYS));
            if (week >= after) return weeksOfYear(date.plus(temporal.range(DAY_OF_YEAR).getMaximum() - day + 1 + 7, DAYS));
            return ValueRange.of(1, after - 1);
        }

        public String toString() {
            return name + "[" + text(first, least) + "]";
        }
    }

    private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
        s.defaultReadObject();
        if (firstDayOfWeek == null) throw new InvalidObjectException("firstDayOfWeek is null");
        if (minimalDays < 1 || minimalDays > 7) throw new InvalidObjectException("Minimal number of days is invalid");
    }

    private Object readResolve() {
        return of(firstDayOfWeek, minimalDays);
    }
}
