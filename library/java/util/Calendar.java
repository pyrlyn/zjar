package java.util;

import java.io.Serializable;
import java.time.Instant;
import java.time.format.TextStyle;
import java.time.temporal.ChronoField;
import java.time.temporal.WeekFields;
import sun.util.resources.Texts;

public abstract class Calendar implements Serializable, Cloneable, Comparable<Calendar> {
    static final long serialVersionUID = -1807547505821590642L;

    public static final int ERA = 0;
    public static final int YEAR = 1;
    public static final int MONTH = 2;
    public static final int WEEK_OF_YEAR = 3;
    public static final int WEEK_OF_MONTH = 4;
    public static final int DATE = 5;
    public static final int DAY_OF_MONTH = 5;
    public static final int DAY_OF_YEAR = 6;
    public static final int DAY_OF_WEEK = 7;
    public static final int DAY_OF_WEEK_IN_MONTH = 8;
    public static final int AM_PM = 9;
    public static final int HOUR = 10;
    public static final int HOUR_OF_DAY = 11;
    public static final int MINUTE = 12;
    public static final int SECOND = 13;
    public static final int MILLISECOND = 14;
    public static final int ZONE_OFFSET = 15;
    public static final int DST_OFFSET = 16;
    public static final int FIELD_COUNT = 17;

    public static final int SUNDAY = 1;
    public static final int MONDAY = 2;
    public static final int TUESDAY = 3;
    public static final int WEDNESDAY = 4;
    public static final int THURSDAY = 5;
    public static final int FRIDAY = 6;
    public static final int SATURDAY = 7;

    public static final int JANUARY = 0;
    public static final int FEBRUARY = 1;
    public static final int MARCH = 2;
    public static final int APRIL = 3;
    public static final int MAY = 4;
    public static final int JUNE = 5;
    public static final int JULY = 6;
    public static final int AUGUST = 7;
    public static final int SEPTEMBER = 8;
    public static final int OCTOBER = 9;
    public static final int NOVEMBER = 10;
    public static final int DECEMBER = 11;
    public static final int UNDECIMBER = 12;

    public static final int AM = 0;
    public static final int PM = 1;

    public static final int ALL_STYLES = 0;
    public static final int SHORT = 1;
    public static final int LONG = 2;
    public static final int NARROW_FORMAT = 4;
    public static final int NARROW_STANDALONE = 0x8004;
    public static final int SHORT_FORMAT = 1;
    public static final int LONG_FORMAT = 2;
    public static final int SHORT_STANDALONE = 0x8001;
    public static final int LONG_STANDALONE = 0x8002;

    static final int ALL_FIELDS = (1 << FIELD_COUNT) - 1;

    private static final String[] NAMES = {"ERA", "YEAR", "MONTH", "WEEK_OF_YEAR", "WEEK_OF_MONTH", "DAY_OF_MONTH", "DAY_OF_YEAR", "DAY_OF_WEEK", "DAY_OF_WEEK_IN_MONTH", "AM_PM",
        "HOUR", "HOUR_OF_DAY", "MINUTE", "SECOND", "MILLISECOND", "ZONE_OFFSET", "DST_OFFSET"};

    protected int[] fields = new int[FIELD_COUNT];
    protected boolean[] isSet = new boolean[FIELD_COUNT];
    protected long time;
    protected boolean isTimeSet;
    protected boolean areFieldsSet;
    /** Whether the fields have what the time says, all of them and not only those that it was computed from. */
    boolean areAllFieldsSet;

    /** When each field was set: 0 for never and COMPUTED if it follows from the others. */
    private long[] stamps = new long[FIELD_COUNT];
    private static final long COMPUTED = 1;
    private long next = COMPUTED + 1;

    private boolean lenient = true;
    private TimeZone zone;
    private int firstDayOfWeek;
    private int minimalDaysInFirstWeek;

    protected Calendar() {
        this(TimeZone.getDefault(), Locale.getDefault(Locale.Category.FORMAT));
    }

    protected Calendar(TimeZone zone, Locale aLocale) {
        this.zone = zone;
        WeekFields week = WeekFields.of(aLocale);
        firstDayOfWeek = week.getFirstDayOfWeek().getValue() % 7 + 1;
        minimalDaysInFirstWeek = week.getMinimalDaysInFirstWeek();
    }

