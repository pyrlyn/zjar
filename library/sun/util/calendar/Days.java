package sun.util.calendar;

/** The days of the Julian and the Gregorian calendar, counted from 1970-01-01. The year before 1 is 0, and months begin with 0. */
public final class Days {
    /** 1582-10-15, the first day of the Gregorian calendar, which followed 1582-10-04. */
    public static final long CHANGE = -141427;
    public static final int DAY = 86400000;

    /** 0000-03-01 of the two calendars. */
    private static final long GREGORIAN = -719468;
    private static final long JULIAN = -719470;

    private Days() {}

    public static boolean leap(long year, boolean gregorian) {
        return (year & 3) == 0 && (!gregorian || year % 100 != 0 || year % 400 == 0);
    }

    public static int length(long year, int month, boolean gregorian) {
        if (month == 1) return leap(year, gregorian) ? 29 : 28;
        return month == 3 || month == 5 || month == 8 || month == 10 ? 30 : 31;
    }

    /** Any day of the month will do, also one before or after it. */
    public static long of(long year, int month, long day, boolean gregorian) {
        // Years that begin in March end with the day that not all of them have.
        long from = month < 2 ? year - 1 : year;
        int months = month < 2 ? month + 10 : month - 2;
        long days = from * 365 + Math.floorDiv(from, 4L) + (months * 153 + 2) / 5 + day - 1;
        return gregorian ? days - Math.floorDiv(from, 100L) + Math.floorDiv(from, 400L) + GREGORIAN : days + JULIAN;
    }

    /** Year, month and day of the month. */
    public static void date(long day, boolean gregorian, long[] date) {
        long left = day - (gregorian ? GREGORIAN : JULIAN);
        long year = 0;
        if (gregorian) {
            long ages = Math.floorDiv(left, 146097L);
            left -= ages * 146097;
            long centuries = Math.min(left / 36524, 3);
            left -= centuries * 36524;
            year = ages * 400 + centuries * 100;
        }
        long fours = Math.floorDiv(left, 1461L);
        left -= fours * 1461;
        long ones = Math.min(left / 365, 3);
        left -= ones * 365;
        year += fours * 4 + ones;
        int months = (int) (left * 5 + 2) / 153;
        date[0] = months < 10 ? year : year + 1;
        date[1] = months < 10 ? months + 2 : months - 10;
        date[2] = left - (months * 153 + 2) / 5 + 1;
    }

    /** From 1 for Sunday to 7. */
    public static int weekday(long day) {
        return (int) Math.floorMod(day + 4, 7L) + 1;
    }
}
