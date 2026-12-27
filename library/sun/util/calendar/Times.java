package sun.util.calendar;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.TextStyle;
import java.time.temporal.ChronoField;
import java.time.temporal.TemporalAccessor;
import java.time.temporal.TemporalQueries;
import java.time.temporal.UnsupportedTemporalTypeException;
import java.util.Calendar;
import java.util.Date;
import java.util.IllegalFormatConversionException;
import java.util.Locale;
import java.util.TimeZone;
import sun.util.resources.Numbers;
import sun.util.resources.Texts;

/** The texts for {@code %t}. A program that has no format for them does without this class. */
public final class Times {
    /** One of these three has the time. */
    private final TemporalAccessor temporal;
    private final Calendar calendar;
    /** By the numbers of the fields in {@code Calendar}. */
    private final int[] fields;
    private final long millis;
    private final Locale locale;

    private Times(Object time, Locale locale) {
        this.locale = locale == null ? Locale.getDefault(Locale.Category.FORMAT) : locale;
        temporal = time instanceof TemporalAccessor ? (TemporalAccessor) time : null;
        Calendar copy = null;
        if (time instanceof Calendar) {
            copy = (Calendar) ((Calendar) time).clone();
            copy.setLenient(true);
        }
        calendar = copy;
        fields = temporal == null && copy == null ? new int[17] : null;
        millis = time instanceof Long ? (Long) time : time instanceof Date ? ((Date) time).getTime() : 0;
        if (fields != null) fill();
    }

    /** What clocks in the default zone show. */
    private void fill() {
        int[] parts = new int[2];
        int offset = ZoneInfo.offsets(TimeZone.getDefault(), millis, parts);
        long rest = Math.floorMod(millis, (long) Days.DAY) + offset;
        long day = Math.floorDiv(millis, (long) Days.DAY) + Math.floorDiv(rest, (long) Days.DAY);
        int left = (int) Math.floorMod(rest, (long) Days.DAY);
        long[] date = new long[3];
        Days.date(day, day >= Days.CHANGE, date);
        fields[Calendar.YEAR] = (int) (date[0] > 0 ? date[0] : 1 - date[0]);
        fields[Calendar.MONTH] = (int) date[1];
        fields[Calendar.DAY_OF_MONTH] = (int) date[2];
        fields[Calendar.DAY_OF_YEAR] = (int) (day - Days.of(date[0], 0, 1, date[0] > 1582)) + 1;
        fields[Calendar.DAY_OF_WEEK] = Days.weekday(day);
        fields[Calendar.HOUR_OF_DAY] = left / 3600000;
        fields[Calendar.MINUTE] = left / 60000 % 60;
        fields[Calendar.SECOND] = left / 1000 % 60;
        fields[Calendar.MILLISECOND] = left % 1000;
        fields[Calendar.ZONE_OFFSET] = parts[0];
        fields[Calendar.DST_OFFSET] = parts[1];
    }

    public static String text(int conversion, Object time, Locale locale) {
        StringBuilder text = new StringBuilder();
        new Times(time, locale).add(text, (char) conversion);
        return Numbers.digits(text.toString(), locale);
    }

    private int get(ChronoField of, int field) {
        return temporal != null ? temporal.get(of) : calendar != null ? calendar.get(field) : fields[field];
    }

    private long millis() {
        return calendar != null ? calendar.getTimeInMillis() : millis;
    }

    private static void put(StringBuilder text, long number, int width) {
        String digits = Long.toString(number);
        for (int i = digits.length(); i < width; i++) text.append('0');
        text.append(digits);
    }

    /** Adds what these conversions give, and all other characters as they are. */
    private void addAll(StringBuilder text, String conversions) {
        for (int i = 0; i < conversions.length(); i++) {
            char c = conversions.charAt(i);
            if (c >= 'A') add(text, c);
            else text.append(c);
        }
    }

    private void add(StringBuilder text, char c) {
        try {
            addPart(text, c);
        } catch (DateTimeException e) {
            if (temporal == null) throw e;
            throw new IllegalFormatConversionException(c, temporal.getClass());
        }
    }

