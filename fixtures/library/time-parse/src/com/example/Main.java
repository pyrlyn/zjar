package com.example;

import java.text.ParsePosition;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.time.format.SignStyle;
import java.time.format.TextStyle;
import java.time.temporal.ChronoField;
import java.time.temporal.IsoFields;
import java.time.temporal.JulianFields;
import java.time.temporal.TemporalAccessor;
import java.time.temporal.TemporalField;
import java.time.temporal.TemporalQueries;
import java.time.temporal.WeekFields;
import java.util.Locale;

/** Texts of many forms, right and wrong ones, and what a formatter makes of them. */
public class Main {
    static final Locale[] LOCALES = {Locale.ROOT, Locale.ENGLISH, Locale.US, Locale.UK};
    static final ResolverStyle[] STYLES = ResolverStyle.values();
    static final TemporalField[] FIELDS = {
        ChronoField.NANO_OF_SECOND, ChronoField.MICRO_OF_SECOND, ChronoField.MILLI_OF_SECOND, ChronoField.NANO_OF_DAY, ChronoField.SECOND_OF_MINUTE,
        ChronoField.SECOND_OF_DAY, ChronoField.MINUTE_OF_HOUR, ChronoField.MINUTE_OF_DAY, ChronoField.HOUR_OF_AMPM, ChronoField.HOUR_OF_DAY,
        ChronoField.AMPM_OF_DAY, ChronoField.DAY_OF_WEEK, ChronoField.DAY_OF_MONTH, ChronoField.DAY_OF_YEAR, ChronoField.EPOCH_DAY,
        ChronoField.ALIGNED_DAY_OF_WEEK_IN_MONTH, ChronoField.MONTH_OF_YEAR, ChronoField.YEAR_OF_ERA, ChronoField.YEAR, ChronoField.ERA, ChronoField.INSTANT_SECONDS, ChronoField.OFFSET_SECONDS,
        IsoFields.QUARTER_OF_YEAR, IsoFields.WEEK_OF_WEEK_BASED_YEAR, IsoFields.WEEK_BASED_YEAR, IsoFields.DAY_OF_QUARTER, JulianFields.MODIFIED_JULIAN_DAY,
        WeekFields.SUNDAY_START.weekOfYear(), WeekFields.SUNDAY_START.weekOfWeekBasedYear(), WeekFields.SUNDAY_START.weekBasedYear(),
    };
    static final String[] PATTERNS = {
        "yyyy-MM-dd", "uuuuMMdd", "yyMMdd", "yMMdd", "y-M-d", "yyyyy-D", "uuuu-DDD", "yyyyMMddHHmmss", "yyyyMMddHHmmssSSS", "HHmmssSSSSSS", "HHmm", "Hmm", "Hmmss",
        "H:m:s", "h:mm a", "h:mm:ss a", "K a", "k:mm", "hh 'o''clock' a", "HH:mm[:ss[.SSS]]", "HH:mm[:ss][ a]", "[yyyy-][MM-]dd", "[HH][:mm]",
        "EEE, d MMM yyyy", "EEEE d MMMM y", "MMM d", "LLLL yyyy", "MMMMM d", "E d.M.yy", "d MMM yyyy G", "yyyy G", "GGGG y MM dd", "u-MM-dd G",
        "YYYY-'W'ww-e", "YYYY w E", "yyyy MM W E", "Y-w-c", "yyyy-'Q'q", "yyyy QQQ", "u QQQQ", "g", "A", "n", "N", "HH:mm:ss.n", "yyyy-MM-dd HH:mm z", "HH:mm X", "HH:mm XXX", "HH:mmZ", "HH:mm ZZZZ", "HH:mm ZZZZZ", "HH:mm O", "HH:mm OOOO", "HH:mm x", "HH:mm xx", "HHX",
        "yyyy-MM-dd'T'HH:mm:ssXXX'['VV']'", "yyyy-MM-dd HH:mm VV", "ppH:mm", "ppppy M", "pppHH", "h B", "B", "h:mm BBBB", "BBBBB h", "H B", "a", "yyyy-MM-dd B", "F M y", "dd/MM/yy HH:mm",
    };
    static final String[] PIECES = {
        "1", "2", "07", "12", "24", "31", "59", "60", "99", "366", "1999", "2024", "2023", "+", "-", ":", ".", " ", "/", "T", "Z", "am", "AM", "PM", "pm", "Mon", "Monday", "thu", "FRI", "Jan", "January", "Feb", "February", "SEPT", "Sep", "Q1", "Q3", "3rd quarter",
        "BC", "AD", "BCE", "CE", "Anno Domini", "GMT", "UTC", "GMT+2", "GMT+02:00", "UT", "+01:00", "-05", "+0530", "+01:00:30", "Europe/Paris", "CET", "PST", "Pacific Standard Time", "America/New_York", "in the morning", "noon", "midnight", "at night", "in the evening", "0", "00", "x", ",", "'", "W",
    };

