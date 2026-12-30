package java.util;

import java.time.Instant;
import java.time.ZonedDateTime;
import sun.util.calendar.Days;
import sun.util.calendar.ZoneInfo;
import sun.util.resources.Texts;

public class GregorianCalendar extends Calendar {
    static final long serialVersionUID = -8125100834729963327L;

    public static final int BC = 0;
    public static final int AD = 1;

    private static final long DAY = Days.DAY;
    private static final int HOURS = 3600000;

    private static final int[] LOWEST = {BC, 1, JANUARY, 1, 0, 1, 1, SUNDAY, 1, AM, 0, 0, 0, 0, 0, -13 * HOURS, 0};
    private static final int[] LEAST_HIGHEST = {AD, 292269054, DECEMBER, 52, 4, 28, 365, SATURDAY, 4, PM, 11, 23, 59, 59, 999, 14 * HOURS, 1200000};
    private static final int[] HIGHEST = {AD, 292278994, DECEMBER, 53, 6, 31, 366, SATURDAY, 6, PM, 11, 23, 59, 59, 999, 14 * HOURS, 2 * HOURS};

    private static final int DATES = 1 << ERA | 1 << YEAR | 1 << MONTH | 1 << DAY_OF_MONTH | 1 << DAY_OF_WEEK;
    private static final int COUNTS = 1 << DAY_OF_YEAR | 1 << WEEK_OF_YEAR | 1 << WEEK_OF_MONTH | 1 << DAY_OF_WEEK_IN_MONTH;
    private static final int TIMES = 1 << AM_PM | 1 << HOUR | 1 << HOUR_OF_DAY | 1 << MINUTE | 1 << SECOND | 1 << MILLISECOND;
    private static final int OFFSETS = 1 << ZONE_OFFSET | 1 << DST_OFFSET;

    /** The first moment and the first day of the Gregorian calendar, and the years of that day and of the one before it. */
    private long change = Days.CHANGE * DAY;
    private long changeDay = Days.CHANGE;
    private int changeYear = 1582;
    private int changeYearJulian = 1582;

    /** The calendar of the last time that was computed. It decides about the days that both have. */
    private boolean julian;

    public GregorianCalendar() {
        this(TimeZone.getDefault(), Locale.getDefault(Locale.Category.FORMAT));
    }

    public GregorianCalendar(TimeZone zone) {
        this(zone, Locale.getDefault(Locale.Category.FORMAT));
    }

    public GregorianCalendar(Locale aLocale) {
        this(TimeZone.getDefault(), aLocale);
    }

    public GregorianCalendar(TimeZone zone, Locale aLocale) {
        this(zone, aLocale, true);
    }

    /** Without the time of now, no field is set. */
    GregorianCalendar(TimeZone zone, Locale locale, boolean now) {
        super(zone, locale);
        if (now) setTimeInMillis(System.currentTimeMillis());
    }

    public GregorianCalendar(int year, int month, int dayOfMonth) {
        this(year, month, dayOfMonth, 0, 0, 0);
    }

    public GregorianCalendar(int year, int month, int dayOfMonth, int hourOfDay, int minute) {
        this(year, month, dayOfMonth, hourOfDay, minute, 0);
    }

    public GregorianCalendar(int year, int month, int dayOfMonth, int hourOfDay, int minute, int second) {
        this(TimeZone.getDefault(), Locale.getDefault(Locale.Category.FORMAT), false);
        set(year, month, dayOfMonth);
        boolean afternoon = hourOfDay >= 12 && hourOfDay <= 23;
        set(AM_PM, afternoon ? PM : AM);
        set(HOUR, afternoon ? hourOfDay - 12 : hourOfDay);
        set(HOUR_OF_DAY, hourOfDay);
        set(MINUTE, minute);
        set(SECOND, second);
    }

