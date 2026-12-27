package java.text;

import java.io.Serializable;
import java.time.format.TextStyle;
import java.time.temporal.ChronoField;
import java.util.Arrays;
import java.util.Locale;
import java.util.Objects;
import sun.util.resources.Texts;

public class DateFormatSymbols implements Serializable, Cloneable {
    private static final long serialVersionUID = -5987973545549424702L;

    static final String PATTERN_CHARS = "GyMdkHmsSEDFwWahKzZYuXL";
    /** Of the letters that `DateFormatSymbols` had at first. */
    private static final int LOCAL = 19;

    private String[] eras;
    private String[] months;
    private String[] shortMonths;
    private String[] weekdays;
    private String[] shortWeekdays;
    private String[] ampms;
    /** Null until it was set. */
    private String[][] zoneStrings;
    private String localPatternChars = PATTERN_CHARS.substring(0, LOCAL);
    final Locale locale;

    public DateFormatSymbols() {
        this(Texts.LOCALE);
    }

    public DateFormatSymbols(Locale locale) {
        if (locale == null) throw new NullPointerException();
        this.locale = locale;
        eras = Texts.eras(TextStyle.SHORT, locale).clone();
        months = Arrays.copyOf(Texts.of(ChronoField.MONTH_OF_YEAR, TextStyle.FULL, locale), 13);
        shortMonths = Arrays.copyOf(Texts.of(ChronoField.MONTH_OF_YEAR, TextStyle.SHORT, locale), 13);
        months[12] = "";
        shortMonths[12] = "";
        weekdays = days(TextStyle.FULL, locale);
        shortWeekdays = days(TextStyle.SHORT, locale);
        ampms = Texts.of(ChronoField.AMPM_OF_DAY, TextStyle.SHORT, locale).clone();
    }

    /** From Sunday, which is 1. */
    private static String[] days(TextStyle style, Locale locale) {
        String[] result = new String[8];
        result[0] = "";
        for (int i = 0; i < 7; i++) result[(i + 1) % 7 + 1] = Texts.of(ChronoField.DAY_OF_WEEK, style, locale)[i];
        return result;
    }

    public static Locale[] getAvailableLocales() {
        return new Locale[] {Locale.ROOT, Locale.ENGLISH, Locale.UK, Locale.US};
    }

    public static final DateFormatSymbols getInstance() {
        return new DateFormatSymbols();
    }

    public static final DateFormatSymbols getInstance(Locale locale) {
        return new DateFormatSymbols(locale);
    }

    private static String[] copy(String[] strings) {
        return Arrays.copyOf(strings, strings.length);
    }

    public String[] getEras() {
        return copy(eras);
    }

    public void setEras(String[] newEras) {
        eras = Arrays.copyOf(newEras, newEras.length);
    }

    public String[] getMonths() {
        return copy(months);
    }

    public void setMonths(String[] newMonths) {
        months = Arrays.copyOf(newMonths, newMonths.length);
    }

    public String[] getShortMonths() {
        return copy(shortMonths);
    }

    public void setShortMonths(String[] newShortMonths) {
        shortMonths = Arrays.copyOf(newShortMonths, newShortMonths.length);
    }

    public String[] getWeekdays() {
        return copy(weekdays);
    }

    public void setWeekdays(String[] newWeekdays) {
        weekdays = Arrays.copyOf(newWeekdays, newWeekdays.length);
    }

    public String[] getShortWeekdays() {
        return copy(shortWeekdays);
    }

    public void setShortWeekdays(String[] newShortWeekdays) {
        shortWeekdays = Arrays.copyOf(newShortWeekdays, newShortWeekdays.length);
    }

    public String[] getAmPmStrings() {
        return copy(ampms);
    }

    public void setAmPmStrings(String[] newAmpms) {
        ampms = Arrays.copyOf(newAmpms, newAmpms.length);
    }

    public String[][] getZoneStrings() {
        return copy(zones());
    }

    public void setZoneStrings(String[][] newZoneStrings) {
        int rows = newZoneStrings.length;
        for (int i = 0; i < rows; i++) if (newZoneStrings[i].length < 5) throw new IllegalArgumentException("Row " + i + " of the input array does not have a length of at least 5");
        String[][] copy = copy(newZoneStrings);
        zoneStrings = copy;
    }

    private static String[][] copy(String[][] rows) {
        String[][] result = new String[rows.length][];
        for (int i = 0; i < rows.length; i++) result[i] = copy(rows[i]);
        return result;
    }

    private String[][] zones() {
        return zoneStrings == null ? Texts.zones(locale) : zoneStrings;
    }

    /** The rows that were set, or null. */
    String[][] ownZones() {
        return zoneStrings;
    }

    public String getLocalPatternChars() {
        return localPatternChars;
    }

    public void setLocalPatternChars(String newLocalPatternChars) {
        localPatternChars = newLocalPatternChars.toString();
    }

    public Object clone() {
        try {
            return super.clone();
        } catch (CloneNotSupportedException e) {
            throw new Error(e);
        }
    }

    public int hashCode() {
        int hash = 5;
        for (String[] strings : new String[][] {eras, months, shortMonths, weekdays, shortWeekdays, ampms}) hash = 11 * hash + Arrays.hashCode(strings);
        hash = 11 * hash + Arrays.deepHashCode(zones());
        return 11 * hash + Objects.hashCode(localPatternChars);
    }

    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;
        DateFormatSymbols other = (DateFormatSymbols) obj;
        return Arrays.equals(eras, other.eras) && Arrays.equals(months, other.months) && Arrays.equals(shortMonths, other.shortMonths)
            && Arrays.equals(weekdays, other.weekdays) && Arrays.equals(shortWeekdays, other.shortWeekdays) && Arrays.equals(ampms, other.ampms)
            && (zoneStrings == null && other.zoneStrings == null && locale.equals(other.locale) || Arrays.deepEquals(zones(), other.zones()))
            && Objects.equals(localPatternChars, other.localPatternChars);
    }
}