    static long state = 0x7a6a61725L;

    static int next(int bound) {
        state ^= state << 13;
        state ^= state >>> 7;
        state ^= state << 17;
        return (int) Long.remainderUnsigned(state, bound);
    }

    static String describe(TemporalAccessor parsed) {
        StringBuilder text = new StringBuilder();
        text.append(parsed.query(TemporalQueries.localDate())).append(' ').append(parsed.query(TemporalQueries.localTime())).append(' ').append(parsed.query(TemporalQueries.zoneId())).append(' ').append(parsed.query(TemporalQueries.offset()));
        text.append(' ').append(parsed.query(DateTimeFormatter.parsedExcessDays()));
        if (parsed.query(DateTimeFormatter.parsedLeapSecond())) text.append(" leap");
        for (int i = 0; i < FIELDS.length; i++) if (parsed.isSupported(FIELDS[i])) text.append(' ').append(i).append('=').append(parsed.getLong(FIELDS[i]));
        return text.toString();
    }

    /** The order of the fields in the texts of Java is that of a HashMap with the addresses of the fields. */
    static void show(String name, DateTimeFormatter formatter, String text) {
        String result;
        try {
            result = describe(formatter.parse(text));
        } catch (DateTimeParseException e) {
            String message = e.getMessage();
            result = (message.contains("{") ? message.substring(0, message.indexOf('{')) : message) + " at " + e.getErrorIndex() + (e.getCause() == null ? "" : " cause " + e.getCause().getClass().getName());
        } catch (RuntimeException e) {
            result = e.toString();
        }
        System.out.println(name + " <" + text + "> " + result);
    }

    static final ZonedDateTime[] TIMES = {
        ZonedDateTime.of(2024, 2, 29, 0, 0, 0, 0, ZoneOffset.UTC), ZonedDateTime.of(1999, 12, 31, 23, 59, 59, 999_999_999, ZoneId.of("Europe/Paris")), ZonedDateTime.of(2023, 7, 4, 12, 0, 5, 120_000_000, ZoneId.of("America/New_York")),
        ZonedDateTime.of(-44, 3, 15, 9, 7, 0, 5, ZoneOffset.ofHoursMinutesSeconds(1, 2, 3)), ZonedDateTime.of(12345, 9, 1, 18, 30, 0, 0, ZoneId.of("Asia/Kolkata")), ZonedDateTime.of(2016, 10, 30, 2, 30, 0, 0, ZoneId.of("Europe/London")),
    };

    static String mutate(String text) {
        StringBuilder result = new StringBuilder(text);
        for (int i = next(3); i > 0; i--) {
            int at = next(result.length() + 1);
            switch (next(5)) {
                case 0: result.insert(at, PIECES[next(PIECES.length)]); break;
                case 1: if (at < result.length()) result.deleteCharAt(at); break;
                case 2: if (at < result.length()) result.setCharAt(at, (char) ('0' + next(10))); break;
                case 3: result.setLength(at); break;
                default: return result.toString().toLowerCase(Locale.ROOT);
            }
        }
        return result.toString();
    }