    public static Calendar getInstance() {
        return new GregorianCalendar();
    }

    public static Calendar getInstance(TimeZone zone) {
        return new GregorianCalendar(zone);
    }

    public static Calendar getInstance(Locale aLocale) {
        return new GregorianCalendar(aLocale);
    }

    public static Calendar getInstance(TimeZone zone, Locale aLocale) {
        return new GregorianCalendar(zone, aLocale);
    }

    public static synchronized Locale[] getAvailableLocales() {
        return Locale.getAvailableLocales();
    }

    public static Set<String> getAvailableCalendarTypes() {
        return Set.of("gregory");
    }

    public String getCalendarType() {
        return getClass().getName();
    }

    protected abstract void computeTime();

    protected abstract void computeFields();

    public final Date getTime() {
        return new Date(getTimeInMillis());
    }

    public final void setTime(Date date) {
        Objects.requireNonNull(date, "date must not be null");
        setTimeInMillis(date.getTime());
    }

    public long getTimeInMillis() {
        if (!isTimeSet) {
            computeTime();
            isTimeSet = true;
        }
        return time;
    }

    public void setTimeInMillis(long millis) {
        time = millis;
        isTimeSet = true;
        areFieldsSet = false;
        computeFields();
        areAllFieldsSet = areFieldsSet = true;
    }

    public int get(int field) {
        complete();
        return internalGet(field);
    }

    protected final int internalGet(int field) {
        return fields[field];
    }

    /** Without any effect on the other fields. */
    final void put(int field, int value) {
        fields[field] = value;
    }

    public void set(int field, int value) {
        if (areFieldsSet && !areAllFieldsSet) computeFields();
        fields[field] = value;
        isTimeSet = false;
        areFieldsSet = false;
        isSet[field] = true;
        stamps[field] = next++;
    }

    public final void set(int year, int month, int date) {
        set(YEAR, year);
        set(MONTH, month);
        set(DATE, date);
    }

    public final void set(int year, int month, int date, int hourOfDay, int minute) {
        set(year, month, date);
        set(HOUR_OF_DAY, hourOfDay);
        set(MINUTE, minute);
    }

    public final void set(int year, int month, int date, int hourOfDay, int minute, int second) {
        set(year, month, date, hourOfDay, minute);
        set(SECOND, second);
    }

    public final void clear() {
        for (int i = 0; i < FIELD_COUNT; i++) {
            stamps[i] = fields[i] = 0;
            isSet[i] = false;
        }
        unset();
    }

    public final void clear(int field) {
        fields[field] = 0;
        stamps[field] = 0;
        isSet[field] = false;
        unset();
    }

    private void unset() {
        areAllFieldsSet = areFieldsSet = false;
        isTimeSet = false;
    }

    public final boolean isSet(int field) {
        return stamps[field] != 0;
    }

    /** Whether it was set, and not computed. */
    final boolean given(int field) {
        return stamps[field] > COMPUTED;
    }

    final int setFields() {
        int mask = 0;
        for (int i = 0; i < FIELD_COUNT; i++) if (stamps[i] != 0) mask |= 1 << i;
        return mask;
    }

    final void computed(int mask) {
        if (mask == ALL_FIELDS) areAllFieldsSet = areFieldsSet = true;
        for (int i = 0; i < FIELD_COUNT; i++) {
            if ((mask >> i & 1) == 0) continue;
            stamps[i] = COMPUTED;
            isSet[i] = true;
        }
    }

    /** The other fields are not set any more. */
    final void only(int mask) {
        for (int i = 0; i < FIELD_COUNT; i++) {
            if ((mask >> i & 1) != 0) continue;
            stamps[i] = fields[i] = 0;
            isSet[i] = false;
        }
        areFieldsSet = true;
        areAllFieldsSet = false;
    }

    /** When both were set, or 0. */
    private long both(int one, int other) {
        return stamps[one] == 0 || stamps[other] == 0 ? 0 : Math.max(stamps[one], stamps[other]);
    }

