package java.text;

import java.util.ArrayList;
import java.util.Calendar;

/** The fields of a date that is read, which go into a calendar in the order of the text. */
final class FieldValues {
    /** Fields that no calendar has. */
    static final int WEEK_YEAR = Calendar.FIELD_COUNT;
    static final int ISO_DAY_OF_WEEK = 1000;

    private final int[] values = new int[WEEK_YEAR + 1];
    /** Each field once, the last one that was set at the end. */
    private final ArrayList<Integer> order = new ArrayList<>();

    static int isoDay(int day) {
        return day == Calendar.SUNDAY ? 7 : day - 1;
    }

    /** Days that no week has stay as they are. */
    private static int day(int isoDay) {
        return isoDay < 1 || isoDay > 7 ? isoDay : isoDay % 7 + 1;
    }

    void set(int field, int value) {
        if (field == ISO_DAY_OF_WEEK) {
            field = Calendar.DAY_OF_WEEK;
            value = day(value);
        }
        clear(field);
        order.add(field);
        values[field] = value;
    }

    void clear(int field) {
        order.remove((Integer) field);
        values[field] = 0;
    }

    void addYears(int count) {
        values[Calendar.YEAR] += count;
        values[WEEK_YEAR] += count;
    }

    Calendar put(Calendar calendar) {
        boolean week = order.indexOf(WEEK_YEAR) > order.indexOf(Calendar.YEAR);
        if (week && !calendar.isWeekDateSupported()) {
            if (!order.contains(Calendar.YEAR)) set(Calendar.YEAR, values[WEEK_YEAR]);
            week = false;
        }
        calendar.clear();
        for (int field : order) if (field != WEEK_YEAR) calendar.set(field, values[field]);
        if (week) {
            int weekOfYear = order.contains(Calendar.WEEK_OF_YEAR) ? values[Calendar.WEEK_OF_YEAR] : 1;
            int day = order.contains(Calendar.DAY_OF_WEEK) ? values[Calendar.DAY_OF_WEEK] : calendar.getFirstDayOfWeek();
            if ((day < 1 || day > 7) && calendar.isLenient()) {
                weekOfYear += Math.floorDiv(day - 1, 7);
                day = day(Math.floorMod(day - 1, 7) + 1);
            }
            calendar.setWeekDate(values[WEEK_YEAR], weekOfYear, day);
        }
        return calendar;
    }
}
