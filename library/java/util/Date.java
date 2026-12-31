package java.util;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.time.Instant;
import java.time.format.TextStyle;
import java.time.temporal.ChronoField;
import sun.util.calendar.Days;
import sun.util.calendar.ZoneInfo;
import sun.util.resources.Texts;

public class Date implements Serializable, Cloneable, Comparable<Date> {
    private static final long serialVersionUID = 7523967970034938905L;

    /** The words that `parse` knows. The last one that begins as the text does counts. */
    private static final String[] WORDS = {"am", "pm", "monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday", "january", "february", "march", "april", "may",
        "june", "july", "august", "september", "october", "november", "december", "gmt", "ut", "utc", "est", "edt", "cst", "cdt", "mst", "mdt", "pst", "pdt"};
    private static final int MONTHS = 9;
    private static final int ZONES = 21;
    /** Hours behind UTC. */
    private static final int[] BEHIND = {0, 0, 0, 5, 4, 6, 5, 7, 6, 8, 7};

    private static final int YEAR = 0;
    private static final int MONTH = 1;
    private static final int DAY = 2;
    private static final int HOUR = 3;
    private static final int MINUTE = 4;
    private static final int SECOND = 5;
    private static final int WEEKDAY = 6;
    private static final int BEFORE_CHRIST = 7;
    private static final int MILLIS = 8;
    private static final int OFFSET = 9;
    private static final int SUMMER = 10;

    private transient long time;

    public Date() {
        this(System.currentTimeMillis());
    }

    public Date(long date) {
        time = date;
    }

    @Deprecated
    public Date(int year, int month, int date) {
        this(year, month, date, 0, 0, 0);
    }

    @Deprecated
    public Date(int year, int month, int date, int hrs, int min) {
        this(year, month, date, hrs, min, 0);
    }

    @Deprecated
    public Date(int year, int month, int date, int hrs, int min, int sec) {
        time = local(year + 1900L, month, date, hrs, min, sec, 0);
    }

    @Deprecated
    public Date(String s) {
        this(parse(s));
    }

    public Object clone() {
        try {
            return super.clone();
        } catch (CloneNotSupportedException e) {
            throw new Error(e);
        }
    }

    /** For a clock that shows UTC. */
    private static long of(long year, int month, long day, long hour, long minute, long second, long millis) {
        year += Math.floorDiv(month, 12);
        month = Math.floorMod(month, 12);
        long rest = ((hour * 60 + minute) * 60 + second) * 1000 + millis;
        if (year >= 1582) {
            long time = Days.of(year, month, day, true) * Days.DAY + rest;
            if (time >= Days.CHANGE * Days.DAY) return time;
        }
        return Days.of(year, month, day, false) * Days.DAY + rest;
    }

    private static long local(long year, int month, long day, long hour, long minute, long second, long millis) {
        long wall = of(year, month, day, hour, minute, second, millis);
        return wall - ZoneInfo.offsetsOfWall(TimeZone.current(), wall, new int[2]);
    }

    @Deprecated
    public static long UTC(int year, int month, int date, int hrs, int min, int sec) {
        return of(year + 1900L, month, date, hrs, min, sec, 0);
    }