    public void setGregorianChange(Date date) {
        long time = date.getTime();
        if (time == change) return;
        complete();
        change = time;
        changeDay = Math.floorDiv(time, DAY);
        // A calendar that is never Gregorian.
        if (time == Long.MAX_VALUE) changeDay++;
        long[] parts = new long[3];
        Days.date(changeDay, true, parts);
        changeYear = (int) parts[0];
        Days.date(changeDay - 1, false, parts);
        changeYearJulian = (int) parts[0];
        if (this.time < change) stale();
    }

    public final Date getGregorianChange() {
        return new Date(change);
    }

    public boolean isLeapYear(int year) {
        if ((year & 3) != 0) return false;
        if (year > changeYear) return Days.leap(year, true);
        if (year < changeYearJulian) return true;
        // In the year of the change the end of February decides.
        return Days.leap(year, changeYear != changeYearJulian ? year == changeYear : Days.of(year, FEBRUARY, 28, true) >= changeDay);
    }

    public String getCalendarType() {
        return "gregory";
    }

    public boolean equals(Object obj) {
        return obj instanceof GregorianCalendar && super.equals(obj) && changeDay == ((GregorianCalendar) obj).changeDay;
    }

    public int hashCode() {
        // Java counts from the year 1.
        return super.hashCode() ^ (int) (changeDay + 719163);
    }

    /** The first day of the month that there was. */
    private long start(long year, int month) {
        long day = Days.of(year, month, 1, true);
        if (day >= changeDay) return day;
        day = Days.of(year, month, 1, false);
        return Math.min(day, changeDay);
    }

    private long next(long year, int month) {
        return month == DECEMBER ? start(year + 1, JANUARY) : start(year, month + 1);
    }

    private long[] date(long day) {
        long[] parts = new long[3];
        Days.date(day, day >= changeDay, parts);
        return parts;
    }

    /** The first day of the first week of a month or year that begins on that day. */
    private long week(long day) {
        long first = before(day + 6, getFirstDayOfWeek());
        return first - day >= getMinimalDaysInFirstWeek() ? first - 7 : first;
    }

    /** That day if it is that day of the week, or the last one before it that is. */
    private static long before(long day, int weekday) {
        return day - Math.floorMod(Days.weekday(day) - weekday, 7);
    }

    private long year() {
        return internalGet(ERA) == BC ? 1L - internalGet(YEAR) : internalGet(YEAR);
    }

    /** What the clocks show, as days since 1970. */
    private long today() {
        return Days.of(year(), internalGet(MONTH), internalGet(DAY_OF_MONTH), !julian);
    }

    private boolean changing(long year) {
        return year == changeYear || year == changeYearJulian;
    }

    private boolean changing(long day, long after) {
        return day < changeDay && changeDay <= after;
    }

    protected void computeFields() {
        int mask = ALL_FIELDS;
        if (areFieldsSet && !areAllFieldsSet) {
            mask = setFields();
            int others = ALL_FIELDS & ~mask;
            if (others != 0) mask |= compute(others, mask & OFFSETS);
        } else {
            compute(mask, 0);
        }
        computed(mask);
    }

