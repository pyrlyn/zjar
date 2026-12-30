package java.time;

import static java.time.temporal.ChronoField.OFFSET_SECONDS;

import java.io.InvalidObjectException;
import java.io.ObjectInputStream;
import java.io.Serializable;
import java.time.temporal.ChronoField;
import java.time.temporal.Temporal;
import java.time.temporal.TemporalAccessor;
import java.time.temporal.TemporalAdjuster;
import java.time.temporal.TemporalField;
import java.time.temporal.TemporalQueries;
import java.time.temporal.TemporalQuery;
import java.time.temporal.UnsupportedTemporalTypeException;
import java.time.temporal.ValueRange;
import java.time.zone.ZoneRules;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReferenceArray;

public final class ZoneOffset extends ZoneId implements TemporalAccessor, TemporalAdjuster, Comparable<ZoneOffset>, Serializable {
    private static final long serialVersionUID = 1;

    private static final int LAST = 18 * 3600;

    /** An offset of full quarters of an hour is always the same object. */
    private static final AtomicReferenceArray<ZoneOffset> QUARTERS = new AtomicReferenceArray<>(2 * LAST / 900 + 1);

    public static final ZoneOffset UTC = ofTotalSeconds(0);
    public static final ZoneOffset MIN = ofTotalSeconds(-LAST);
    public static final ZoneOffset MAX = ofTotalSeconds(LAST);

    private final int totalSeconds;
    private final String id;

    private ZoneOffset(int totalSeconds) {
        this.totalSeconds = totalSeconds;
        id = name(totalSeconds);
    }

    private static String name(int totalSeconds) {
        if (totalSeconds == 0) return "Z";
        int all = Math.abs(totalSeconds);
        StringBuilder text = new StringBuilder(9).append(totalSeconds < 0 ? '-' : '+');
        two(text, all / 3600);
        two(text.append(':'), all / 60 % 60);
        if (all % 60 != 0) two(text.append(':'), all % 60);
        return text.toString();
    }

    private static void two(StringBuilder text, int number) {
        text.append((char) ('0' + number / 10)).append((char) ('0' + number % 10));
    }

    public static ZoneOffset of(String offsetId) {
        Objects.requireNonNull(offsetId, "offsetId");
        if (offsetId.equals("Z")) return UTC;
        if (offsetId.length() == 2) offsetId = offsetId.charAt(0) + "0" + offsetId.charAt(1);
        int length = offsetId.length();
        if (length != 3 && length != 5 && length != 6 && length != 7 && length != 9) throw new DateTimeException("Invalid ID for ZoneOffset, invalid format: " + offsetId);
        boolean colons = length == 6 || length == 9;
        int hours = number(offsetId, 1, false);
        int minutes = length == 3 ? 0 : number(offsetId, colons ? 4 : 3, colons);
        int seconds = length < 7 ? 0 : number(offsetId, colons ? 7 : 5, colons);
        char sign = offsetId.charAt(0);
        if (sign != '+' && sign != '-') throw new DateTimeException("Invalid ID for ZoneOffset, plus/minus not found when expected: " + offsetId);
        return sign == '-' ? ofHoursMinutesSeconds(-hours, -minutes, -seconds) : ofHoursMinutesSeconds(hours, minutes, seconds);
    }

    private static int number(String offsetId, int at, boolean colon) {
        if (colon && offsetId.charAt(at - 1) != ':') throw new DateTimeException("Invalid ID for ZoneOffset, colon not found when expected: " + offsetId);
        char first = offsetId.charAt(at);
        char second = offsetId.charAt(at + 1);
        if (first < '0' || first > '9' || second < '0' || second > '9') throw new DateTimeException("Invalid ID for ZoneOffset, non numeric characters found: " + offsetId);
        return (first - '0') * 10 + second - '0';
    }

    public static ZoneOffset ofHours(int hours) {
        return ofHoursMinutesSeconds(hours, 0, 0);
    }

    public static ZoneOffset ofHoursMinutes(int hours, int minutes) {
        return ofHoursMinutesSeconds(hours, minutes, 0);
    }