    @Deprecated
    public static long parse(String s) {
        if (s == null) throw new IllegalArgumentException();
        int year = -1;
        int month = -1;
        int day = -1;
        int hour = -1;
        int minute = -1;
        int second = -1;
        // Minutes behind UTC, if there is a zone.
        int zone = 0;
        boolean zoned = false;
        char before = 0;
        int length = s.length();
        int i = 0;
        while (i < length) {
            char c = s.charAt(i);
            if (c <= ' ' || c == ',') {
                i++;
            } else if (c == '(') {
                int depth = 0;
                do {
                    c = s.charAt(i++);
                    if (c == '(') depth++;
                    if (c == ')') depth--;
                } while (depth > 0 && i < length);
            } else if (c == '/' || c == ':' || c == '+' || c == '-') {
                before = c;
                i++;
            } else if (c >= '0' && c <= '9') {
                int number = 0;
                for (; i < length && s.charAt(i) >= '0' && s.charAt(i) <= '9'; i++) number = number * 10 + s.charAt(i) - '0';
                char after = i < length ? s.charAt(i) : ' ';
                boolean ends = after <= ' ' || after == ',';
                if ((before == '+' || before == '-') && year >= 0) {
                    if (zone != 0) throw new IllegalArgumentException();
                    int minutes = number < 24 ? number * 60 : number % 100 + number / 100 * 60;
                    zone = before == '+' ? -minutes : minutes;
                    zoned = true;
                } else if (number >= 70) {
                    if (year >= 0 || !ends && after != '/') throw new IllegalArgumentException();
                    year = number;
                } else if (after == ':') {
                    if (hour < 0) hour = number;
                    else if (minute < 0) minute = number;
                    else throw new IllegalArgumentException();
                } else if (after == '/') {
                    if (month < 0) month = number - 1;
                    else if (day < 0) day = number;
                    else throw new IllegalArgumentException();
                } else if (!ends && after != '-') {
                    throw new IllegalArgumentException();
                } else if (hour >= 0 && minute < 0) {
                    minute = number;
                } else if (minute >= 0 && second < 0) {
                    second = number;
                } else if (day < 0) {
                    day = number;
                } else if (year < 0 && month >= 0) {
                    year = number;
                } else {
                    throw new IllegalArgumentException();
                }
                before = 0;
            } else {
                int from = i;
                while (i < length && (s.charAt(i) >= 'a' && s.charAt(i) <= 'z' || s.charAt(i) >= 'A' && s.charAt(i) <= 'Z')) i++;
                if (i - from < 2) throw new IllegalArgumentException();
                int word = WORDS.length - 1;
                while (word >= 0 && !WORDS[word].regionMatches(true, 0, s, from, i - from)) word--;
                if (word < 0) throw new IllegalArgumentException();
                if (word < 2) {
                    if (hour < 1 || hour > 12) throw new IllegalArgumentException();
                    hour = hour % 12 + word * 12;
                } else if (word >= ZONES) {
                    zone = BEHIND[word - ZONES] * 60;
                    zoned = true;
                } else if (word >= MONTHS) {
                    if (month >= 0) throw new IllegalArgumentException();
                    month = word - MONTHS;
                }
                before = 0;
            }
        }
        if (year < 0 || month < 0 || day < 0) throw new IllegalArgumentException();
        if (year < 100) {
            int first = new Date().field(YEAR) - 80;
            year += first / 100 * 100;
            if (year < first) year += 100;
        }
        hour = Math.max(hour, 0);
        minute = Math.max(minute, 0);
        second = Math.max(second, 0);
        return zoned ? of(year, month, day, hour, minute + zone, second, 0) : local(year, month, day, hour, minute, second, 0);
    }

    /** What the clocks show at that time. The year has no sign. */
    private int[] fields(TimeZone zone) {
        int[] parts = new int[2];
        int offset = ZoneInfo.offsets(zone, time, parts);
        // The sum of the two can be more than a long has.
        long day = Math.floorDiv(time, (long) Days.DAY);
        long rest = Math.floorMod(time, (long) Days.DAY) + offset;
        day += Math.floorDiv(rest, (long) Days.DAY);
        int left = (int) Math.floorMod(rest, (long) Days.DAY);
        long[] date = new long[3];
        // The clocks of the default zone decide it, also for UTC.
        Days.date(day, time >= Days.CHANGE * Days.DAY - TimeZone.current().getOffset(time), date);
        boolean christ = date[0] > 0;
        return new int[] {(int) (christ ? date[0] : 1 - date[0]), (int) date[1], (int) date[2], left / 3600000, left / 60000 % 60, left / 1000 % 60, Days.weekday(day), christ ? 0 : 1,
            left % 1000, offset, parts[1]};
    }

    private int field(int index) {
        return fields(TimeZone.current())[index];
    }

    private void set(int index, int value) {
        int[] fields = fields(TimeZone.current());
        fields[index] = value;
        long year = index != YEAR && fields[BEFORE_CHRIST] == 1 ? 1L - fields[YEAR] : fields[YEAR];
        time = local(year, fields[MONTH], fields[DAY], fields[HOUR], fields[MINUTE], fields[SECOND], fields[MILLIS]);
    }

    @Deprecated
    public int getYear() {
        return field(YEAR) - 1900;
    }

    @Deprecated
    public void setYear(int year) {
        set(YEAR, year + 1900);
    }