    /** Computes these fields and those that come with them. The offsets in the second mask are not those of the zone. */
    private int compute(int mask, int given) {
        int[] offsets = new int[2];
        if (given != OFFSETS) ZoneInfo.offsets(getTimeZone(), time, offsets);
        if ((given & 1 << ZONE_OFFSET) != 0) offsets[0] = internalGet(ZONE_OFFSET);
        if ((given & 1 << DST_OFFSET) != 0) offsets[1] = internalGet(DST_OFFSET);
        long day = Math.floorDiv(time, DAY);
        long rest = Math.floorMod(time, DAY) + offsets[0] + offsets[1];
        day += Math.floorDiv(rest, DAY);
        int left = (int) Math.floorMod(rest, DAY);
        julian = day < changeDay;
        long[] date = date(day);
        long year = date[0];
        int month = (int) date[1];
        if ((mask & DATES) != 0) {
            put(ERA, year > 0 ? AD : BC);
            put(YEAR, (int) (year > 0 ? year : 1 - year));
            put(MONTH, month);
            put(DAY_OF_MONTH, (int) date[2]);
            put(DAY_OF_WEEK, Days.weekday(day));
            mask |= DATES;
        }
        if ((mask & TIMES) != 0) {
            int hour = left / HOURS;
            put(AM_PM, hour / 12);
            put(HOUR, hour % 12);
            put(HOUR_OF_DAY, hour);
            put(MINUTE, left / 60000 % 60);
            put(SECOND, left / 1000 % 60);
            put(MILLISECOND, left % 1000);
            mask |= TIMES;
        }
        if ((mask & OFFSETS) != 0) {
            put(ZONE_OFFSET, offsets[0]);
            put(DST_OFFSET, offsets[1]);
            mask |= OFFSETS;
        }
        if ((mask & COUNTS) != 0) {
            long first = start(year, month);
            put(DAY_OF_YEAR, (int) (day - start(year, JANUARY)) + 1);
            put(WEEK_OF_YEAR, (int) ((day - week(start(weekYear(day, year), JANUARY))) / 7) + 1);
            put(WEEK_OF_MONTH, (int) Math.floorDiv(day - week(first), 7L) + 1);
            put(DAY_OF_WEEK_IN_MONTH, (int) (day - first) / 7 + 1);
            mask |= COUNTS;
        }
        return mask;
    }

    /** The year that has the week of the day, which is in that year. */
    private long weekYear(long day, long year) {
        if (day < week(start(year, JANUARY))) return year - 1;
        return day < week(start(year + 1, JANUARY)) ? year : year + 1;
    }

    protected void computeTime() {
        int[] before = null;
        if (!isLenient()) {
            before = fields.clone();
            for (int i = 0; i < FIELD_COUNT; i++) {
                if (given(i) && (before[i] < getMinimum(i) || before[i] > getMaximum(i))) throw new IllegalArgumentException(name(i));
            }
        }
        int mask = deciding();
        long year = isSet(YEAR) ? internalGet(YEAR) : 1970;
        int era = isSet(ERA) ? internalGet(ERA) : AD;
        if (era != BC && era != AD) throw new IllegalArgumentException("Invalid era");
        if (era == BC) year = 1 - year;
        if (year <= 0 && !isSet(ERA)) {
            mask |= 1 << ERA;
            computed(1 << ERA);
        }
        long hours = 0;
        if ((mask & 1 << HOUR_OF_DAY) != 0) {
            hours = internalGet(HOUR_OF_DAY);
        } else {
            hours = internalGet(HOUR);
            if ((mask & 1 << AM_PM) != 0) hours += 12L * internalGet(AM_PM);
        }
        long rest = ((hours * 60 + internalGet(MINUTE)) * 60 + internalGet(SECOND)) * 1000 + internalGet(MILLISECOND);
        long wall = day(year, mask, Math.floorDiv(rest, DAY)) * DAY + Math.floorMod(rest, DAY);
        int[] offsets = new int[2];
        int given = mask & OFFSETS;
        if (given != OFFSETS) {
            if (getTimeZone() instanceof ZoneInfo) ZoneInfo.offsetsOfWall(getTimeZone(), wall, offsets);
            else ZoneInfo.offsets(getTimeZone(), wall - ((given & 1 << ZONE_OFFSET) != 0 ? internalGet(ZONE_OFFSET) : getTimeZone().getRawOffset()), offsets);
        }
        if ((given & 1 << ZONE_OFFSET) != 0) offsets[0] = internalGet(ZONE_OFFSET);
        if ((given & 1 << DST_OFFSET) != 0) offsets[1] = internalGet(DST_OFFSET);
        time = wall - offsets[0] - offsets[1];
        mask = compute(mask | setFields(), given);
        if (before != null) {
            for (int i = 0; i < FIELD_COUNT; i++) {
                if (!given(i) || before[i] == internalGet(i)) continue;
                String problem = name(i) + ": " + before[i] + " -> " + internalGet(i);
                System.arraycopy(before, 0, fields, 0, FIELD_COUNT);
                throw new IllegalArgumentException(problem);
            }
        }
        only(mask);
    }