    private void addPart(StringBuilder text, char c) {
        switch (c) {
            case 'H':
            case 'k':
                put(text, get(ChronoField.HOUR_OF_DAY, Calendar.HOUR_OF_DAY), c == 'H' ? 2 : 1);
                break;
            case 'I':
            case 'l':
                put(text, temporal != null ? temporal.get(ChronoField.CLOCK_HOUR_OF_AMPM) : (get(null, Calendar.HOUR_OF_DAY) + 11) % 12 + 1, c == 'I' ? 2 : 1);
                break;
            case 'M':
                put(text, get(ChronoField.MINUTE_OF_HOUR, Calendar.MINUTE), 2);
                break;
            case 'S':
                put(text, get(ChronoField.SECOND_OF_MINUTE, Calendar.SECOND), 2);
                break;
            case 'L':
                put(text, get(ChronoField.MILLI_OF_SECOND, Calendar.MILLISECOND), 3);
                break;
            case 'N':
                put(text, nanos(), 9);
                break;
            case 'p':
                Texts.need(locale);
                text.append(half() == 0 ? "am" : "pm");
                break;
            case 'z':
                int offset = temporal != null ? temporal.get(ChronoField.OFFSET_SECONDS) : (get(null, Calendar.ZONE_OFFSET) + get(null, Calendar.DST_OFFSET)) / 1000;
                int minutes = Math.abs(offset) / 60;
                text.append(offset < 0 ? '-' : '+');
                put(text, minutes / 60 * 100 + minutes % 60, 4);
                break;
            case 'Z':
                text.append(zone());
                break;
            case 's':
                put(text, temporal != null ? temporal.getLong(ChronoField.INSTANT_SECONDS) : millis() / 1000, 1);
                break;
            case 'Q':
                put(text, temporal != null ? temporal.getLong(ChronoField.INSTANT_SECONDS) * 1000 + temporal.getLong(ChronoField.MILLI_OF_SECOND) : millis(), 1);
                break;
            case 'a':
            case 'A':
                int day = temporal != null ? temporal.get(ChronoField.DAY_OF_WEEK) - 1 : (get(null, Calendar.DAY_OF_WEEK) + 5) % 7;
                text.append(Texts.of(ChronoField.DAY_OF_WEEK, c == 'A' ? TextStyle.FULL : TextStyle.SHORT, locale)[day]);
                break;
            case 'b':
            case 'h':
            case 'B':
                text.append(Texts.of(ChronoField.MONTH_OF_YEAR, c == 'B' ? TextStyle.FULL : TextStyle.SHORT, locale)[month()]);
                break;
            case 'C':
                put(text, year() / 100, 2);
                break;
            case 'y':
                put(text, year() % 100, 2);
                break;
            case 'Y':
                put(text, year(), 4);
                break;
            case 'm':
                put(text, month() + 1, 2);
                break;
            case 'd':
            case 'e':
                put(text, get(ChronoField.DAY_OF_MONTH, Calendar.DAY_OF_MONTH), c == 'd' ? 2 : 1);
                break;
            case 'j':
                put(text, get(ChronoField.DAY_OF_YEAR, Calendar.DAY_OF_YEAR), 3);
                break;
            case 'R':
                addAll(text, "H:M");
                break;
            case 'T':
                addAll(text, "H:M:S");
                break;
            case 'r':
                addAll(text, "I:M:S ");
                text.append(half() == 0 ? "AM" : "PM");
                break;
            case 'D':
                addAll(text, "m/d/y");
                break;
            case 'F':
                addAll(text, "Y-m-d");
                break;
            default: // 'c'
                addAll(text, "a b d T Z Y");
        }
    }

    private int nanos() {
        if (temporal == null) return get(null, Calendar.MILLISECOND) * 1000000;
        try {
            return temporal.get(ChronoField.NANO_OF_SECOND);
        } catch (UnsupportedTemporalTypeException e) {
            return temporal.get(ChronoField.MILLI_OF_SECOND) * 1000000;
        }
    }

    private int half() {
        return temporal != null ? temporal.get(ChronoField.AMPM_OF_DAY) : get(null, Calendar.HOUR_OF_DAY) / 12;
    }

    private int month() {
        return temporal != null ? temporal.get(ChronoField.MONTH_OF_YEAR) - 1 : get(null, Calendar.MONTH);
    }

    private int year() {
        return get(ChronoField.YEAR_OF_ERA, Calendar.YEAR);
    }

    private String zone() {
        if (temporal == null) {
            TimeZone zone = calendar != null ? calendar.getTimeZone() : TimeZone.getDefault();
            return zone.getDisplayName(get(null, Calendar.DST_OFFSET) != 0, TimeZone.SHORT, locale);
        }
        ZoneId id = temporal.query(TemporalQueries.zone());
        if (id == null) throw new IllegalFormatConversionException('Z', temporal.getClass());
        if (id instanceof ZoneOffset || !temporal.isSupported(ChronoField.INSTANT_SECONDS)) return id.getId();
        return TimeZone.getTimeZone(id.getId()).getDisplayName(id.getRules().isDaylightSavings(Instant.from(temporal)), TimeZone.SHORT, locale);
    }
}