    /** The fields that say what time it is: of those that say the same, the ones that were set last. */
    final int deciding() {
        int mask = 1 << YEAR;
        if (stamps[ERA] != 0) mask |= 1 << ERA;
        long weekday = stamps[DAY_OF_WEEK];
        long day = stamps[DAY_OF_MONTH];
        long week = both(WEEK_OF_MONTH, DAY_OF_WEEK);
        long count = both(DAY_OF_WEEK_IN_MONTH, DAY_OF_WEEK);
        long number = stamps[DAY_OF_YEAR];
        long yearWeek = both(WEEK_OF_YEAR, DAY_OF_WEEK);
        long last = Math.max(Math.max(Math.max(day, week), Math.max(count, number)), yearWeek);
        if (last == 0) {
            // None of the five is complete, so a part must do.
            week = stamps[WEEK_OF_MONTH];
            count = Math.max(stamps[DAY_OF_WEEK_IN_MONTH], weekday);
            yearWeek = stamps[WEEK_OF_YEAR];
            last = Math.max(Math.max(week, count), yearWeek);
            if (last == 0) last = day = stamps[MONTH];
        }
        if (last == day || last == week && stamps[WEEK_OF_MONTH] >= stamps[WEEK_OF_YEAR] || last == count && stamps[DAY_OF_WEEK_IN_MONTH] >= stamps[WEEK_OF_YEAR]) {
            mask |= 1 << MONTH;
            if (last == day) {
                mask |= 1 << DAY_OF_MONTH;
            } else {
                if (weekday != 0) mask |= 1 << DAY_OF_WEEK;
                boolean weeks = week == count ? stamps[WEEK_OF_MONTH] >= stamps[DAY_OF_WEEK_IN_MONTH] : last == week;
                if (weeks) mask |= 1 << WEEK_OF_MONTH;
                else if (stamps[DAY_OF_WEEK_IN_MONTH] != 0) mask |= 1 << DAY_OF_WEEK_IN_MONTH;
            }
        } else if (last == number) {
            mask |= 1 << DAY_OF_YEAR;
        } else {
            if (weekday != 0) mask |= 1 << DAY_OF_WEEK;
            mask |= 1 << WEEK_OF_YEAR;
        }
        long hour = both(HOUR, AM_PM);
        if (hour == 0 && stamps[HOUR_OF_DAY] == 0) hour = Math.max(stamps[HOUR], stamps[AM_PM]);
        if (stamps[HOUR_OF_DAY] != 0 && stamps[HOUR_OF_DAY] >= hour) mask |= 1 << HOUR_OF_DAY;
        else if (hour != 0) mask |= stamps[AM_PM] == 0 ? 1 << HOUR : 1 << HOUR | 1 << AM_PM;
        for (int i = MINUTE; i <= MILLISECOND; i++) if (stamps[i] != 0) mask |= 1 << i;
        for (int i = ZONE_OFFSET; i <= DST_OFFSET; i++) if (given(i)) mask |= 1 << i;
        return mask;
    }

    static String name(int field) {
        return NAMES[field];
    }

    /** The words of a field, from its lowest value, or null. */
    private static String[] words(int field, int style, Locale locale) {
        boolean alone = style > 0x8000;
        int base = style & 0x7fff;
        TextStyle text = base == LONG ? TextStyle.FULL : base == SHORT ? TextStyle.SHORT : TextStyle.NARROW;
        if (field == ERA) return Texts.eras(alone || base != LONG ? text : TextStyle.SHORT, locale);
        if (field == AM_PM) return Texts.of(ChronoField.AMPM_OF_DAY, text, locale);
        return Texts.of(field == MONTH ? ChronoField.MONTH_OF_YEAR : ChronoField.DAY_OF_WEEK, text, locale);
    }

    /** Whether the field has words at all. */
    private static boolean check(int field, int style, int first, Locale locale) {
        int base = style & 0x7fff;
        if (field < 0 || field >= FIELD_COUNT || base < first || base > NARROW_FORMAT || base == 3 || (style & ~0x8007) != 0) throw new IllegalArgumentException();
        if (locale == null) throw new NullPointerException();
        return field == ERA || field == MONTH || field == DAY_OF_WEEK || field == AM_PM;
    }

    public String getDisplayName(int field, int style, Locale locale) {
        if (!check(field, style, SHORT, locale)) return null;
        int value = get(field);
        String[] words = words(field, style, locale);
        int index = field == DAY_OF_WEEK ? (value + 5) % 7 : value;
        return words == null || index < 0 || index >= words.length ? null : words[index];
    }

