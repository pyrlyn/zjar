package java.nio.file.attribute;

import java.util.Objects;
import java.util.concurrent.TimeUnit;

public final class FileTime implements Comparable<FileTime> {
    private static final long BILLION = 1_000_000_000L;
    /** The first and the last second that a text can show, 1,000,000,000 years from now. */
    private static final long MIN_SECOND = -31557014167219200L, MAX_SECOND = 31556889864403199L;

    private final long value;
    private final TimeUnit unit;

    private FileTime(long value, TimeUnit unit) {
        this.value = value;
        this.unit = unit;
    }

    public static FileTime from(long value, TimeUnit unit) {
        Objects.requireNonNull(unit, "unit");
        return new FileTime(value, unit);
    }

    public static FileTime fromMillis(long value) {
        return new FileTime(value, TimeUnit.MILLISECONDS);
    }

    public long to(TimeUnit unit) {
        Objects.requireNonNull(unit, "unit");
        return unit.convert(value, this.unit);
    }

    public long toMillis() {
        return unit.toMillis(value);
    }

    /** Rounded down. */
    private long seconds() {
        long perSecond = unit.convert(1, TimeUnit.SECONDS);
        return perSecond == 0 ? unit.toSeconds(value) : Math.floorDiv(value, perSecond);
    }

    private int nanos() {
        long perSecond = unit.convert(1, TimeUnit.SECONDS);
        return perSecond == 0 ? 0 : (int) (Math.floorMod(value, perSecond) * (BILLION / perSecond));
    }

    public boolean equals(Object obj) {
        return obj instanceof FileTime && compareTo((FileTime) obj) == 0;
    }

    /** As far as an Instant of Java goes. */
    private long limitedSeconds() {
        return Math.max(MIN_SECOND, Math.min(MAX_SECOND, seconds()));
    }

    private int limitedNanos() {
        return seconds() >= MAX_SECOND ? 999_999_999 : seconds() < MIN_SECOND ? 0 : nanos();
    }

    public int hashCode() {
        return Long.hashCode(limitedSeconds()) + 51 * limitedNanos();
    }

    public int compareTo(FileTime other) {
        if (unit == other.unit) return Long.compare(value, other.value);
        int order = Long.compare(limitedSeconds(), other.limitedSeconds());
        if (order == 0) order = Integer.compare(limitedNanos(), other.limitedNanos());
        // Beyond those limits, whole days tell more.
        if (order != 0) return order;
        long days = unit.toDays(value), others = other.unit.toDays(other.value);
        return days != others ? Long.compare(days, others) : Long.compare(nanosAfter(days), other.nanosAfter(days));
    }

    private long nanosAfter(long days) {
        return unit.toNanos(value - unit.convert(days, TimeUnit.DAYS));
    }

    public String toString() {
        long second = seconds();
        int nanos = nanos();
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