    static void patterns(int rounds) {
        for (String pattern : PATTERNS) {
            for (int i = 0; i < rounds; i++) {
                Locale locale = LOCALES[next(LOCALES.length)];
                ResolverStyle style = STYLES[next(3)];
                boolean lenient = next(3) == 0;
                boolean anyCase = next(3) == 0;
                DateTimeFormatterBuilder builder = new DateTimeFormatterBuilder();
                if (lenient) builder.parseLenient();
                if (anyCase) builder.parseCaseInsensitive();
                DateTimeFormatter formatter = builder.appendPattern(pattern).toFormatter(locale).withResolverStyle(style);
                String text;
                try {
                    text = formatter.format(TIMES[next(TIMES.length)]);
                } catch (DateTimeException | IndexOutOfBoundsException e) {
                    text = e.getMessage();
                }
                show(pattern + " " + locale + " " + style + (lenient ? " lenient" : "") + (anyCase ? " any" : ""), formatter, mutate(text));
            }
        }
    }

    static void offsets(int rounds) {
        String[] patterns = {
            "+HH", "+HHmm", "+HH:mm", "+HHMM", "+HH:MM", "+HHMMss", "+HH:MM:ss", "+HHMMSS", "+HH:MM:SS", "+HHmmss", "+HH:mm:ss",
            "+H", "+Hmm", "+H:mm", "+HMM", "+H:MM", "+HMMss", "+H:MM:ss", "+HMMSS", "+H:MM:SS", "+Hmmss", "+H:mm:ss",
        };
        String[] none = {"Z", "", "+00:00", "x'y"};
        String[] parts = {"0", "1", "2", "5", "6", "9", "00", "12", "23", "24", "59", "60", ":", ":", ":", "a", "-", " "};
        int[] totals = {0, 3600, -3600, 36000, 5400, -5400, 5, -65, 3605, -45296, 64800, -64800};
        for (String pattern : patterns) {
            StringBuilder line = new StringBuilder(pattern);
            DateTimeFormatter printer = new DateTimeFormatterBuilder().appendOffset(pattern, none[next(4)]).toFormatter();
            for (int total : totals) line.append(' ').append(printer.format(ZoneOffset.ofTotalSeconds(total)));
            System.out.println(line);
            for (int i = 0; i < rounds; i++) {
                DateTimeFormatterBuilder builder = new DateTimeFormatterBuilder();
                boolean lenient = next(2) == 0;
                if (lenient) builder.parseLenient();
                String zero = none[next(4)];
                DateTimeFormatter formatter = builder.appendOffset(pattern, zero).toFormatter();
                StringBuilder text = new StringBuilder(next(8) == 0 ? "" : next(2) == 0 ? "+" : "-");
                for (int j = next(8); j > 0; j--) text.append(parts[next(parts.length)]);
                ParsePosition position = new ParsePosition(0);
                String result;
                try {
                    TemporalAccessor parsed = formatter.parseUnresolved(text, position);
                    result = parsed == null ? "null" : "" + (parsed.isSupported(ChronoField.OFFSET_SECONDS) ? parsed.getLong(ChronoField.OFFSET_SECONDS) : "none");
                } catch (DateTimeException | IndexOutOfBoundsException e) {
                    result = e.getMessage();
                }
                System.out.println(pattern + "," + zero + (lenient ? " lenient" : "") + " <" + text + "> " + result + " " + position);
            }
        }
    }

    static void values(int rounds) {
        SignStyle[] signs = SignStyle.values();
        String[] parts = {"0", "1", "7", "12", "345", "9999", "+", "-", "99999999", "x", "9223372036854775807", "9223372036854775808"};
        for (int i = 0; i < rounds; i++) {
            int min = 1 + next(6);
            int max = next(4) == 0 ? 19 : min + next(4);
            SignStyle sign = signs[next(5)];
            boolean lenient = next(2) == 0;
            DateTimeFormatterBuilder builder = new DateTimeFormatterBuilder();
            if (lenient) builder.parseLenient();
            int kind = next(6);
            if (kind == 0) builder.appendValueReduced(ChronoField.YEAR, Math.min(min, 4), Math.min(max, 6), 1950 + next(100));
            else if (kind == 1) builder.appendFraction(ChronoField.NANO_OF_SECOND, min, Math.min(max, 9), next(2) == 0);
            else builder.appendValue(ChronoField.YEAR, min, max, sign);
            int width = next(5);
            if (width > 0) builder.appendValue(ChronoField.DAY_OF_YEAR, width);
            if (next(4) == 0) builder.appendValue(ChronoField.EPOCH_DAY, 2);
            DateTimeFormatter formatter = builder.toFormatter();
            StringBuilder text = new StringBuilder(next(3) == 0 ? next(2) == 0 ? "+" : "-" : kind == 1 && next(2) == 0 ? "." : "");
            for (int j = 1 + next(4); j > 0; j--) text.append(parts[next(parts.length)]);
            ParsePosition position = new ParsePosition(0);
            String result;
            try {
                TemporalAccessor parsed = formatter.parseUnresolved(text, position);
                result = "null";
                if (parsed != null) {
                    result = "";
                    for (TemporalField field : FIELDS) if (field instanceof ChronoField && parsed.isSupported(field)) result += field + "=" + parsed.getLong(field) + " ";
                }
            } catch (DateTimeException | IndexOutOfBoundsException e) {
                result = e.getMessage();
            }
            System.out.println(formatter + (lenient ? " lenient" : "") + " <" + text + "> " + result + " " + position);
        }
    }