    public Map<String, Integer> getDisplayNames(int field, int style, Locale locale) {
        if (!check(field, style, ALL_STYLES, locale)) return null;
        Map<String, Integer> names = style == SHORT && field != ERA || style == LONG || style == ALL_STYLES ? new HashMap<>() : new TreeMap<>();
        if (style != ALL_STYLES) return add(names, field, style, locale) ? names : null;
        for (int one : new int[] {SHORT_FORMAT, LONG_FORMAT, NARROW_FORMAT, SHORT_STANDALONE, LONG_STANDALONE, NARROW_STANDALONE}) {
            Map<String, Integer> more = new HashMap<>();
            if (add(more, field, one, locale)) names.putAll(more);
        }
        return names;
    }

    /** False if two values have the same name. */
    private static boolean add(Map<String, Integer> names, int field, int style, Locale locale) {
        String[] words = words(field, style, locale);
        if (words == null) return false;
        for (int i = 0; i < words.length; i++) if (names.put(words[i], field == DAY_OF_WEEK ? (i + 1) % 7 + 1 : i) != null) return false;
        return true;
    }

    protected void complete() {
        if (!isTimeSet) {
            computeTime();
            isTimeSet = true;
        }
        if (areFieldsSet && areAllFieldsSet) return;
        computeFields();
        areAllFieldsSet = areFieldsSet = true;
    }