    /** The day that the fields say, in the calendar that has it, with the days that the hours are worth. */
    private long day(long year, int mask, long more) {
        if (year > changeYear && year > changeYearJulian) {
            long day = day(year, mask, true) + more;
            if (day >= changeDay) return day;
        }
        long old = day(year, mask, false) + more;
        // The days and weeks of the year of the change count from its first day.
        if ((mask & 1 << MONTH) == 0 && year == changeYear) return year == changeYearJulian ? old : day(year, mask, true) + more;
        if (year < changeYear && year < changeYearJulian) return old;
        long day = day(year, mask, true) + more;
        if (day >= changeDay) return old >= changeDay || !julian ? day : old;
        if (old >= changeDay && !isLenient()) throw new IllegalArgumentException("the specified date doesn't exist");
        return old;
    }

    private long day(long year, int mask, boolean gregorian) {
        int month = JANUARY;
        if ((mask & 1 << MONTH) != 0) {
            month = isSet(MONTH) ? internalGet(MONTH) : JANUARY;
            year += Math.floorDiv(month, 12);
            month = Math.floorMod(month, 12);
        }
        long day = Days.of(year, month, 1, gregorian);
        boolean weekday = (mask & 1 << DAY_OF_WEEK) != 0;
        if ((mask & 1 << MONTH) != 0) {
            if ((mask & 1 << DAY_OF_MONTH) != 0) return isSet(DAY_OF_MONTH) ? day + internalGet(DAY_OF_MONTH) - 1 : day;
            if ((mask & 1 << WEEK_OF_MONTH) != 0) {
                long first = week(day);
                if (weekday) first = before(first + 6, internalGet(DAY_OF_WEEK));
                return first + 7L * (internalGet(WEEK_OF_MONTH) - 1);
            }
            int wanted = weekday ? internalGet(DAY_OF_WEEK) : getFirstDayOfWeek();
            int count = (mask & 1 << DAY_OF_WEEK_IN_MONTH) != 0 ? internalGet(DAY_OF_WEEK_IN_MONTH) : 1;
            if (count >= 0) return before(day + 7L * count - 1, wanted);
            return before(day + Days.length(year, month, gregorian) + 7L * (count + 1) - 1, wanted);
        }
        if (year == changeYear && gregorian && day < changeDay && changeYear != changeYearJulian) day = changeDay;
        if ((mask & 1 << DAY_OF_YEAR) != 0) return day + internalGet(DAY_OF_YEAR) - 1;
        long first = week(day);
        if (weekday) first = before(first + 6, internalGet(DAY_OF_WEEK));
        return first + 7L * (internalGet(WEEK_OF_YEAR) - 1);
    }

    private static void check(int field) {
        if (field < 0 || field >= ZONE_OFFSET) throw new IllegalArgumentException();
    }

    private void setYear(long year) {
        set(YEAR, (int) (year > 0 ? year : 1 - year));
        int era = year > 0 ? AD : BC;
        if (era != internalGet(ERA)) set(ERA, era);
    }

    /** Not after the end of the month. */
    private void pin(boolean changing) {
        if (changing) {
            // The month that the day is in now, which can be the next one.
            GregorianCalendar other = whole();
            int last = other.getActualMaximum(DAY_OF_MONTH);
            if (internalGet(DAY_OF_MONTH) > last) set(DAY_OF_MONTH, last);
            return;
        }
        long[] last = date(next(year(), internalGet(MONTH)) - 1);
        if (internalGet(DAY_OF_MONTH) > last[2]) set(DAY_OF_MONTH, (int) last[2]);
    }