    static void zones(int rounds) {
        String[] parts = {"UTC", "GMT", "UT", "Z", "GMT0", "+01", "-1", "+01:30", "+5:3", "0", "Europe/", "Paris", "America/Argentina/", "Buenos_Aires", "EST", "EST5EDT", "Etc/GMT+5", "CEST", "Central European Summer Time", "British Summer Time", "BST", " ", "x", "Asia/Tokyo", "JST", "Japan Standard Time", "utc", "+18:00", "+18:01", "Central European Time", "GMT-05:00"};
        for (int i = 0; i < rounds; i++) {
            DateTimeFormatterBuilder builder = new DateTimeFormatterBuilder();
            boolean anyCase = next(3) == 0;
            if (anyCase) builder.parseCaseInsensitive();
            int kind = next(6);
            if (kind == 0) builder.appendZoneId();
            else if (kind == 1) builder.appendZoneRegionId();
            else if (kind == 2) builder.appendZoneOrOffsetId();
            else if (kind == 3) builder.appendZoneText(TextStyle.FULL);
            else if (kind == 4) builder.appendZoneText(TextStyle.SHORT);
            else builder.appendLocalizedOffset(next(2) == 0 ? TextStyle.FULL : TextStyle.SHORT);
            Locale locale = LOCALES[next(LOCALES.length)];
            DateTimeFormatter formatter = builder.toFormatter(locale);
            StringBuilder text = new StringBuilder();
            for (int j = 1 + next(3); j > 0; j--) text.append(parts[next(parts.length)]);
            ParsePosition position = new ParsePosition(0);
            String result;
            try {
                TemporalAccessor parsed = formatter.parseUnresolved(text, position);
                result = parsed == null ? "null" : parsed.query(TemporalQueries.zoneId()) + " " + parsed.query(TemporalQueries.offset());
            } catch (DateTimeException | IndexOutOfBoundsException e) {
                result = e.getMessage();
            }
            System.out.println(formatter + " " + locale + (anyCase ? " any" : "") + " <" + text + "> " + result + " " + position);
        }
    }

    static void instants(int rounds) {
        for (int i = 0; i < rounds; i++) {
            int digits = next(12) - 1;
            DateTimeFormatter formatter = new DateTimeFormatterBuilder().appendInstant(Math.min(digits, 9)).toFormatter();
            if (digits == 10) formatter = DateTimeFormatter.ISO_INSTANT;
            long seconds = next(3) == 0 ? next(1000) - 500 : ((long) next(1 << 30) << next(16)) * (next(2) == 0 ? 1 : -1);
            if (Math.abs(seconds) > 31_556_889_864_403_199L) seconds /= 4096;
            java.time.Instant instant = java.time.Instant.ofEpochSecond(seconds, next(2) == 0 ? 0 : next(1000) * (next(2) == 0 ? 1_000_000L : 1001L));
            String text = formatter.format(instant);
            System.out.println(formatter + " " + digits + " " + text);
            show("instant " + digits, formatter, mutate(text));
        }
        for (String text : new String[] {"2016-12-31T23:59:60Z", "2016-12-31T24:00:00Z", "2016-12-31T24:00:01Z", "2016-12-31T10:15:30+01:00", "2016-12-31T10:15:30", "+1000000000-12-31T23:59:59.999999999Z", "+1000000001-01-01T00:00:00Z", "2016-12-31T10:15Z"}) show("instant", DateTimeFormatter.ISO_INSTANT, text);
    }

