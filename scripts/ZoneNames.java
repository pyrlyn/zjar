import java.text.DateFormatSymbols;
import java.text.ParsePosition;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.TextStyle;
import java.time.temporal.TemporalAccessor;
import java.time.temporal.TemporalQueries;
import java.time.zone.ZoneOffsetTransition;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Prints library/sun/util/resources/ZoneNames.java: what the formatters and
 * TimeZone of the pinned Java write for each time zone, and which zone they read in each name.
 */
class ZoneNames {
    static final Set<String> IDS = new TreeSet<>(ZoneId.getAvailableZoneIds());
    static final TextStyle[] STYLES = {TextStyle.FULL, TextStyle.SHORT};

    /** A time with or without daylight saving, or null. */
    static Instant when(ZoneId zone, boolean daylight) {
        Instant time = Instant.parse("2026-01-01T00:00:00Z");
        while (zone.getRules().isDaylightSavings(time) != daylight) {
            ZoneOffsetTransition before = zone.getRules().previousTransition(time);
            if (before == null) return null;
            time = before.getInstant().minusSeconds(1);
        }
        return time;
    }

    static DateTimeFormatter formatter(TextStyle style, Locale locale) {
        return new DateTimeFormatterBuilder().appendZoneText(style).toFormatter(locale);
    }

    static String old(String id, boolean daylight, TextStyle style, Locale locale) {
        return TimeZone.getTimeZone(id).getDisplayName(daylight, style == TextStyle.FULL ? TimeZone.LONG : TimeZone.SHORT, locale);
    }

    static void place(String id, List<String> own, List<String> sets, List<String> places) {
        String set = String.join("|", own);
        if (!sets.contains(set)) sets.add(set);
        places.add(id + " " + sets.indexOf(set));
    }

    static void print(String name, List<String> lines) {
        System.out.println();
        System.out.println("    static final String " + name + " = \"\"");
        for (int i = 0; i < lines.size(); i++) System.out.println("            + \"" + lines.get(i) + (i < lines.size() - 1 ? "\\n\"" : "\";"));
    }

    public static void main(String[] args) {
        System.out.println("package sun.util.resources;");
        System.out.println();
        System.out.println("/** Made by scripts/ZoneNames.java from what the pinned Java writes and reads. */");
        System.out.println("final class ZoneNames {");
        System.out.println("    private ZoneNames() {}");
        for (Locale locale : List.of(Locale.ROOT, Locale.ENGLISH, Locale.UK)) {
            String suffix = locale == Locale.ROOT ? "_ROOT" : locale == Locale.UK ? "_UK" : "";
            List<String> sets = new ArrayList<>();
            List<String> places = new ArrayList<>();
            Set<String> names = new TreeSet<>();
            // The zones of DateFormatSymbols come first, in its order.
            Map<String, String[]> table = new LinkedHashMap<>();
            for (String[] row : DateFormatSymbols.getInstance(locale).getZoneStrings()) table.put(row[0], row);
            Set<String> ids = new LinkedHashSet<>(table.keySet());
            ids.addAll(IDS);
            for (String id : ids) {
                if (!IDS.contains(id)) {
                    // The formatters do not have this one.
                    String[] row = table.get(id);
                    place(id, List.of(row[5], row[6], row[1], row[2], row[3], row[4]), sets, places);
                    continue;
                }
                ZoneId zone = ZoneId.of(id);
                List<String> own = new ArrayList<>();
                for (TextStyle style : STYLES) own.add(zone.getDisplayName(style, locale));
                for (boolean daylight : new boolean[] {false, true}) {
                    Instant time = when(zone, daylight);
                    // TimeZone has a name also for a summer that the zone does not have.
                    for (TextStyle style : STYLES) own.add(time == null ? old(id, daylight, style, locale) : formatter(style, locale).format(time.atZone(zone)));
                }
                names.addAll(own);
                for (int style = 0; style < 2; style++) {
                    names.add(TimeZone.getTimeZone(id).getDisplayName(false, style, locale));
                    names.add(TimeZone.getTimeZone(id).getDisplayName(true, style, locale));
                }
                place(id, own, sets, places);
            }
            // The formatters do not have these zones, so they need no name without a time.
            for (String id : new TreeSet<>(ZoneId.SHORT_IDS.keySet())) {
                if (ids.contains(id)) continue;
                List<String> own = new ArrayList<>(List.of("", ""));
                for (boolean daylight : new boolean[] {false, true}) {
                    for (TextStyle style : STYLES) own.add(old(id, daylight, style, locale));
                }
                place(id, own, sets, places);
            }
            System.out.println();
            System.out.println("    static final int ROWS" + suffix + " = " + table.size() + ";");
            print("PLACES" + suffix, places);
            print("NAMES" + suffix, sets);
            for (TextStyle style : STYLES) {
                Map<String, String> read = new TreeMap<>();
                names.addAll(IDS);
                for (String name : names) {
                    if (name.isEmpty() || name.matches("(UTC|GMT|UT)[-+].*")) continue;
                    // What follows keeps Java from reading "UTC" and "GMT" as the start of an offset.
                    ParsePosition position = new ParsePosition(0);
                    TemporalAccessor parsed = formatter(style, locale).parseUnresolved(name + "\u0001", position);
                    String id = parsed == null || position.getIndex() < name.length() ? "" : parsed.query(TemporalQueries.zoneId()).getId();
                    // Of an id, only if it does not stand for itself.
                    if (!IDS.contains(name) && !id.isEmpty() || IDS.contains(name) && !id.equals(name)) read.put(name, id);
                }
                List<String> lines = new ArrayList<>();
                read.forEach((name, id) -> lines.add(name + "|" + id));
                print(style + suffix, lines);
            }
        }
        System.out.println("}");
    }
}
