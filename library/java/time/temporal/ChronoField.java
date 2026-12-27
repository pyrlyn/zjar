package java.time.temporal;

import static java.time.temporal.ChronoUnit.*;

import java.time.Year;
import java.util.Locale;
import java.util.Objects;

public enum ChronoField implements TemporalField {
    NANO_OF_SECOND("NanoOfSecond", NANOS, SECONDS, 0, 999_999_999),
    NANO_OF_DAY("NanoOfDay", NANOS, DAYS, 0, 86400 * 1000_000_000L - 1),
    MICRO_OF_SECOND("MicroOfSecond", MICROS, SECONDS, 0, 999_999),
    MICRO_OF_DAY("MicroOfDay", MICROS, DAYS, 0, 86400 * 1000_000L - 1),
    MILLI_OF_SECOND("MilliOfSecond", MILLIS, SECONDS, 0, 999),
    MILLI_OF_DAY("MilliOfDay", MILLIS, DAYS, 0, 86400 * 1000 - 1),
    SECOND_OF_MINUTE("SecondOfMinute", SECONDS, MINUTES, 0, 59),
    SECOND_OF_DAY("SecondOfDay", SECONDS, DAYS, 0, 86400 - 1),
    MINUTE_OF_HOUR("MinuteOfHour", MINUTES, HOURS, 0, 59),
    MINUTE_OF_DAY("MinuteOfDay", MINUTES, DAYS, 0, 24 * 60 - 1),
    HOUR_OF_AMPM("HourOfAmPm", HOURS, HALF_DAYS, 0, 11),
    CLOCK_HOUR_OF_AMPM("ClockHourOfAmPm", HOURS, HALF_DAYS, 1, 12),
    HOUR_OF_DAY("HourOfDay", HOURS, DAYS, 0, 23),
    CLOCK_HOUR_OF_DAY("ClockHourOfDay", HOURS, DAYS, 1, 24),
    AMPM_OF_DAY("AmPmOfDay", HALF_DAYS, DAYS, 0, 1),
    DAY_OF_WEEK("DayOfWeek", DAYS, WEEKS, 1, 7),
    ALIGNED_DAY_OF_WEEK_IN_MONTH("AlignedDayOfWeekInMonth", DAYS, WEEKS, 1, 7),
    ALIGNED_DAY_OF_WEEK_IN_YEAR("AlignedDayOfWeekInYear", DAYS, WEEKS, 1, 7),
    DAY_OF_MONTH("DayOfMonth", DAYS, MONTHS, 1, 28, 31),
    DAY_OF_YEAR("DayOfYear", DAYS, YEARS, 1, 365, 366),
    EPOCH_DAY("EpochDay", DAYS, FOREVER, -365243219162L, 365241780471L),
    ALIGNED_WEEK_OF_MONTH("AlignedWeekOfMonth", WEEKS, MONTHS, 1, 4, 5),
    ALIGNED_WEEK_OF_YEAR("AlignedWeekOfYear", WEEKS, YEARS, 1, 53),
    MONTH_OF_YEAR("MonthOfYear", MONTHS, YEARS, 1, 12),
    PROLEPTIC_MONTH("ProlepticMonth", MONTHS, FOREVER, Year.MIN_VALUE * 12L, Year.MAX_VALUE * 12L + 11),
    YEAR_OF_ERA("YearOfEra", YEARS, FOREVER, 1, Year.MAX_VALUE, Year.MAX_VALUE + 1),
    YEAR("Year", YEARS, FOREVER, Year.MIN_VALUE, Year.MAX_VALUE),
    ERA("Era", ERAS, FOREVER, 0, 1),
    INSTANT_SECONDS("InstantSeconds", SECONDS, FOREVER, Long.MIN_VALUE, Long.MAX_VALUE),
    OFFSET_SECONDS("OffsetSeconds", SECONDS, FOREVER, -18 * 3600, 18 * 3600);

    private final String text;
    private final TemporalUnit baseUnit;
    private final TemporalUnit rangeUnit;
    private final ValueRange range;

    ChronoField(String text, TemporalUnit baseUnit, TemporalUnit rangeUnit, long min, long max) {
        this(text, baseUnit, rangeUnit, min, max, max);
    }

    ChronoField(String text, TemporalUnit baseUnit, TemporalUnit rangeUnit, long min, long maxSmallest, long max) {
        this.text = text;
        this.baseUnit = baseUnit;
        this.rangeUnit = rangeUnit;
        range = ValueRange.of(min, maxSmallest, max);
    }

    public String getDisplayName(Locale locale) {
        Objects.requireNonNull(locale, "locale");
        boolean root = locale.getLanguage().isEmpty();
        switch (this) {
            case SECOND_OF_MINUTE: return root ? "Second" : "second";
            case MINUTE_OF_HOUR: return root ? "Minute" : "minute";
            case HOUR_OF_DAY: return root ? "Hour" : "hour";
            case AMPM_OF_DAY: return root ? "Dayperiod" : locale.getCountry().equals("GB") ? "am/pm" : "AM/PM";
            case DAY_OF_WEEK: return root ? "Day of the Week" : "day of the week";
            case MONTH_OF_YEAR: return root ? "Month" : "month";
            case YEAR: return root ? "Year" : "year";
            case ERA: return root ? "Era" : "era";
            default: return text;
        }
    }

    public TemporalUnit getBaseUnit() {
        return baseUnit;
    }

    public TemporalUnit getRangeUnit() {
        return rangeUnit;
    }

    public ValueRange range() {
        return range;
    }

    public boolean isDateBased() {
        return ordinal() >= DAY_OF_WEEK.ordinal() && ordinal() <= ERA.ordinal();
    }

    public boolean isTimeBased() {
        return ordinal() < DAY_OF_WEEK.ordinal();
    }

    public long checkValidValue(long value) {
        return range.checkValidValue(value, this);
    }

    public int checkValidIntValue(long value) {
        return range.checkValidIntValue(value, this);
    }

    public boolean isSupportedBy(TemporalAccessor temporal) {
        return temporal.isSupported(this);
    }

    public ValueRange rangeRefinedBy(TemporalAccessor temporal) {
        return temporal.range(this);
    }

    public long getFrom(TemporalAccessor temporal) {
        return temporal.getLong(this);
    }

    @SuppressWarnings("unchecked")
    public <R extends Temporal> R adjustInto(R temporal, long newValue) {
        return (R) temporal.with(this, newValue);
    }

    public String toString() {
        return text;
    }
}
