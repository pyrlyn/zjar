package java.time.temporal;

import static java.time.temporal.ChronoField.*;
import static java.time.temporal.ChronoUnit.*;

import java.time.DateTimeException;
import java.time.Duration;
import java.time.LocalDate;
import java.time.chrono.ChronoLocalDate;
import java.time.chrono.Chronology;
import java.time.chrono.IsoChronology;
import java.time.format.ResolverStyle;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

public final class IsoFields {
    public static final TemporalField DAY_OF_QUARTER = Field.DAY_OF_QUARTER;
    public static final TemporalField QUARTER_OF_YEAR = Field.QUARTER_OF_YEAR;
    public static final TemporalField WEEK_OF_WEEK_BASED_YEAR = Field.WEEK_OF_WEEK_BASED_YEAR;
    public static final TemporalField WEEK_BASED_YEAR = Field.WEEK_BASED_YEAR;
    public static final TemporalUnit WEEK_BASED_YEARS = Unit.WEEK_BASED_YEARS;
    public static final TemporalUnit QUARTER_YEARS = Unit.QUARTER_YEARS;

    private IsoFields() {}

    private static boolean isIso(TemporalAccessor temporal) {
        return Chronology.from(temporal).equals(IsoChronology.INSTANCE);
    }

    private static void needIso(TemporalAccessor temporal) {
        if (!isIso(temporal)) throw new DateTimeException("Resolve requires IsoChronology");
    }

    /** The day of the week of the last day of a year, from 0 for Sunday. */
    private static long lastDay(long year) {
        return Math.floorMod(year + Math.floorDiv(year, 4L) - Math.floorDiv(year, 100L) + Math.floorDiv(year, 400L), 7L);
    }

    /** A year has 53 weeks if it begins or ends with a Thursday. */
    private static int weeks(long year) {
        return lastDay(year) == 4 || lastDay(year - 1) == 3 ? 53 : 52;
    }

    /** The day in the year of the Thursday in the week of a date. It can be in the year before or after. */
    private static int thursday(LocalDate date) {
        return date.getDayOfYear() + 4 - date.getDayOfWeek().getValue();
    }

    private static int weekYear(LocalDate date) {
        int day = thursday(date);
        return day < 1 ? date.getYear() - 1 : day > date.lengthOfYear() ? date.getYear() + 1 : date.getYear();
    }

    private static int week(LocalDate date) {
        int day = thursday(date);
        return day < 1 ? weeks(date.getYear() - 1L) : day > date.lengthOfYear() ? 1 : (day - 1) / 7 + 1;
    }