    public void add(int field, int amount) {
        if (amount == 0) return;
        check(field);
        complete();
        if (field == YEAR) {
            setYear(year() + amount);
            pin(changing(internalGet(YEAR)));
        } else if (field == MONTH) {
            long month = (long) internalGet(MONTH) + amount;
            long years = Math.floorDiv(month, 12L);
            if (years != 0) setYear(year() + years);
            set(MONTH, (int) Math.floorMod(month, 12L));
            pin(changing(internalGet(YEAR)));
        } else if (field == ERA) {
            set(ERA, Math.min(Math.max((long) internalGet(ERA) + amount, 0), 1) == 0 ? BC : AD);
        } else if (field >= HOUR) {
            setTimeInMillis(time + (long) amount * (field == MILLISECOND ? 1 : field == SECOND ? 1000 : field == MINUTE ? 60000 : HOURS));
        } else {
            boolean weeks = field == WEEK_OF_YEAR || field == WEEK_OF_MONTH || field == DAY_OF_WEEK_IN_MONTH;
            long rest = ((internalGet(HOUR_OF_DAY) * 60L + internalGet(MINUTE)) * 60 + internalGet(SECOND)) * 1000 + internalGet(MILLISECOND);
            long days = weeks ? 7L * amount : amount;
            if (field == AM_PM) {
                rest += amount % 2 * 12L * HOURS;
                days = amount / 2;
            }
            // The clocks show the same time on the new day, if they show it at all.
            int offset = internalGet(ZONE_OFFSET) + internalGet(DST_OFFSET);
            long wall = (today() + days) * DAY + rest;
            setTimeInMillis(wall - offset);
            int change = offset - internalGet(ZONE_OFFSET) - internalGet(DST_OFFSET);
            if (change == 0) return;
            setTimeInMillis(time + change);
            if (today() != Math.floorDiv(wall, DAY)) setTimeInMillis(time - change);
        }
    }

    public void roll(int field, boolean up) {
        roll(field, up ? 1 : -1);
    }

    private static int rolled(int value, int amount, int lowest, int highest) {
        return lowest + (int) Math.floorMod((long) value - lowest + amount, (long) highest - lowest + 1);
    }

    private void setDate(long day) {
        long[] date = date(day);
        set(MONTH, (int) date[1]);
        set(DAY_OF_MONTH, (int) date[2]);
    }

    public void roll(int field, int amount) {
        if (amount == 0) return;
        check(field);
        complete();
        int value = internalGet(field);
        long year = year();
        int month = internalGet(MONTH);
        long today = today();
        long first = start(year, month);
        int days = (int) (next(year, month) - first);
        switch (field) {
            case HOUR:
            case HOUR_OF_DAY: {
                int half = field == HOUR ? internalGet(AM_PM) * 12 : 0;
                int highest = field == HOUR ? 11 : 23;
                int before = internalGet(HOUR_OF_DAY);
                int hour = rolled(value, amount, 0, highest);
                setHour(hour + half);
                // At a change of the clocks, or after a whole turn.
                if (internalGet(HOUR_OF_DAY) == before) setHour(rolled(hour, amount > 0 ? 1 : -1, 0, highest) + half);
                return;
            }
            case MONTH:
                set(MONTH, rolled(value, amount, 0, getActualMaximum(MONTH)));
                pin(changing(year));
                return;
            case WEEK_OF_YEAR:
                rollWeek(amount, year, today);
                return;
            case WEEK_OF_MONTH: {
                long week = week(first);
                long day = week + (rolled(value, amount, 1, getActualMaximum(WEEK_OF_MONTH)) - 1) * 7L + Math.floorMod(internalGet(DAY_OF_WEEK) - getFirstDayOfWeek(), 7);
                set(DAY_OF_MONTH, (int) date(Math.min(Math.max(day, first), first + days - 1))[2]);
                return;
            }
            case DAY_OF_MONTH:
                set(DAY_OF_MONTH, (int) date(first + rolled((int) (today - first), amount, 0, days - 1))[2]);
                return;
            case DAY_OF_YEAR: {
                int highest = getActualMaximum(DAY_OF_YEAR);
                if (changing(year)) setDate(today - value + 1 + rolled(value, amount, 1, highest) - 1);
                else set(DAY_OF_YEAR, rolled(value, amount, 1, highest));
                return;
            }
            case DAY_OF_WEEK: {
                long week = before(today, getFirstDayOfWeek());
                long day = week + rolled((int) (today - week), amount, 0, 6);
                int number = internalGet(WEEK_OF_YEAR);
                if (!changing(year) && number > 1 && number < 52) {
                    set(WEEK_OF_YEAR, number);
                    set(DAY_OF_WEEK, Days.weekday(day));
                    return;
                }
                if (day == today) return;
                setYear(date(day)[0]);
                setDate(day);
                return;
            }
            case DAY_OF_WEEK_IN_MONTH: {
                int same = (int) (today - first) % 7;
                int rolled = rolled(value, amount, 1, (days - same + 6) / 7);
                if (changing(year)) {
                    set(DAY_OF_MONTH, (int) date(first + (rolled - 1) * 7L + same)[2]);
                } else {
                    set(DAY_OF_WEEK, internalGet(DAY_OF_WEEK));
                    set(DAY_OF_WEEK_IN_MONTH, rolled);
                }
                return;
            }
            default:
                set(field, rolled(value, amount, getMinimum(field), getMaximum(field)));
        }
    }