    /** What it is, without a change of the calendar. */
    private static long millis(Calendar calendar) {
        if (calendar.isTimeSet) return calendar.time;
        Calendar copy = (Calendar) calendar.clone();
        copy.setLenient(true);
        return copy.getTimeInMillis();
    }

    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (!(obj instanceof Calendar)) return false;
        Calendar other = (Calendar) obj;
        try {
            return millis(this) == millis(other) && lenient == other.lenient && firstDayOfWeek == other.firstDayOfWeek && minimalDaysInFirstWeek == other.minimalDaysInFirstWeek
                    && Objects.equals(zone, other.zone);
        } catch (IllegalArgumentException e) {
            // The time of one of them cannot be computed.
            return false;
        }
    }

    public int hashCode() {
        return Long.hashCode(millis(this)) ^ ((lenient ? 1 : 0) | firstDayOfWeek << 1 | minimalDaysInFirstWeek << 4 | zone.hashCode() << 7);
    }

    public boolean before(Object when) {
        return when instanceof Calendar && compareTo((Calendar) when) < 0;
    }

    public boolean after(Object when) {
        return when instanceof Calendar && compareTo((Calendar) when) > 0;
    }

    public int compareTo(Calendar anotherCalendar) {
        long other = millis(anotherCalendar);
        return Long.compare(millis(this), other);
    }

    public abstract void add(int field, int amount);

    public abstract void roll(int field, boolean up);

    public void roll(int field, int amount) {
        for (int i = Math.abs(amount); i > 0; i--) roll(field, amount > 0);
    }

    public void setTimeZone(TimeZone value) {
        zone = value;
        stale();
    }

    /** The time stays, and the fields do not say it any more. */
    final void stale() {
        areAllFieldsSet = areFieldsSet = false;
    }

    public TimeZone getTimeZone() {
        return zone;
    }

    public void setLenient(boolean lenient) {
        this.lenient = lenient;
    }

    public boolean isLenient() {
        return lenient;
    }

    public void setFirstDayOfWeek(int value) {
        if (firstDayOfWeek == value) return;
        firstDayOfWeek = value;
        weeks();
    }

    public int getFirstDayOfWeek() {
        return firstDayOfWeek;
    }

    public void setMinimalDaysInFirstWeek(int value) {
        if (minimalDaysInFirstWeek == value) return;
        minimalDaysInFirstWeek = value;
        weeks();
    }

    public int getMinimalDaysInFirstWeek() {
        return minimalDaysInFirstWeek;
    }

    /** The number of the week changes if it was computed. */
    private void weeks() {
        if (stamps[WEEK_OF_MONTH] != COMPUTED && stamps[WEEK_OF_YEAR] != COMPUTED) return;
        Calendar copy = (Calendar) clone();
        copy.setLenient(true);
        copy.clear(WEEK_OF_MONTH);
        copy.clear(WEEK_OF_YEAR);
        if (stamps[WEEK_OF_MONTH] == COMPUTED) fields[WEEK_OF_MONTH] = copy.get(WEEK_OF_MONTH);
        if (stamps[WEEK_OF_YEAR] == COMPUTED) fields[WEEK_OF_YEAR] = copy.get(WEEK_OF_YEAR);
    }

    public boolean isWeekDateSupported() {
        return false;
    }

    public int getWeekYear() {
        throw new UnsupportedOperationException();
    }

    public void setWeekDate(int weekYear, int weekOfYear, int dayOfWeek) {
        throw new UnsupportedOperationException();
    }

    public int getWeeksInWeekYear() {
        throw new UnsupportedOperationException();
    }

    public abstract int getMinimum(int field);

    public abstract int getMaximum(int field);

    public abstract int getGreatestMinimum(int field);

    public abstract int getLeastMaximum(int field);

    public int getActualMinimum(int field) {
        return actual(field, getGreatestMinimum(field), getMinimum(field));
    }

    public int getActualMaximum(int field) {
        return actual(field, getLeastMaximum(field), getMaximum(field));
    }

    /** The last value on the way that the field can have. */
    private int actual(int field, int from, int to) {
        if (from == to) return from;
        int step = from < to ? 1 : -1;
        Calendar work = (Calendar) clone();
        work.setLenient(true);
        // Weeks count from their first day.
        if (step > 0 && (field == WEEK_OF_YEAR || field == WEEK_OF_MONTH)) work.set(DAY_OF_WEEK, firstDayOfWeek);
        int result = from;
        for (int value = from;; value += step) {
            work.set(field, value);
            if (work.get(field) != value) return result;
            result = value;
            if (value == to) return result;
        }
    }

    public Object clone() {
        try {
            Calendar other = (Calendar) super.clone();
            other.fields = fields.clone();
            other.isSet = isSet.clone();
            other.stamps = stamps.clone();
            if (zone != null) other.zone = (TimeZone) zone.clone();
            return other;
        } catch (CloneNotSupportedException e) {
            throw new Error(e);
        }
    }

    public String toString() {
        StringBuilder text = new StringBuilder(800);
        text.append(getClass().getName()).append("[time=");
        if (isTimeSet) text.append(time);
        else text.append('?');
        text.append(",areFieldsSet=").append(areFieldsSet).append(",areAllFieldsSet=").append(areAllFieldsSet).append(",lenient=").append(lenient).append(",zone=").append(zone)
                .append(",firstDayOfWeek=").append(firstDayOfWeek).append(",minimalDaysInFirstWeek=").append(minimalDaysInFirstWeek);
        for (int i = 0; i < FIELD_COUNT; i++) {
            text.append(',').append(NAMES[i]).append('=');
            if (isSet(i)) text.append(fields[i]);
            else text.append('?');
        }
        return text.append(']').toString();
    }

    public final Instant toInstant() {
        return Instant.ofEpochMilli(getTimeInMillis());
    }

    public static class Builder {
        private static final int WEEK_YEAR = FIELD_COUNT;

        private boolean instant;
        private long millis;
        /** Two for each field, in the order in which they were set. */
        private int[] values = new int[16];
        private int count;
        private String type;
        private TimeZone zone;
        private boolean lenient = true;
        private Locale locale;
        private int firstDayOfWeek;
        private int minimalDaysInFirstWeek;

        public Builder() {}

        public Builder setInstant(long instant) {
            if (count > 0) throw new IllegalStateException();
            millis = instant;
            this.instant = true;
            return this;
        }

        public Builder setInstant(Date instant) {
            return setInstant(instant.getTime());
        }

        public Builder set(int field, int value) {
            if (field < 0 || field >= FIELD_COUNT) throw new IllegalArgumentException("field is invalid");
            return with(field, value);
        }

        private Builder with(int field, int value) {
            if (instant) throw new IllegalStateException("instant has been set");
            if (count == values.length) values = Arrays.copyOf(values, count * 2);
            values[count++] = field;
            values[count++] = value;
            return this;
        }

        public Builder setFields(int... fieldValuePairs) {
            int length = fieldValuePairs.length;
            if (length % 2 != 0) throw new IllegalArgumentException();
            if (instant) throw new IllegalStateException("instant has been set");
            if (count + length > Integer.MAX_VALUE / 2) throw new IllegalStateException("stamp counter overflow");
            for (int i = 0; i < length; i += 2) set(fieldValuePairs[i], fieldValuePairs[i + 1]);
            return this;
        }

        public Builder setDate(int year, int month, int dayOfMonth) {
            return with(YEAR, year).with(MONTH, month).with(DAY_OF_MONTH, dayOfMonth);
        }

        public Builder setTimeOfDay(int hourOfDay, int minute, int second) {
            return setTimeOfDay(hourOfDay, minute, second, 0);
        }

        public Builder setTimeOfDay(int hourOfDay, int minute, int second, int millis) {
            return with(HOUR_OF_DAY, hourOfDay).with(MINUTE, minute).with(SECOND, second).with(MILLISECOND, millis);
        }

        public Builder setWeekDate(int weekYear, int weekOfYear, int dayOfWeek) {
            return with(WEEK_YEAR, weekYear).with(WEEK_OF_YEAR, weekOfYear).with(DAY_OF_WEEK, dayOfWeek);
        }

        public Builder setTimeZone(TimeZone zone) {
            if (zone == null) throw new NullPointerException();
            this.zone = zone;
            return this;
        }

        public Builder setLenient(boolean lenient) {
            this.lenient = lenient;
            return this;
        }

        public Builder setCalendarType(String type) {
            if (type.equals("gregorian")) type = "gregory";
            if (!type.equals("gregory") && !type.equals("iso8601")) throw new IllegalArgumentException("unknown calendar type: " + type);
            if (this.type != null && !this.type.equals(type)) throw new IllegalStateException("calendar type override");
            this.type = type;
            return this;
        }

        public Builder setLocale(Locale locale) {
            if (locale == null) throw new NullPointerException();
            this.locale = locale;
            return this;
        }

        public Builder setWeekDefinition(int firstDayOfWeek, int minimalDaysInFirstWeek) {
            if (firstDayOfWeek < 1 || firstDayOfWeek > 7 || minimalDaysInFirstWeek < 1 || minimalDaysInFirstWeek > 7) throw new IllegalArgumentException();
            this.firstDayOfWeek = firstDayOfWeek;
            this.minimalDaysInFirstWeek = minimalDaysInFirstWeek;
            return this;
        }

        public Calendar build() {
            GregorianCalendar calendar = new GregorianCalendar(zone == null ? TimeZone.getDefault() : zone, locale == null ? Locale.getDefault(Locale.Category.FORMAT) : locale, false);
            boolean iso = "iso8601".equals(type);
            if (iso) calendar.setGregorianChange(new Date(Long.MIN_VALUE));
            calendar.setLenient(lenient);
            if (firstDayOfWeek != 0) {
                calendar.setFirstDayOfWeek(firstDayOfWeek);
                calendar.setMinimalDaysInFirstWeek(minimalDaysInFirstWeek);
            } else if (iso) {
                calendar.setFirstDayOfWeek(MONDAY);
                calendar.setMinimalDaysInFirstWeek(4);
            }
            if (instant) {
                calendar.setTimeInMillis(millis);
                calendar.complete();
                return calendar;
            }
            if (count == 0) return calendar;
            boolean week = weekDate();
            for (int i = 0; i < count; i += 2) if (!week || values[i] != WEEK_YEAR && values[i] != WEEK_OF_YEAR && values[i] != DAY_OF_WEEK) calendar.set(values[i] == WEEK_YEAR ? YEAR : values[i], values[i + 1]);
            if (week) {
                int number = last(WEEK_OF_YEAR);
                int day = last(DAY_OF_WEEK);
                calendar.setWeekDate(values[last(WEEK_YEAR) + 1], number < 0 ? 1 : values[number + 1], day < 0 ? calendar.getFirstDayOfWeek() : values[day + 1]);
            }
            calendar.complete();
            return calendar;
        }

        /** Where the field was set last, or -1. */
        private int last(int field) {
            for (int i = count - 2; i >= 0; i -= 2) if (values[i] == field) return i;
            return -1;
        }

        /** Whether the year of the weeks was set after the year. */
        private boolean weekDate() {
            return last(WEEK_YEAR) > last(YEAR);
        }
    }
}