    public static ZoneOffset ofHoursMinutesSeconds(int hours, int minutes, int seconds) {
        if (hours < -18 || hours > 18) throw new DateTimeException("Zone offset hours not in valid range: value " + hours + " is not in the range -18 to 18");
        if (hours > 0 && (minutes < 0 || seconds < 0)) throw new DateTimeException("Zone offset minutes and seconds must be positive because hours is positive");
        if (hours < 0 && (minutes > 0 || seconds > 0)) throw new DateTimeException("Zone offset minutes and seconds must be negative because hours is negative");
        if (minutes > 0 && seconds < 0 || minutes < 0 && seconds > 0) throw new DateTimeException("Zone offset minutes and seconds must have the same sign");
        if (minutes < -59 || minutes > 59) throw new DateTimeException("Zone offset minutes not in valid range: value " + minutes + " is not in the range -59 to 59");
        if (seconds < -59 || seconds > 59) throw new DateTimeException("Zone offset seconds not in valid range: value " + seconds + " is not in the range -59 to 59");
        return ofTotalSeconds(hours * 3600 + minutes * 60 + seconds);
    }

    public static ZoneOffset from(TemporalAccessor temporal) {
        Objects.requireNonNull(temporal, "temporal");
        ZoneOffset offset = temporal.query(TemporalQueries.offset());
        if (offset == null) throw LocalDate.unable("ZoneOffset", temporal, null);
        return offset;
    }

    public static ZoneOffset ofTotalSeconds(int totalSeconds) {
        if (totalSeconds < -LAST || totalSeconds > LAST) throw new DateTimeException("Zone offset not in valid range: -18:00 to +18:00");
        if (totalSeconds % 900 != 0) return new ZoneOffset(totalSeconds);
        int at = (totalSeconds + LAST) / 900;
        ZoneOffset offset = QUARTERS.get(at);
        if (offset != null) return offset;
        QUARTERS.compareAndSet(at, null, new ZoneOffset(totalSeconds));
        return QUARTERS.get(at);
    }

    public int getTotalSeconds() {
        return totalSeconds;
    }

    public String getId() {
        return id;
    }

    public ZoneRules getRules() {
        return ZoneRules.of(this);
    }

    public boolean isSupported(TemporalField field) {
        return field instanceof ChronoField ? field == OFFSET_SECONDS : field != null && field.isSupportedBy(this);
    }

    public ValueRange range(TemporalField field) {
        return TemporalAccessor.super.range(field);
    }

    public int get(TemporalField field) {
        if (field == OFFSET_SECONDS) return totalSeconds;
        if (field instanceof ChronoField) throw new UnsupportedTemporalTypeException("Unsupported field: " + field);
        return range(field).checkValidIntValue(getLong(field), field);
    }

    public long getLong(TemporalField field) {
        if (field == OFFSET_SECONDS) return totalSeconds;
        if (field instanceof ChronoField) throw new UnsupportedTemporalTypeException("Unsupported field: " + field);
        return field.getFrom(this);
    }

    @SuppressWarnings("unchecked")
    public <R> R query(TemporalQuery<R> query) {
        return query == TemporalQueries.offset() || query == TemporalQueries.zone() ? (R) this : TemporalAccessor.super.query(query);
    }

    public Temporal adjustInto(Temporal temporal) {
        return temporal.with(OFFSET_SECONDS, totalSeconds);
    }

    public int compareTo(ZoneOffset other) {
        return other.totalSeconds - totalSeconds;
    }

    public boolean equals(Object obj) {
        return obj instanceof ZoneOffset && totalSeconds == ((ZoneOffset) obj).totalSeconds;
    }

    public int hashCode() {
        return totalSeconds;
    }

    public String toString() {
        return id;
    }

    private Object writeReplace() {
        return new Ser(Ser.ZONE_OFFSET, this);
    }

    private void readObject(ObjectInputStream s) throws InvalidObjectException {
        throw new InvalidObjectException("Deserialization via serialization delegate");
    }
}