    /** On the day that the zone says, and with the minutes that it says. No other field changes. */
    private void setHour(int hour) {
        int[] offsets = new int[2];
        int offset = ZoneInfo.offsets(getTimeZone(), time, offsets);
        long now = time + offset;
        long wall = Math.floorDiv(now, DAY) * DAY + (long) hour * HOURS + Math.floorMod(now, (long) HOURS);
        time = wall - ZoneInfo.offsetsOfWall(getTimeZone(), wall, offsets);
        offset = ZoneInfo.offsets(getTimeZone(), time, offsets);
        int shown = (int) (Math.floorMod(time + offset, DAY) / HOURS);
        put(HOUR_OF_DAY, shown);
        put(AM_PM, shown / 12);
        put(HOUR, shown % 12);
        put(ZONE_OFFSET, offsets[0]);
        put(DST_OFFSET, offsets[1]);
    }

    /** The other weeks of the year of the date with that day of the week. */
    private void rollWeek(int amount, long year, long today) {
        int week = internalGet(WEEK_OF_YEAR);
        int lowest = 1;
        int highest = getActualMaximum(WEEK_OF_YEAR);
        long own = getWeekYear();
        set(DAY_OF_WEEK, internalGet(DAY_OF_WEEK));
        // Offsets that were set give way to those of the zone.
        if (!changing(year)) complete();
        if (own == year || changing(year)) {
            int value = week + amount;
            if (value <= lowest || value >= highest) {
                if (date(today - 7L * (week - lowest))[0] != year) lowest++;
                if (date(today + 7L * (highest - week))[0] != year) highest--;
            }
        } else if (own > year) {
            if (amount < 0) amount++;
            week = highest;
        } else {
            if (amount > 0) amount -= week - highest;
            week = lowest;
        }
        int rolled = rolled(week, amount, lowest, highest);
        if (changing(year)) {
            setDate(today + 7L * (rolled - week));
            return;
        }
        set(WEEK_OF_YEAR, rolled);
    }

    public int getMinimum(int field) {
        return LOWEST[field];
    }

    public int getMaximum(int field) {
        return HIGHEST[field];
    }

    public int getGreatestMinimum(int field) {
        if (field != DAY_OF_MONTH) return LOWEST[field];
        long[] date = date(changeDay);
        return Math.max(LOWEST[field], (int) date(start(date[0], (int) date[1]))[2]);
    }