    @Deprecated
    public int getMonth() {
        return field(MONTH);
    }

    @Deprecated
    public void setMonth(int month) {
        set(MONTH, month);
    }

    @Deprecated
    public int getDate() {
        return field(DAY);
    }

    @Deprecated
    public void setDate(int date) {
        set(DAY, date);
    }

    @Deprecated
    public int getDay() {
        return field(WEEKDAY) - 1;
    }

    @Deprecated
    public int getHours() {
        return field(HOUR);
    }

    @Deprecated
    public void setHours(int hours) {
        set(HOUR, hours);
    }

    @Deprecated
    public int getMinutes() {
        return field(MINUTE);
    }

    @Deprecated
    public void setMinutes(int minutes) {
        set(MINUTE, minutes);
    }

    @Deprecated
    public int getSeconds() {
        return field(SECOND);
    }

    @Deprecated
    public void setSeconds(int seconds) {
        set(SECOND, seconds);
    }

    public long getTime() {
        return time;
    }

    public void setTime(long time) {
        this.time = time;
    }

    /** A subclass can have another time. */
    private static long millis(Date date) {
        return date.getClass() == Date.class ? date.time : date.getTime();
    }

    public boolean before(Date when) {
        return millis(this) < millis(when);
    }

    public boolean after(Date when) {
        return millis(this) > millis(when);
    }

    public boolean equals(Object obj) {
        return obj instanceof Date && getTime() == ((Date) obj).getTime();
    }

    public int compareTo(Date anotherDate) {
        return Long.compare(millis(this), millis(anotherDate));
    }

    public int hashCode() {
        return Long.hashCode(getTime());
    }

    private static void two(StringBuilder text, int number) {
        if (number < 10) text.append('0');
        text.append(number);
    }

    private static void clock(StringBuilder text, int[] fields) {
        text.append(':');
        two(text, fields[MINUTE]);
        text.append(':');
        two(text, fields[SECOND]);
    }

    private static String month(int[] fields) {
        return Texts.of(ChronoField.MONTH_OF_YEAR, TextStyle.SHORT, Locale.US)[fields[MONTH]];
    }

    public String toString() {
        TimeZone zone = TimeZone.current();
        int[] fields = fields(zone);
        StringBuilder text = new StringBuilder(28);
        text.append(Texts.of(ChronoField.DAY_OF_WEEK, TextStyle.SHORT, Locale.US)[(fields[WEEKDAY] + 5) % 7]).append(' ').append(month(fields)).append(' ');
        two(text, fields[DAY]);
        text.append(' ');
        two(text, fields[HOUR]);
        clock(text, fields);
        text.append(' ').append(zone.getDisplayName(fields[SUMMER] != 0, TimeZone.SHORT, Locale.US)).append(' ').append(fields[YEAR]);
        return text.toString();
    }

    @Deprecated
    public String toLocaleString() {
        int[] fields = fields(TimeZone.current());
        StringBuilder text = new StringBuilder(28);
        text.append(month(fields)).append(' ').append(fields[DAY]).append(", ").append(fields[YEAR]).append(", ").append((fields[HOUR] + 11) % 12 + 1);
        clock(text, fields);
        return text.append(fields[HOUR] < 12 ? " AM" : " PM").toString();
    }

    @Deprecated
    public String toGMTString() {
        int[] fields = fields(new ZoneInfo("GMT", 0));
        StringBuilder text = new StringBuilder(28);
        text.append(fields[DAY]).append(' ').append(month(fields)).append(' ').append(fields[YEAR]).append(' ');
        two(text, fields[HOUR]);
        clock(text, fields);
        return text.append(" GMT").toString();
    }

    @Deprecated
    public int getTimezoneOffset() {
        return -field(OFFSET) / 60000;
    }

    public static Date from(Instant instant) {
        try {
            return new Date(instant.toEpochMilli());
        } catch (ArithmeticException e) {
            throw new IllegalArgumentException(e);
        }
    }

    public Instant toInstant() {
        return Instant.ofEpochMilli(time);
    }

    private void writeObject(ObjectOutputStream s) throws IOException {
        s.defaultWriteObject();
        s.writeLong(time);
    }

    private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
        s.defaultReadObject();
        time = s.readLong();
    }
}
