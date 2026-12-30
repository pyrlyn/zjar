package sun.util.resources;

import java.time.ZoneId;
import java.time.format.FormatStyle;
import java.time.format.TextStyle;
import java.time.temporal.ChronoField;
import java.time.temporal.IsoFields;
import java.time.temporal.TemporalField;
import java.time.zone.ZoneRulesProvider;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** The words of the locales that there are. */
public final class Texts {
    private static final String[] DAYS = {"Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"};
    private static final String[] DAYS_SHORT = {"Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"};
    private static final String[] DAYS_NARROW = {"M", "T", "W", "T", "F", "S", "S"};
    private static final String[] MONTHS = {"January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December"};
    private static final String[] MONTHS_SHORT = {"Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"};
    private static final String[] MONTHS_SHORT_UK = {"Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sept", "Oct", "Nov", "Dec"};
    private static final String[] MONTHS_NARROW = {"J", "F", "M", "A", "M", "J", "J", "A", "S", "O", "N", "D"};
    private static final String[] MONTHS_NUMBERS = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11", "12"};
    private static final String[] HALVES = {"AM", "PM"};
    private static final String[] HALVES_UK = {"am", "pm"};
    private static final String[] HALVES_NARROW = {"a", "p"};
    private static final String[] ERAS = {"Before Christ", "Anno Domini"};
    private static final String[] ERAS_ROOT = {"BCE", "CE"};
    private static final String[] ERAS_SHORT = {"BC", "AD"};
    private static final String[] ERAS_NARROW = {"B", "A"};
    private static final String[] QUARTERS = {"1st quarter", "2nd quarter", "3rd quarter", "4th quarter"};
    private static final String[] QUARTERS_SHORT = {"Q1", "Q2", "Q3", "Q4"};
    private static final String[] QUARTERS_NARROW = {"1", "2", "3", "4"};

    private Texts() {}

    /** Ends the program, because it cannot do what Java does. */
    public static void stop(String what, Locale locale) {
        stop(what + ' ' + locale);
    }

    private static native void stop(String what);

    /** Whether the words of the locale are here. */
    public static boolean has(Locale locale) {
        String language = locale.getLanguage(), country = locale.getCountry();
        return locale.getVariant().isEmpty() && locale.getScript().isEmpty() && !Numbers.hasOwnRules(locale)
            && (language.isEmpty() || language.equals("en") && (country.isEmpty() || country.equals("US") || country.equals("GB")));
    }

    /** Goes on only for such a locale. */
    public static void need(Locale locale) {
        if (!has(locale)) stop("words in the locale", locale);
    }

    private static boolean root(Locale locale) {
        need(locale);
        return locale.getLanguage().isEmpty();
    }

    private static boolean uk(Locale locale) {
        return locale.getLanguage().equals("en") && locale.getCountry().equals("GB");
    }

    /** From the lowest value of the field, or null if the field has no words. */
    public static String[] of(TemporalField field, TextStyle style, Locale locale) {
        boolean root = root(locale);
        boolean full = style.asNormal() == TextStyle.FULL;
        boolean narrow = style.asNormal() == TextStyle.NARROW;
        if (field == ChronoField.DAY_OF_WEEK) return full && !root ? DAYS : narrow ? DAYS_NARROW : DAYS_SHORT;
        if (field == ChronoField.MONTH_OF_YEAR) {
            if (root) return narrow ? MONTHS_NUMBERS : MONTHS_SHORT;
            return full ? MONTHS : narrow ? MONTHS_NARROW : uk(locale) ? MONTHS_SHORT_UK : MONTHS_SHORT;
        }
        if (field == IsoFields.QUARTER_OF_YEAR) {
            if (narrow || root && style == TextStyle.SHORT_STANDALONE) return QUARTERS_NARROW;
            return full && !root ? QUARTERS : QUARTERS_SHORT;
        }
        if (style.isStandalone()) return null;
        if (field == ChronoField.AMPM_OF_DAY) return uk(locale) ? HALVES_UK : narrow && !root ? HALVES_NARROW : HALVES;
        if (field == ChronoField.ERA) return style == TextStyle.SHORT ? ERAS_SHORT : root ? ERAS_ROOT : full ? ERAS : ERAS_NARROW;
        return null;
    }

    /** Calendars also have them alone, and shorter ones. */
    public static String[] eras(TextStyle style, Locale locale) {
        return root(locale) ? ERAS_ROOT : style == TextStyle.FULL ? ERAS : style == TextStyle.SHORT ? ERAS_SHORT : ERAS_NARROW;
    }

    public static String pattern(FormatStyle dateStyle, FormatStyle timeStyle, Locale locale) {
        String time = timeStyle == null ? "" : time(timeStyle, root(locale) || uk(locale));
        if (dateStyle == null) return time;
        String date = root(locale) ? dateRoot(dateStyle) : uk(locale) ? dateUk(dateStyle) : date(dateStyle);
        if (timeStyle == null) return date;
        if (root(locale)) return date + ' ' + time;
        return date + (dateStyle.ordinal() < 2 && timeStyle.ordinal() < 2 ? " 'at' " : ", ") + time;
    }

    private static String time(FormatStyle style, boolean of24) {
        String text = (of24 ? "HH" : "h") + (style == FormatStyle.SHORT ? ":mm" : ":mm:ss") + (of24 ? "" : " a");
        return style == FormatStyle.FULL ? text + " zzzz" : style == FormatStyle.LONG ? text + " z" : text;
    }