    public int getLeastMaximum(int field) {
        int least = LEAST_HIGHEST[field];
        if (field < YEAR || field > DAY_OF_WEEK_IN_MONTH || field == DAY_OF_WEEK || change == Long.MIN_VALUE || change == Long.MAX_VALUE) return least;
        GregorianCalendar other = (GregorianCalendar) clone();
        other.setLenient(true);
        other.setTimeInMillis(change);
        least = Math.min(least, other.getActualMaximum(field));
        other.setTimeInMillis(change - 1);
        return Math.min(least, other.getActualMaximum(field));
    }

    /** One with all fields. */
    private GregorianCalendar whole() {
        if (areFieldsSet && areAllFieldsSet && isTimeSet) return this;
        GregorianCalendar other = (GregorianCalendar) clone();
        other.setLenient(true);
        other.complete();
        return other;
    }

    public int getActualMinimum(int field) {
        if (field != DAY_OF_MONTH) return getMinimum(field);
        GregorianCalendar other = whole();
        return (int) date(start(other.year(), other.internalGet(MONTH)))[2];
    }

    public int getActualMaximum(int field) {
        if (field < 0 || field >= FIELD_COUNT) throw new ArrayIndexOutOfBoundsException(field);
        if (field == ERA || field == DAY_OF_WEEK || field > DAY_OF_WEEK_IN_MONTH) return getMaximum(field);
        GregorianCalendar other = whole();
        long year = other.year();
        int month = other.internalGet(MONTH);
        long first = start(year, month);
        long next = next(year, month);
        switch (field) {
            case YEAR:
                return other.lastYear();
            case MONTH:
                return (int) date(start(year + 1, JANUARY) - 1)[1];
            case DAY_OF_MONTH:
                return (int) date(next - 1)[2];
            case DAY_OF_YEAR:
                return (int) (start(year + 1, JANUARY) - start(year, JANUARY));
            case WEEK_OF_YEAR:
                if (year > 0 && changing(year)) {
                    // Java asks whether the last week belongs to the year that was set.
                    long last = start(year + 1, JANUARY) - 1;
                    if (weekYear(last, year) != internalGet(YEAR)) last -= 7;
                    return (int) ((last - week(start(weekYear(last, date(last)[0]), JANUARY))) / 7) + 1;
                }
                return weeks(year);
            case WEEK_OF_MONTH:
                if (year <= 0) {
                    first = Days.of(1 - year, month, 1, false);
                    return (int) ((first + Days.length(1 - year, month, false) - 1 - week(first)) / 7) + 1;
                }
                // In the year of the change, Java looks at the weeks that have the day of the week of the date.
                return (int) (((changing(year) ? before(next - 1, other.internalGet(DAY_OF_WEEK)) : next - 1) - week(first)) / 7) + 1;
            default:
                return (int) (next - first - Math.floorMod(other.internalGet(DAY_OF_WEEK) - Days.weekday(first), 7) + 6) / 7;
        }
    }

    /** The last year in which that day of the year has a time. */
    private int lastYear() {
        GregorianCalendar end = (GregorianCalendar) clone();
        end.setLenient(true);
        end.setTimeInMillis(internalGet(ERA) == AD ? Long.MAX_VALUE : Long.MIN_VALUE);
        int last = end.internalGet(YEAR);
        long own = internalGet(DAY_OF_YEAR) * DAY + Math.floorMod(time + internalGet(ZONE_OFFSET) + internalGet(DST_OFFSET), DAY);
        long limit = end.internalGet(DAY_OF_YEAR) * DAY + Math.floorMod(Math.floorMod(end.time, DAY) + end.internalGet(ZONE_OFFSET) + end.internalGet(DST_OFFSET), DAY);
        return (internalGet(ERA) == AD ? own > limit : own < limit) ? last - 1 : last;
    }

    public Object clone() {
        return super.clone();
    }

    public TimeZone getTimeZone() {
        return super.getTimeZone();
    }