    static void predefined() {
        DateTimeFormatter[] all = {
            DateTimeFormatter.ISO_LOCAL_DATE, DateTimeFormatter.ISO_OFFSET_DATE, DateTimeFormatter.ISO_DATE, DateTimeFormatter.ISO_LOCAL_TIME, DateTimeFormatter.ISO_OFFSET_TIME, DateTimeFormatter.ISO_TIME, DateTimeFormatter.ISO_LOCAL_DATE_TIME, DateTimeFormatter.ISO_OFFSET_DATE_TIME,
            DateTimeFormatter.ISO_ZONED_DATE_TIME, DateTimeFormatter.ISO_DATE_TIME, DateTimeFormatter.ISO_ORDINAL_DATE, DateTimeFormatter.ISO_WEEK_DATE, DateTimeFormatter.ISO_INSTANT, DateTimeFormatter.BASIC_ISO_DATE, DateTimeFormatter.RFC_1123_DATE_TIME,
        };
        for (int i = 0; i < all.length; i++) {
            for (ZonedDateTime time : TIMES) {
                String text;
                try {
                    text = all[i].format(time);
                } catch (DateTimeException | IndexOutOfBoundsException e) {
                    System.out.println(e.getMessage());
                    continue;
                }
                show("predefined " + i, all[i], text);
                for (int j = 0; j < 6; j++) show("predefined " + i, all[i], mutate(text));
            }
        }
    }

    static void queries() {
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd[ HH:mm[ VV]]", Locale.ENGLISH);
        for (String text : new String[] {"2024-05-06", "2024-05-06 07:08", "2024-05-06 07:08 Asia/Tokyo", "2024-05-06 25:08", "2024-02-30", "x".repeat(80), "2024-05-06 " + "y".repeat(80)}) {
            try {
                System.out.println(formatter.parseBest(text, ZonedDateTime::from, LocalDateTime::from, LocalDate::from));
            } catch (DateTimeParseException e) {
                System.out.println(e.getMessage() + " " + e.getErrorIndex() + " " + e.getParsedString().length());
            }
            try {
                System.out.println(formatter.parse(text, LocalDate::from));
            } catch (DateTimeParseException e) {
                System.out.println(e.getMessage());
            }
        }
        try {
            formatter.parseBest("2024-05-06", LocalTime::from, LocalDateTime::from);
        } catch (DateTimeParseException e) {
            System.out.println(e.getMessage());
        }
        try {
            formatter.parseBest("2024-05-06", LocalDate::from);
        } catch (IllegalArgumentException e) {
            System.out.println(e.getMessage());
        }
        try {
            LocalTime.parse("2024");
        } catch (DateTimeParseException e) {
            System.out.println(e.getMessage() + " " + e.getCause());
        }
        System.out.println(DateTimeFormatter.ofPattern("HH:mm").withResolverFields(ChronoField.HOUR_OF_DAY).parse("10:15", LocalTime::from));
        System.out.println(DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.of("Asia/Tokyo")).parse("10:15").query(TemporalQueries.zone()));
        System.out.println(new DateTimeFormatterBuilder().appendPattern("yyyy").parseDefaulting(ChronoField.MONTH_OF_YEAR, 6).parseDefaulting(ChronoField.DAY_OF_MONTH, 7).toFormatter().parse("2020", LocalDate::from));
        ParsePosition position = new ParsePosition(2);
        System.out.println(LocalDate.from(DateTimeFormatter.ISO_LOCAL_DATE.parse("xx2024-01-02yy", position)) + " " + position);
        System.out.println(new DateTimeFormatterBuilder().appendChronologyId().appendLiteral(' ').append(DateTimeFormatter.ISO_LOCAL_DATE).toFormatter().parse("ISO 2020-01-02", LocalDate::from));
    }

    public static void main(String[] args) {
        patterns(16);
        offsets(24);
        values(600);
        zones(400);
        instants(120);
        predefined();
        queries();
    }
}
