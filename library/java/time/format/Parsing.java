package java.time.format;

import java.time.ZoneId;
import java.time.chrono.Chronology;
import java.time.chrono.IsoChronology;
import java.time.temporal.TemporalAccessor;
import java.time.temporal.TemporalField;
import java.util.ArrayList;
import java.util.Set;

/** What a formatter has read so far. */
final class Parsing {
    final DateTimeFormatter formatter;
    final DecimalStyle style;
    boolean caseSensitive = true;
    boolean strict = true;
    /** The last is of the innermost optional section. */
    private final ArrayList<Parsed> parsed = new ArrayList<>();

    Parsing(DateTimeFormatter formatter) {
        this.formatter = formatter;
        style = formatter.getDecimalStyle();
        parsed.add(new Parsed());
    }

    /** With the same settings and nothing read. */
    Parsing copy() {
        Parsing copy = new Parsing(formatter);
        copy.caseSensitive = caseSensitive;
        copy.strict = strict;
        return copy;
    }

    Parsed current() {
        return parsed.get(parsed.size() - 1);
    }

    void startOptional() {
        parsed.add(current().copy());
    }

    void endOptional(boolean successful) {
        parsed.remove(parsed.size() - (successful ? 2 : 1));
    }

    boolean same(char one, char other) {
        if (one == other) return true;
        if (caseSensitive) return false;
        char upper = Character.toUpperCase(one);
        char otherUpper = Character.toUpperCase(other);
        return upper == otherUpper || Character.toLowerCase(upper) == Character.toLowerCase(otherUpper);
    }

    /** Whether the text goes on with `part`. */
    boolean has(CharSequence text, int position, CharSequence part) {
        if (position + part.length() > text.length()) return false;
        for (int i = 0; i < part.length(); i++) if (!same(text.charAt(position + i), part.charAt(i))) return false;
        return true;
    }

    Chronology chronology() {
        if (current().chrono != null) return current().chrono;
        return formatter.getChronology() != null ? formatter.getChronology() : IsoChronology.INSTANCE;
    }

    Long value(TemporalField field) {
        return current().fields.get(field);
    }

    /** Gives where to go on, or the complement of `errorPos` if the field has another value. */
    int put(TemporalField field, long value, int errorPos, int successPos) {
        Long old = current().fields.put(field, value);
        return old != null && old != value ? ~errorPos : successPos;
    }

    void put(ZoneId zone) {
        current().zone = zone;
    }

    TemporalAccessor resolved(ResolverStyle resolverStyle, Set<TemporalField> resolverFields) {
        Parsed result = current();
        if (result.chrono == null) result.chrono = chronology();
        if (result.zone == null) result.zone = formatter.getZone();
        return result.resolve(resolverStyle, resolverFields);
    }

    public String toString() {
        return current().toString();
    }
}
