package java.nio.file.attribute;

import java.time.Instant;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

public final class FileTime implements Comparable<FileTime> {
    private static final long BILLION = 1_000_000_000L;
    /** The first and the last second that a text can show, 1,000,000,000 years from now. */
    private static final long MIN_SECOND = -31557014167219200L, MAX_SECOND = 31556889864403199L;

    private final long value;
    private final TimeUnit unit;
    /** What comes on top of the seconds of an Instant. */
    private final int rest;
    /** As in Java, the text has a year beyond an Instant only until something asks for that Instant. */
    private boolean asked;

    private FileTime(long value, TimeUnit unit, int rest) {
        this.value = value;
        this.unit = unit;
        this.rest = rest;
    }

    public static FileTime from(long value, TimeUnit unit) {
        Objects.requireNonNull(unit, "unit");
        return new FileTime(value, unit, 0);
    }

    public static FileTime from(Instant instant) {
        Objects.requireNonNull(instant, "instant");
        return new FileTime(instant.getEpochSecond(), TimeUnit.SECONDS, instant.getNano());
    }

    public static FileTime fromMillis(long value) {
        return new FileTime(value, TimeUnit.MILLISECONDS, 0);
    }

    public long to(TimeUnit unit) {
        Objects.requireNonNull(unit, "unit");
        return sum(unit.convert(value, this.unit), unit.convert(rest, TimeUnit.NANOSECONDS));
    }

    public long toMillis() {
        return to(TimeUnit.MILLISECONDS);
    }

    private static long sum(long value, long more) {
        return value == Long.MIN_VALUE || value > Long.MAX_VALUE - more ? value < 0 ? value : Long.MAX_VALUE : value + more;
    }

    public Instant toInstant() {
        return Instant.ofEpochSecond(limitedSeconds(), limitedNanos());
    }

    /** Rounded down. */
    private long seconds() {
        long perSecond = unit.convert(1, TimeUnit.SECONDS);
        return perSecond == 0 ? unit.toSeconds(value) : Math.floorDiv(value, perSecond);
    }

    private int nanos() {
        long perSecond = unit.convert(1, TimeUnit.SECONDS);
        return perSecond <= 1 ? rest : (int) (Math.floorMod(value, perSecond) * (BILLION / perSecond));
    }

    public boolean equals(Object obj) {
        return obj instanceof FileTime && compareTo((FileTime) obj) == 0;
    }

    /** As far as an Instant of Java goes. */
    private long limitedSeconds() {
        asked = true;
        return Math.max(MIN_SECOND, Math.min(MAX_SECOND, seconds()));
    }

    private int limitedNanos() {
        return seconds() >= MAX_SECOND ? 999_999_999 : seconds() < MIN_SECOND ? 0 : nanos();
    }

    public int hashCode() {
        return Long.hashCode(limitedSeconds()) + 51 * limitedNanos();
    }

    public int compareTo(FileTime other) {
        if (unit == other.unit && value != other.value) return Long.compare(value, other.value);
        int order = Long.compare(limitedSeconds(), other.limitedSeconds());
        if (order == 0) order = Integer.compare(limitedNanos(), other.limitedNanos());
        if (order != 0 || limitedSeconds() != MIN_SECOND && limitedSeconds() != MAX_SECOND) return order;
        // Beyond those limits, whole days tell more.
        long days = unit.toDays(value), others = other.unit.toDays(other.value);
        return days != others ? Long.compare(days, others) : Long.compare(nanosAfter(days), other.nanosAfter(days));
    }

    private long nanosAfter(long days) {
        return unit.toNanos(value - unit.convert(days, TimeUnit.DAYS));
    }

    public String toString() {
        boolean limited = asked || rest != 0 || unit.compareTo(TimeUnit.SECONDS) < 0;
        long second = limited ? limitedSeconds() : seconds();
        int nanos = limited ? limitedNanos() : nanos();
        long day = Math.floorDiv(second, 86400L);
        int rest = (int) Math.floorMod(second, 86400L);
        // Years that begin in March, so that a day more is at the end of one.
        long from = day + 719468;
        long era = Math.floorDiv(from, 146097L);
        int inEra = (int) Math.floorMod(from, 146097L);
        int yearOfEra = (inEra - inEra / 1460 + inEra / 36524 - inEra / 146096) / 365;
        int inYear = inEra - (365 * yearOfEra + yearOfEra / 4 - yearOfEra / 100);
        int month = (5 * inYear + 2) / 153;
        int inMonth = inYear - (153 * month + 2) / 5 + 1;
        // As in Java, a year that no int has loses its high bits.
        int year = (int) (era * 400 + yearOfEra + (month >= 10 ? 1 : 0));
        month = month < 10 ? month + 3 : month - 9;
        // There is no year 0.
        if (year <= 0) year--;
        StringBuilder text = new StringBuilder(30);
        if (year < 0) text.append('-');
        digits(text, Math.abs(year), 4);
        digits(text.append('-'), month, 2);
        digits(text.append('-'), inMonth, 2);
        digits(text.append('T'), rest / 3600, 2);
        digits(text.append(':'), rest / 60 % 60, 2);
        digits(text.append(':'), rest % 60, 2);
        if (nanos != 0) {
            digits(text.append('.'), nanos, 9);
            while (text.charAt(text.length() - 1) == '0') text.setLength(text.length() - 1);
        }
        return text.append('Z').toString();
    }

    private static void digits(StringBuilder text, long number, int count) {
        String all = Long.toString(number);
        for (int i = all.length(); i < count; i++) text.append('0');
        text.append(all);
    }
}