    private enum Field implements TemporalField {
        DAY_OF_QUARTER("DayOfQuarter", DAYS, ValueRange.of(1, 90, 92)) {
            public TemporalUnit getRangeUnit() {
                return QUARTER_YEARS;
            }

            boolean supported(TemporalAccessor temporal) {
                return temporal.isSupported(DAY_OF_YEAR) && temporal.isSupported(MONTH_OF_YEAR) && temporal.isSupported(YEAR);
            }

            ValueRange rangeAt(TemporalAccessor temporal) {
                long quarter = temporal.getLong(QUARTER_OF_YEAR);
                if (quarter == 1) return ValueRange.of(1, IsoChronology.INSTANCE.isLeapYear(temporal.getLong(YEAR)) ? 91 : 90);
                return quarter == 2 ? ValueRange.of(1, 91) : ValueRange.of(1, 92);
            }

            long value(TemporalAccessor temporal) {
                int day = temporal.get(DAY_OF_YEAR);
                int before = (temporal.get(MONTH_OF_YEAR) - 1) / 3;
                long year = temporal.getLong(YEAR);
                return day - (before == 0 ? 0 : before == 1 ? 90 : before == 2 ? 181 : 273) - (before > 0 && IsoChronology.INSTANCE.isLeapYear(year) ? 1 : 0);
            }

            @SuppressWarnings("unchecked")
            public <R extends Temporal> R adjustInto(R temporal, long newValue) {
                long now = getFrom(temporal);
                range().checkValidValue(newValue, this);
                return (R) temporal.with(DAY_OF_YEAR, temporal.getLong(DAY_OF_YEAR) + (newValue - now));
            }

            public ChronoLocalDate resolve(Map<TemporalField, Long> fieldValues, TemporalAccessor partialTemporal, ResolverStyle resolverStyle) {
                Long years = fieldValues.get(YEAR);
                Long quarters = fieldValues.get(QUARTER_OF_YEAR);
                if (years == null || quarters == null) return null;
                int year = YEAR.checkValidIntValue(years);
                long day = fieldValues.get(DAY_OF_QUARTER);
                needIso(partialTemporal);
                LocalDate date;
                if (resolverStyle == ResolverStyle.LENIENT) {
                    date = LocalDate.of(year, 1, 1).plusMonths(Math.multiplyExact(Math.subtractExact(quarters, 1L), 3L));
                    day = Math.subtractExact(day, 1L);
                } else {
                    int quarter = QUARTER_OF_YEAR.range().checkValidIntValue(quarters, QUARTER_OF_YEAR);
                    date = LocalDate.of(year, quarter * 3 - 2, 1);
                    if (day < 1 || day > 90) (resolverStyle == ResolverStyle.STRICT ? rangeRefinedBy(date) : range()).checkValidValue(day, this);
                    day--;
                }
                fieldValues.remove(this);
                fieldValues.remove(YEAR);
                fieldValues.remove(QUARTER_OF_YEAR);
                return date.plusDays(day);
            }
        },
        QUARTER_OF_YEAR("QuarterOfYear", null, ValueRange.of(1, 4)) {
            public TemporalUnit getBaseUnit() {
                return QUARTER_YEARS;
            }

            public TemporalUnit getRangeUnit() {
                return YEARS;
            }

            boolean supported(TemporalAccessor temporal) {
                return temporal.isSupported(MONTH_OF_YEAR);
            }

            long value(TemporalAccessor temporal) {
                return (temporal.getLong(MONTH_OF_YEAR) + 2) / 3;
            }

            @SuppressWarnings("unchecked")
            public <R extends Temporal> R adjustInto(R temporal, long newValue) {
                long now = getFrom(temporal);
                range().checkValidValue(newValue, this);
                return (R) temporal.with(MONTH_OF_YEAR, temporal.getLong(MONTH_OF_YEAR) + (newValue - now) * 3);
            }
        },
        WEEK_OF_WEEK_BASED_YEAR("WeekOfWeekBasedYear", WEEKS, ValueRange.of(1, 52, 53)) {
            public String getDisplayName(Locale locale) {
                Objects.requireNonNull(locale, "locale");
                return locale.getLanguage().isEmpty() ? "Week" : "week";
            }

            public TemporalUnit getRangeUnit() {
                return WEEK_BASED_YEARS;
            }

            boolean supported(TemporalAccessor temporal) {
                return temporal.isSupported(EPOCH_DAY);
            }

            ValueRange rangeAt(TemporalAccessor temporal) {
                return ValueRange.of(1, weeks(weekYear(LocalDate.from(temporal))));
            }

            long value(TemporalAccessor temporal) {
                return week(LocalDate.from(temporal));
            }

            @SuppressWarnings("unchecked")
            public <R extends Temporal> R adjustInto(R temporal, long newValue) {
                range().checkValidValue(newValue, this);
                return (R) temporal.plus(Math.subtractExact(newValue, getFrom(temporal)), WEEKS);
            }

            public ChronoLocalDate resolve(Map<TemporalField, Long> fieldValues, TemporalAccessor partialTemporal, ResolverStyle resolverStyle) {
                Long years = fieldValues.get(WEEK_BASED_YEAR);
                Long days = fieldValues.get(DAY_OF_WEEK);
                if (years == null || days == null) return null;
                int year = WEEK_BASED_YEAR.range().checkValidIntValue(years, WEEK_BASED_YEAR);
                long week = fieldValues.get(WEEK_OF_WEEK_BASED_YEAR);
                needIso(partialTemporal);
                LocalDate date = LocalDate.of(year, 1, 4);
                long day = days;
                if (resolverStyle == ResolverStyle.LENIENT) {
                    if (day > 7) {
                        date = date.plusWeeks((day - 1) / 7);
                        day = (day - 1) % 7 + 1;
                    } else if (day < 1) {
                        date = date.plusWeeks(Math.subtractExact(day, 7L) / 7);
                        day = (day + 6) % 7 + 1;
                    }
                    date = date.plusWeeks(Math.subtractExact(week, 1L)).with(DAY_OF_WEEK, day);
                } else {
                    DAY_OF_WEEK.checkValidIntValue(day);
                    if (week < 1 || week > 52) (resolverStyle == ResolverStyle.STRICT ? rangeAt(date) : range()).checkValidValue(week, this);
                    date = date.plusWeeks(week - 1).with(DAY_OF_WEEK, day);
                }
                fieldValues.remove(this);
                fieldValues.remove(WEEK_BASED_YEAR);
                fieldValues.remove(DAY_OF_WEEK);
                return date;
            }
        },
        WEEK_BASED_YEAR("WeekBasedYear", null, YEAR.range()) {
            public TemporalUnit getBaseUnit() {
                return WEEK_BASED_YEARS;
            }

            public TemporalUnit getRangeUnit() {
                return FOREVER;
            }

            boolean supported(TemporalAccessor temporal) {
                return temporal.isSupported(EPOCH_DAY);
            }

            long value(TemporalAccessor temporal) {
                return weekYear(LocalDate.from(temporal));
            }

            @SuppressWarnings("unchecked")
            public <R extends Temporal> R adjustInto(R temporal, long newValue) {
                need(temporal);
                int year = range().checkValidIntValue(newValue, WEEK_BASED_YEAR);
                LocalDate date = LocalDate.from(temporal);
                int week = Math.min(week(date), weeks(year));
                LocalDate first = LocalDate.of(year, 1, 4);
                return (R) temporal.with(first.plusDays(date.get(DAY_OF_WEEK) - first.get(DAY_OF_WEEK) + (week - 1) * 7));
            }
        };

