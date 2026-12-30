package java.time.format;

import java.util.Locale;

/** A part of the day, from a minute of it to another. */
final class DayPeriod {
    /** The first that has a time is the one for it. */
    private static final DayPeriod[] ROOT = {new DayPeriod(0, 720, "AM", "AM"), new DayPeriod(720, 1440, "PM", "PM")};
    private static final DayPeriod[] ENGLISH = english("AM", "a", "PM", "p");
    private static final DayPeriod[] UK = english("am", "am", "pm", "pm");

    private static DayPeriod[] english(String am, String amNarrow, String pm, String pmNarrow) {
        return new DayPeriod[] {
            new DayPeriod(0, 0, "midnight", "mi"),
            new DayPeriod(720, 720, "noon", "n"),
            new DayPeriod(1080, 1260, "in the evening", "in the evening"),
            new DayPeriod(360, 720, "in the morning", "in the morning"),
            new DayPeriod(720, 1080, "in the afternoon", "in the afternoon"),
            new DayPeriod(1260, 360, "at night", "at night"),
            new DayPeriod(0, 720, am, amNarrow),
            new DayPeriod(720, 1440, pm, pmNarrow),
        };
    }

    private final int from;
    private final int to;
    private final String name;
    private final String narrow;

    private DayPeriod(int from, int to, String name, String narrow) {
        this.from = from;
        this.to = to;
        this.name = name;
        this.narrow = narrow;
    }

    static DayPeriod[] all(Locale locale) {
        return locale.getLanguage().isEmpty() ? ROOT : locale.getCountry().equals("GB") ? UK : ENGLISH;
    }

    static DayPeriod of(Locale locale, long minutes) {
        for (DayPeriod period : all(locale)) if (period.includes(minutes)) return period;
        throw new Error("no part of the day");
    }

    String name(TextStyle style) {
        return style.asNormal() == TextStyle.NARROW ? narrow : name;
    }

    boolean includes(long minutes) {
        if (from == to) return minutes == from;
        return from < to ? minutes >= from && minutes < to : minutes >= from || minutes < to;
    }

    long middle() {
        return (from + (to < from ? to + 1440 : to)) / 2 % 1440;
    }

    public String toString() {
        return "DayPeriod(" + time(from) + (from == to ? "" : "-" + time(to)) + ")";
    }

    private static String time(int minutes) {
        return "" + (char) ('0' + minutes / 600) + (char) ('0' + minutes / 60 % 10) + ":" + (char) ('0' + minutes % 60 / 10) + (char) ('0' + minutes % 10);
    }
}