    private static String dateRoot(FormatStyle style) {
        switch (style) {
            case FULL: return "y MMMM d, EEEE";
            case LONG: return "y MMMM d";
            case MEDIUM: return "y MMM d";
            default: return "y-MM-dd";
        }
    }

    private static String dateUk(FormatStyle style) {
        switch (style) {
            case FULL: return "EEEE, d MMMM y";
            case LONG: return "d MMMM y";
            case MEDIUM: return "d MMM y";
            default: return "dd/MM/y";
        }
    }

    private static String date(FormatStyle style) {
        switch (style) {
            case FULL: return "EEEE, MMMM d, y";
            case LONG: return "MMMM d, y";
            case MEDIUM: return "MMM d, y";
            default: return "M/d/yy";
        }
    }

    /** Of one language and country. */
    public static final class Zones {
        private static final Zones ROOT = new Zones(ZoneNames.PLACES_ROOT, ZoneNames.NAMES_ROOT, ZoneNames.FULL_ROOT, ZoneNames.SHORT_ROOT);
        private static final Zones UK = new Zones(ZoneNames.PLACES_UK, ZoneNames.NAMES_UK, ZoneNames.FULL_UK, ZoneNames.SHORT_UK);
        private static final Zones ENGLISH = new Zones(ZoneNames.PLACES, ZoneNames.NAMES, ZoneNames.FULL, ZoneNames.SHORT);

        private final String[] ids;
        private final Map<String, String[]> names = new HashMap<>(1024);
        public final Names full;
        public final Names small;

        private Zones(String places, String names, String full, String small) {
            String[] sets = lines(names);
            ids = lines(places);
            for (int i = 0; i < ids.length; i++) {
                int space = ids[i].indexOf(' ');
                String id = ids[i].substring(0, space);
                this.names.put(id, cut(sets[Integer.parseInt(ids[i].substring(space + 1))], '|'));
                ids[i] = id;
            }
            this.full = new Names(full);
            this.small = new Names(small);
        }

        public static Zones of(Locale locale) {
            return root(locale) ? ROOT : uk(locale) ? UK : ENGLISH;
        }

        /** `kind` is 0 without a time, 1 in standard time and 2 in summer. Null without a name. */
        public String name(String id, TextStyle style, int kind) {
            String[] all = style == TextStyle.NARROW ? null : names.get(id);
            return all == null ? null : all[kind * 2 + (style.asNormal() == TextStyle.FULL ? 0 : 1)];
        }
    }

    /** For each zone its id and its names in standard time, in summer and without a time, each a long and a short one. */
    public static String[][] zones(Locale locale) {
        Zones zones = Zones.of(locale);
        String[][] rows = new String[root(locale) ? ZoneNames.ROWS_ROOT : uk(locale) ? ZoneNames.ROWS_UK : ZoneNames.ROWS][];
        for (int i = 0; i < rows.length; i++) {
            String[] all = zones.names.get(zones.ids[i]);
            rows[i] = new String[] {zones.ids[i], all[2], all[3], all[4], all[5], all[0], all[1]};
        }
        return rows;
    }

    private static String[] lines(String text) {
        return cut(text, '\n');
    }

    static String[] cut(String text, char at) {
        int count = 1;
        for (int i = 0; i < text.length(); i++) if (text.charAt(i) == at) count++;
        String[] parts = new String[count];
        int start = 0;
        for (int i = 0; i < count; i++) {
            int end = text.indexOf(at, start);
            parts[i] = text.substring(start, end < 0 ? text.length() : end);
            start = end + 1;
        }
        return parts;
    }

    /** What the text of a zone may be, and the zone that it means. */
    public static final class Names {
        public static final Names IDS = new Names("");

        private final HashMap<String, String> exact = new HashMap<>(1024);
        private final HashMap<String, String> folded = new HashMap<>(1024);
        private int longest;

        Names(String table) {
            for (String id : ZoneRulesProvider.getAvailableZoneIds()) add(id, id);
            if (table.isEmpty()) return;
            for (String line : lines(table)) {
                int bar = line.indexOf('|');
                add(line.substring(0, bar), line.substring(bar + 1));
            }
        }

        private Names(Names other) {
            exact.putAll(other.exact);
            folded.putAll(other.folded);
            longest = other.longest;
        }

        /** With the names of some zones for these, where others have them too. */
        public Names preferring(Set<ZoneId> zones, Zones names, TextStyle style) {
            if (zones == null || zones.isEmpty()) return this;
            Names result = new Names(this);
            for (ZoneId zone : zones) {
                for (int kind = 0; kind < 3; kind++) {
                    String name = names.name(zone.getId(), style, kind);
                    if (name != null && exact.containsKey(name)) result.add(name, zone.getId());
                }
            }
            return result;
        }

        /** Without an id, the name has no meaning. */
        private void add(String name, String id) {
            if (id.isEmpty()) {
                exact.remove(name);
                folded.remove(fold(name));
                return;
            }
            exact.put(name, id);
            folded.put(fold(name), id);
            longest = Math.max(longest, name.length());
        }

        public static String fold(String text) {
            return text.toUpperCase(Locale.ROOT).toLowerCase(Locale.ROOT);
        }

        /** The longest that the text has at that place, or null. */
        public String find(CharSequence text, int position, boolean caseSensitive, int[] length) {
            for (int size = Math.min(longest, text.length() - position); size > 0; size--) {
                String part = text.subSequence(position, position + size).toString();
                String id = caseSensitive ? exact.get(part) : folded.get(fold(part));
                if (id == null) continue;
                length[0] = size;
                return id;
            }
            return null;
        }
    }
}