        private final String text;
        private final TemporalUnit baseUnit;
        private final ValueRange range;

        Field(String text, TemporalUnit baseUnit, ValueRange range) {
            this.text = text;
            this.baseUnit = baseUnit;
            this.range = range;
        }

        abstract boolean supported(TemporalAccessor temporal);

        abstract long value(TemporalAccessor temporal);

        ValueRange rangeAt(TemporalAccessor temporal) {
            return range;
        }

        final void need(TemporalAccessor temporal) {
            if (!isSupportedBy(temporal)) throw new UnsupportedTemporalTypeException("Unsupported field: " + text);
        }

        public TemporalUnit getBaseUnit() {
            return baseUnit;
        }

        public ValueRange range() {
            return range;
        }

        public boolean isDateBased() {
            return true;
        }

        public boolean isTimeBased() {
            return false;
        }

        public boolean isSupportedBy(TemporalAccessor temporal) {
            return supported(temporal) && isIso(temporal);
        }

        public ValueRange rangeRefinedBy(TemporalAccessor temporal) {
            need(temporal);
            return rangeAt(temporal);
        }

        public long getFrom(TemporalAccessor temporal) {
            need(temporal);
            return value(temporal);
        }

        public String toString() {
            return text;
        }
    }

    private enum Unit implements TemporalUnit {
        WEEK_BASED_YEARS("WeekBasedYears", Duration.ofSeconds(31556952)),
        QUARTER_YEARS("QuarterYears", Duration.ofSeconds(31556952 / 4));

        private final String text;
        private final Duration duration;

        Unit(String text, Duration duration) {
            this.text = text;
            this.duration = duration;
        }

        public Duration getDuration() {
            return duration;
        }

        public boolean isDurationEstimated() {
            return true;
        }

        public boolean isDateBased() {
            return true;
        }

        public boolean isTimeBased() {
            return false;
        }

        public boolean isSupportedBy(Temporal temporal) {
            return temporal.isSupported(EPOCH_DAY) && isIso(temporal);
        }

        @SuppressWarnings("unchecked")
        public <R extends Temporal> R addTo(R temporal, long amount) {
            if (this == WEEK_BASED_YEARS) return (R) temporal.with(WEEK_BASED_YEAR, Math.addExact(temporal.get(WEEK_BASED_YEAR), amount));
            return (R) temporal.plus(amount / 4, YEARS).plus(amount % 4 * 3, MONTHS);
        }

        public long between(Temporal temporal1Inclusive, Temporal temporal2Exclusive) {
            if (temporal1Inclusive.getClass() != temporal2Exclusive.getClass()) return temporal1Inclusive.until(temporal2Exclusive, this);
            if (this == QUARTER_YEARS) return temporal1Inclusive.until(temporal2Exclusive, MONTHS) / 3;
            return Math.subtractExact(temporal2Exclusive.getLong(WEEK_BASED_YEAR), temporal1Inclusive.getLong(WEEK_BASED_YEAR));
        }

        public String toString() {
            return text;
        }
    }
}