    public void setTimeZone(TimeZone zone) {
        super.setTimeZone(zone);
    }

    public final boolean isWeekDateSupported() {
        return true;
    }

    public int getWeekYear() {
        long year = get(ERA) == BC ? 1L - internalGet(YEAR) : internalGet(YEAR);
        if (year > 0) return (int) weekYear(today(), year);
        if (today() < week(start(year, JANUARY))) return (int) year - 1;
        // Java takes the next year from the numbers after Christ.
        long next = start(-year, JANUARY);
        return (int) (internalGet(DAY_OF_YEAR) - 1 - getActualMaximum(DAY_OF_YEAR) < week(next) - next ? year : year + 1);
    }

    public void setWeekDate(int weekYear, int weekOfYear, int dayOfWeek) {
        if (dayOfWeek < SUNDAY || dayOfWeek > SATURDAY) throw new IllegalArgumentException("invalid dayOfWeek: " + dayOfWeek);
        GregorianCalendar other = (GregorianCalendar) clone();
        other.setLenient(true);
        int era = other.get(ERA);
        other.clear();
        other.set(ERA, era);
        other.setTimeZone(TimeZone.getTimeZone("GMT"));
        other.set(YEAR, weekYear);
        other.set(WEEK_OF_YEAR, 1);
        other.set(DAY_OF_WEEK, getFirstDayOfWeek());
        int days = Math.floorMod(dayOfWeek - getFirstDayOfWeek(), 7) + 7 * (weekOfYear - 1);
        if (days != 0) other.add(DAY_OF_YEAR, days);
        else other.complete();
        if (!isLenient() && (other.getWeekYear() != weekYear || other.internalGet(WEEK_OF_YEAR) != weekOfYear || other.internalGet(DAY_OF_WEEK) != dayOfWeek)) throw new IllegalArgumentException();
        set(ERA, other.internalGet(ERA));
        set(YEAR, other.internalGet(YEAR));
        set(MONTH, other.internalGet(MONTH));
        set(DAY_OF_MONTH, other.internalGet(DAY_OF_MONTH));
        put(WEEK_OF_YEAR, weekOfYear);
        complete();
    }

    public int getWeeksInWeekYear() {
        GregorianCalendar other = whole();
        long year = other.getWeekYear();
        // As Java does, which takes the number of the year for one before Christ.
        if (other.internalGet(ERA) == BC) {
            if (!other.isLenient()) throw new IllegalArgumentException();
            return year == other.internalGet(YEAR) ? other.getActualMaximum(WEEK_OF_YEAR) : weeks(1 - year);
        }
        return weeks(year);
    }

    private int weeks(long year) {
        if (year <= 0) {
            // Java takes the weekdays of the year after Christ with the same number.
            long first = Days.of(1 - year, JANUARY, 1, false);
            return (int) ((week(first + (Days.leap(year, false) ? 366 : 365)) - week(first)) / 7);
        }
        return (int) ((week(start(year + 1, JANUARY)) - week(start(year, JANUARY))) / 7);
    }

    public ZonedDateTime toZonedDateTime() {
        return ZonedDateTime.ofInstant(Instant.ofEpochMilli(getTimeInMillis()), getTimeZone().toZoneId());
    }

    public static GregorianCalendar from(ZonedDateTime zdt) {
        GregorianCalendar calendar = new GregorianCalendar(TimeZone.getTimeZone(zdt.getZone()));
        calendar.setGregorianChange(new Date(Long.MIN_VALUE));
        calendar.setFirstDayOfWeek(MONDAY);
        calendar.setMinimalDaysInFirstWeek(4);
        try {
            calendar.setTimeInMillis(Math.addExact(Math.multiplyExact(zdt.toEpochSecond(), 1000L), zdt.getNano() / 1000000));
        } catch (ArithmeticException e) {
            throw new IllegalArgumentException(e);
        }
        return calendar;
    }
}
