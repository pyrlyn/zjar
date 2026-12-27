package java.text;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.GregorianCalendar;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TimeZone;
import sun.util.resources.Texts;

public class SimpleDateFormat extends DateFormat {
    private static final long serialVersionUID = 4774881970558875024L;

    /** What the letters of `DateFormatSymbols.PATTERN_CHARS` stand for in a calendar. A zone has two fields there. */
    private static final int[] FIELDS = {
        Calendar.ERA, Calendar.YEAR, Calendar.MONTH, Calendar.DATE, Calendar.HOUR_OF_DAY, Calendar.HOUR_OF_DAY, Calendar.MINUTE, Calendar.SECOND,
        Calendar.MILLISECOND, Calendar.DAY_OF_WEEK, Calendar.DAY_OF_YEAR, Calendar.DAY_OF_WEEK_IN_MONTH, Calendar.WEEK_OF_YEAR, Calendar.WEEK_OF_MONTH,
        Calendar.AM_PM, Calendar.HOUR, Calendar.HOUR, Calendar.ZONE_OFFSET, Calendar.ZONE_OFFSET, FieldValues.WEEK_YEAR, FieldValues.ISO_DAY_OF_WEEK,
        Calendar.ZONE_OFFSET, Calendar.MONTH,
    };
    private static final int[] NUMBERS = {
        ERA_FIELD, YEAR_FIELD, MONTH_FIELD, DATE_FIELD, HOUR_OF_DAY1_FIELD, HOUR_OF_DAY0_FIELD, MINUTE_FIELD, SECOND_FIELD,
        MILLISECOND_FIELD, DAY_OF_WEEK_FIELD, DAY_OF_YEAR_FIELD, DAY_OF_WEEK_IN_MONTH_FIELD, WEEK_OF_YEAR_FIELD, WEEK_OF_MONTH_FIELD,
        AM_PM_FIELD, HOUR1_FIELD, HOUR0_FIELD, TIMEZONE_FIELD, TIMEZONE_FIELD, YEAR_FIELD, DAY_OF_WEEK_FIELD, TIMEZONE_FIELD, MONTH_FIELD,
    };
    private static final Field[] PARTS = {
        Field.ERA, Field.YEAR, Field.MONTH, Field.DAY_OF_MONTH, Field.HOUR_OF_DAY1, Field.HOUR_OF_DAY0, Field.MINUTE, Field.SECOND,
        Field.MILLISECOND, Field.DAY_OF_WEEK, Field.DAY_OF_YEAR, Field.DAY_OF_WEEK_IN_MONTH, Field.WEEK_OF_YEAR, Field.WEEK_OF_MONTH,
        Field.AM_PM, Field.HOUR1, Field.HOUR0, Field.TIME_ZONE, Field.TIME_ZONE, Field.YEAR, Field.DAY_OF_WEEK, Field.TIME_ZONE, Field.MONTH,
    };

    /** Text, or a letter so many times. */
    private static final class Item {
        final String text;
        final char letter;
        final int count;

        Item(String text, char letter, int count) {
            this.text = text;
            this.letter = letter;
            this.count = count;
        }

        boolean isNumber() {
            return text == null && "GEazZX".indexOf(letter) < 0 && (letter != 'M' && letter != 'L' || count <= 2);
        }
    }

    private String pattern;
    private Item[] items;
    private DateFormatSymbols formatData;
    private final Locale locale;
    /** Whether the words are those of `formatData`, and not those of the calendar. */
    private boolean ownWords;
    private Date defaultCenturyStart;
    private int defaultCenturyStartYear;
    /** That of the first number format that was used, or 0. */
    private char zeroDigit;
    private final NumberFormat firstNumberFormat;

    public SimpleDateFormat() {
        this(Texts.pattern(java.time.format.FormatStyle.SHORT, java.time.format.FormatStyle.SHORT, Locale.getDefault(Locale.Category.FORMAT)), Locale.getDefault(Locale.Category.FORMAT));
    }

    public SimpleDateFormat(String pattern) {
        this(pattern, Locale.getDefault(Locale.Category.FORMAT));
    }

    public SimpleDateFormat(String pattern, Locale locale) {
        this(pattern, locale, null);
    }

    public SimpleDateFormat(String pattern, DateFormatSymbols formatSymbols) {
        this(pattern, Locale.getDefault(Locale.Category.FORMAT), (DateFormatSymbols) formatSymbols.clone());
    }

    private SimpleDateFormat(String pattern, Locale locale, DateFormatSymbols own) {
        if (pattern == null || locale == null) throw new NullPointerException();
        this.pattern = pattern;
        this.locale = locale;
        ownWords = own != null;
        formatData = ownWords ? own : new DateFormatSymbols(locale);
        calendar = Calendar.getInstance(locale);
        items = compile(pattern);
        numberFormat = NumberFormat.getIntegerInstance(locale);
        numberFormat.setGroupingUsed(false);
        firstNumberFormat = (NumberFormat) numberFormat.clone();
        calendar.setTimeInMillis(System.currentTimeMillis());
        calendar.add(Calendar.YEAR, -80);
        startCentury(calendar.getTime());
    }

    private static Item[] compile(String pattern) {
        ArrayList<Item> items = new ArrayList<>();
        StringBuilder text = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < pattern.length(); i++) {
            char c = pattern.charAt(i);
            if (c == '\'') {
                if (i + 1 < pattern.length() && pattern.charAt(i + 1) == '\'') {
                    text.append(c);
                    i++;
                } else {
                    quoted = !quoted;
                }
            } else if (quoted || (c < 'a' || c > 'z') && (c < 'A' || c > 'Z')) {
                text.append(c);
            } else {
                if (DateFormatSymbols.PATTERN_CHARS.indexOf(c) < 0) throw new IllegalArgumentException("Illegal pattern character '" + c + "'");
                if (text.length() > 0) items.add(new Item(text.toString(), '\0', 0));
                text.setLength(0);
                int start = i;
                while (i + 1 < pattern.length() && pattern.charAt(i + 1) == c) i++;
                int count = i + 1 - start;
                if (c == 'X' && count > 3) throw new IllegalArgumentException("invalid ISO 8601 format: length=" + count);
                items.add(new Item(null, c, count));
            }
        }
        if (quoted) throw new IllegalArgumentException("Unterminated quote");
        if (text.length() > 0) items.add(new Item(text.toString(), '\0', 0));
        return items.toArray(new Item[0]);
    }

    private void startCentury(Date startDate) {
        defaultCenturyStart = startDate;
        calendar.setTime(startDate);
        defaultCenturyStartYear = calendar.get(Calendar.YEAR);
    }

    public void set2DigitYearStart(Date startDate) {
        startCentury(new Date(startDate.getTime()));
    }

    public Date get2DigitYearStart() {
        return (Date) defaultCenturyStart.clone();
    }

    public StringBuffer format(Date date, StringBuffer toAppendTo, FieldPosition pos) {
        return format(date, toAppendTo, new Fields.Search(pos));
    }

    public AttributedCharacterIterator formatToCharacterIterator(Object obj) {
        Fields.All all = new Fields.All();
        Date date;
        if (obj instanceof Date) date = (Date) obj;
        else if (obj instanceof Number) date = new Date(((Number) obj).longValue());
        else if (obj == null) throw new NullPointerException("formatToCharacterIterator must be passed non-null object");
        else throw new IllegalArgumentException("Cannot format given Object as a Date");
        return all.over(format(date, new StringBuffer(), all).toString());
    }

    private StringBuffer format(Date date, StringBuffer result, Fields fields) {
        calendar.setTime(date);
        for (Item item : items) {
            if (item.text != null) {
                result.append(item.text);
                continue;
            }
            int start = result.length();
            format(item.letter, item.count, result);
            int index = DateFormatSymbols.PATTERN_CHARS.indexOf(item.letter);
            fields.add(NUMBERS[index], PARTS[index], PARTS[index], start, result.length());
        }
        return result;
    }

    private void format(char letter, int count, StringBuffer result) {
        boolean full = count >= 4;
        if (letter == 'Y' && !calendar.isWeekDateSupported()) letter = 'y';
        int field = FIELDS[DateFormatSymbols.PATTERN_CHARS.indexOf(letter)];
        int value = letter == 'Y' ? calendar.getWeekYear() : letter == 'u' ? FieldValues.isoDay(calendar.get(Calendar.DAY_OF_WEEK)) : calendar.get(field);
        String word = null;
        switch (letter) {
            case 'G':
                if (!ownWords) word = calendar.getDisplayName(field, full ? Calendar.LONG : Calendar.SHORT, locale);
                else if (value < formatData.getEras().length) word = formatData.getEras()[value];
                if (word == null) word = "";
                break;
            case 'y':
            case 'Y':
                if (count == 2 && calendar instanceof GregorianCalendar) number(value, 2, 2, result);
                else number(value, count, Integer.MAX_VALUE, result);
                return;
            case 'M':
            case 'L':
                if (count < 3) value++;
                else if (ownWords) word = (full ? formatData.getMonths() : formatData.getShortMonths())[value];
                else if (letter == 'M') word = calendar.getDisplayName(field, full ? Calendar.LONG_FORMAT : Calendar.SHORT_FORMAT, locale);
                else word = calendar.getDisplayName(field, full ? Calendar.LONG_STANDALONE : Calendar.SHORT_STANDALONE, locale);
                break;
            case 'k':
                if (value == 0) value = calendar.getMaximum(Calendar.HOUR_OF_DAY) + 1;
                break;
            case 'h':
                if (value == 0) value = calendar.getLeastMaximum(Calendar.HOUR) + 1;
                break;
            case 'E':
                if (ownWords) word = (full ? formatData.getWeekdays() : formatData.getShortWeekdays())[value];
                else word = calendar.getDisplayName(field, full ? Calendar.LONG_FORMAT : Calendar.SHORT_FORMAT, locale);
                break;
            case 'a':
                word = ownWords ? formatData.getAmPmStrings()[value] : calendar.getDisplayName(field, Calendar.SHORT, locale);
                break;
            case 'z':
                result.append(zone(full));
                return;
            case 'Z':
            case 'X':
                offset(letter, count, (value + calendar.get(Calendar.DST_OFFSET)) / 60000, result);
                return;
            default:
        }
        if (word != null) result.append(word);
        else number(value, count, Integer.MAX_VALUE, result);
    }

    private String zone(boolean full) {
        TimeZone zone = calendar.getTimeZone();
        boolean daylight = calendar.get(Calendar.DST_OFFSET) != 0;
        if (formatData.ownZones() == null) return zone.getDisplayName(daylight, full ? TimeZone.LONG : TimeZone.SHORT, formatData.locale);
        String[] row = row(formatData.ownZones(), zone.getID());
        return row == null ? zone.getID() : row[(daylight ? 3 : 1) + (full ? 0 : 1)];
    }

    private static String[] row(String[][] rows, String id) {
        for (String[] row : rows) if (id.equals(row[0])) return row;
        return null;
    }

    private static void offset(char letter, int count, int minutes, StringBuffer result) {
        if (letter == 'X' && minutes == 0) {
            result.append('Z');
            return;
        }
        result.append(minutes < 0 ? '-' : '+');
        minutes = Math.abs(minutes);
        two(minutes / 60, result);
        if (letter == 'X' && count == 1) return;
        if (letter == 'X' && count == 3) result.append(':');
        two(minutes % 60, result);
    }

    private static void two(int value, StringBuffer result) {
        result.append((char) ('0' + value / 10)).append((char) ('0' + value % 10));
    }

    private void number(int value, int least, int most, StringBuffer result) {
        if (zeroDigit == 0 && numberFormat instanceof DecimalFormat) zeroDigit = ((DecimalFormat) numberFormat).getDecimalFormatSymbols().getZeroDigit();
        if (least == 2 && most == 2 && value >= 1000 && value < 10000) value %= 100;
        // The number format is not asked for the usual numbers, whatever it would write.
        if (zeroDigit != 0 && (value >= 0 && value < 100 && least <= 2 || value >= 1000 && value < 10000 && least == 4)) {
            String text = Integer.toString(value);
            for (int i = text.length(); i < least; i++) result.append(zeroDigit);
            for (int i = 0; i < text.length(); i++) result.append((char) (zeroDigit + text.charAt(i) - '0'));
            return;
        }
        numberFormat.setMinimumIntegerDigits(least);
        numberFormat.setMaximumIntegerDigits(most);
        numberFormat.format((long) value, result, new FieldPosition(0));
    }

    /** What reading a text goes through. */
    private final class Reader {
        final String text;
        final FieldValues values = new FieldValues();
        /** After the last part, or where the text is wrong. */
        int at;
        /** Whether an offset goes on after the text. */
        boolean ended;
        /** Whether the year may be one of the last century or of this one. */
        boolean unclear;
        final char minus;

        Reader(String text, int at, char minus) {
            this.text = text;
            this.at = at;
            this.minus = minus;
        }

        /** With a `limit` the number ends there at the latest, and has to be able to. */
        Integer number(int limit, boolean minusAfter) {
            if (limit > text.length()) return null;
            ParsePosition pos = new ParsePosition(at);
            Number number = numberFormat.parse(limit < 0 ? text : text.substring(0, limit), pos);
            at = pos.index;
            if (number == null) return null;
            int value = number.intValue();
            if (minusAfter && value < 0 && (at < text.length() ? text.charAt(at) != minus : text.charAt(at - 1) == minus)) {
                value = -value;
                at--;
            }
            return value;
        }

        /** Without the letter case, at the place given. The longest one counts. */
        boolean word(int start, int field, String[] words) {
            int best = -1;
            for (int i = field == Calendar.DAY_OF_WEEK ? 1 : 0; i < words.length; i++) {
                if (words[i].length() > (best < 0 ? 0 : words[best].length()) && text.regionMatches(true, start, words[i], 0, words[i].length())) best = i;
            }
            if (best < 0) return false;
            values.set(field, best);
            return end(start + words[best].length());
        }

        boolean word(int start, int field, Map<String, Integer> words) {
            String best = null;
            if (words == null) return false;
            for (String word : words.keySet()) {
                if ((best == null || word.length() > best.length()) && text.regionMatches(true, start, word, 0, word.length())) best = word;
            }
            if (best == null) return false;
            values.set(field, words.get(best));
            return end(start + best.length());
        }

        private boolean end(int place) {
            if (place == 0) return false;
            at = place;
            return true;
        }

        boolean word(int start, int field) {
            if (ownWords) {
                switch (field) {
                    case Calendar.ERA: return word(start, field, formatData.getEras());
                    case Calendar.MONTH: return word(start, field, formatData.getMonths()) || word(start, field, formatData.getShortMonths());
                    case Calendar.DAY_OF_WEEK: return word(start, field, formatData.getWeekdays()) || word(start, field, formatData.getShortWeekdays());
                    default: return word(start, field, formatData.getAmPmStrings());
                }
            }
            if (field == Calendar.DAY_OF_WEEK) return word(start, field, calendar.getDisplayNames(field, Calendar.LONG, locale)) || word(start, field, calendar.getDisplayNames(field, Calendar.SHORT, locale));
            Map<String, Integer> words = calendar.getDisplayNames(field, Calendar.SHORT_FORMAT, locale);
            for (int style : new int[] {Calendar.SHORT_STANDALONE, Calendar.LONG_FORMAT, Calendar.LONG_STANDALONE}) {
                Map<String, Integer> more = calendar.getDisplayNames(field, style, locale);
                if (more != null) words.putAll(more);
            }
            return word(start, field, words);
        }

        private int sign() {
            char c = at < text.length() ? text.charAt(at) : '\0';
            return c == '+' ? 1 : c == '-' ? -1 : 0;
        }

        /** Two digits, or one if that may be. */
        private int two(boolean orOne) {
            int first = digit();
            if (first < 0) return -1;
            if (at < text.length() && text.charAt(at) >= '0' && text.charAt(at) <= '9') return first * 10 + digit();
            if (orOne && at < text.length()) return first;
            if (at < text.length()) at++;
            else ended = true;
            return -1;
        }

        /** Also goes over what is no digit. */
        private int digit() {
            if (at >= text.length()) {
                ended = true;
                return -1;
            }
            char c = text.charAt(at++);
            return c >= '0' && c <= '9' ? c - '0' : -1;
        }

        /** The hours, and the minutes if there are to be some. */
        private boolean offset(int sign, boolean minutes, boolean colon, boolean oneDigit) {
            int start = at;
            int hour = two(oneDigit);
            if (hour >= 0 && hour <= 23) {
                int minute = 0;
                if (minutes) {
                    if (colon && at < text.length() && text.charAt(at++) != ':') minute = -1;
                    else minute = two(false);
                }
                if (minute >= 0 && minute <= 59) {
                    values.set(Calendar.ZONE_OFFSET, (hour * 60 + minute) * 60000 * sign);
                    values.set(Calendar.DST_OFFSET, 0);
                    return true;
                }
            }
            // Java tells of the last character that it looked at.
            if (!ended) at = Math.max(at - 1, start);
            return false;
        }

        private boolean noOffset(int place) {
            values.set(Calendar.ZONE_OFFSET, 0);
            values.set(Calendar.DST_OFFSET, 0);
            at = place;
            return true;
        }

        boolean zone(int start) {
            int sign = sign();
            if (sign != 0) {
                at++;
                return offset(sign, true, false, false);
            }
            if (text.regionMatches(true, start, "GMT", 0, 3) && (text.charAt(at) == 'G' || text.charAt(at) == 'g')) {
                at = start + 3;
                sign = sign();
                if (sign == 0) return noOffset(at);
                at++;
                return offset(sign, true, true, true);
            }
            return zoneName(at);
        }

        private int matches(int start, String[] row) {
            for (int i = 1; i <= 4; i++) if (!row[i].isEmpty() && text.regionMatches(true, start, row[i], 0, row[i].length())) return i;
            return -1;
        }

        /** Those of this zone first, then those of the one of the computer, and then all. */
        private boolean zoneName(int start) {
            TimeZone current = getTimeZone();
            String[][] rows = formatData.ownZones() == null ? Texts.zones(formatData.locale) : formatData.ownZones();
            String[] row = row(rows, current.getID());
            if (row == null || matches(start, row) < 0) row = row(rows, TimeZone.getDefault().getID());
            for (int i = 0; (row == null || matches(start, row) < 0) && i < rows.length; i++) row = rows[i];
            int index = row == null ? -1 : matches(start, row);
            if (index < 0) return false;
            TimeZone zone = TimeZone.getTimeZone(row[0]);
            if (!zone.equals(current)) setTimeZone(zone);
            // If summer has the same name, the calendar knows which it is.
            boolean same = index <= 2 && row[index].equalsIgnoreCase(row[index + 2]);
            int savings = index >= 3 ? zone.getDSTSavings() : 0;
            if (!same && (index < 3 || savings != 0)) {
                values.clear(Calendar.ZONE_OFFSET);
                values.set(Calendar.DST_OFFSET, savings);
            }
            at = start + row[index].length();
            return true;
        }

        boolean read(char letter, int count, boolean exact, boolean minusAfter) {
            int start = at;
            if (letter == 'Y' && !calendar.isWeekDateSupported()) letter = 'y';
            int field = FIELDS[DateFormatSymbols.PATTERN_CHARS.indexOf(letter)];
            while (at < text.length() && (text.charAt(at) == ' ' || text.charAt(at) == '\t')) at++;
            if (at >= text.length()) {
                at = start;
                return false;
            }
            int first = at;
            switch (letter) {
                case 'G':
                case 'E':
                case 'a': return word(start, field);
                case 'z':
                case 'Z': return zone(start);
                case 'X':
                    if (text.charAt(at) == 'Z') return noOffset(at + 1);
                    int sign = sign();
                    at++;
                    return sign != 0 && offset(sign, count != 1, count == 3, false);
                case 'M':
                case 'L':
                    if (count > 2) return word(start, field);
                    break;
                default:
            }
            Integer number = number(exact ? start + count : -1, minusAfter);
            if (number == null) return false;
            int value = number;
            switch (letter) {
                case 'y':
                case 'Y':
                    if (count <= 2 && at - first == 2 && Character.isDigit(text.charAt(first)) && Character.isDigit(text.charAt(first + 1)) && calendar instanceof GregorianCalendar) {
                        int two = defaultCenturyStartYear % 100;
                        unclear = value == two;
                        value += defaultCenturyStartYear / 100 * 100 + (value < two ? 100 : 0);
                    }
                    break;
                case 'M':
                case 'L':
                    value--;
                    break;
                case 'k':
                    if (!isLenient() && (value < 1 || value > 24)) return false;
                    if (value == calendar.getMaximum(field) + 1) value = 0;
                    break;
                case 'h':
                    if (!isLenient() && (value < 1 || value > 12)) return false;
                    if (value == calendar.getLeastMaximum(field) + 1) value = 0;
                    break;
                default:
            }
            values.set(field, value);
            return true;
        }
    }

    /** The minus sign of a number format that writes it after the number, or 0. */
    private char minusAfter() {
        if (!(numberFormat instanceof DecimalFormat) || numberFormat.equals(firstNumberFormat)) return 0;
        DecimalFormat format = (DecimalFormat) numberFormat;
        String all = format.toPattern();
        int separator = all.indexOf(';');
        int minus = separator < 0 ? -1 : all.indexOf('-', separator);
        return minus > all.lastIndexOf('0') && minus > all.lastIndexOf('#') ? format.getDecimalFormatSymbols().getMinusSign() : 0;
    }

    public Date parse(String text, ParsePosition pos) {
        int length = text.length();
        char minus = minusAfter();
        Reader reader = new Reader(text, pos.index, minus);
        for (int i = 0; i < items.length; i++) {
            Item item = items[i];
            if (item.text == null) {
                Item next = i + 1 < items.length ? items[i + 1] : null;
                boolean minusAfter = minus != 0 && next != null && next.text != null && next.text.charAt(0) == minus;
                if (reader.read(item.letter, item.count, next != null && next.isNumber(), minusAfter)) continue;
                pos.errorIndex = reader.at;
                return null;
            }
            for (int k = 0; k < item.text.length(); k++, reader.at++) {
                if (reader.at < length && text.charAt(reader.at) == item.text.charAt(k)) continue;
                pos.errorIndex = reader.at;
                return null;
            }
        }
        Date date;
        try {
            date = reader.values.put(calendar).getTime();
            if (reader.unclear && date.before(defaultCenturyStart)) {
                reader.values.addYears(100);
                date = reader.values.put(calendar).getTime();
            }
        } catch (IllegalArgumentException e) {
            pos.errorIndex = reader.at;
            return null;
        }
        pos.index = reader.at;
        return date;
    }

    public String toPattern() {
        return pattern;
    }

    public String toLocalizedPattern() {
        return translate(pattern, DateFormatSymbols.PATTERN_CHARS, formatData.getLocalPatternChars());
    }

    public void applyPattern(String pattern) {
        items = compile(pattern);
        this.pattern = pattern;
    }

    public void applyLocalizedPattern(String pattern) {
        applyPattern(translate(pattern, formatData.getLocalPatternChars(), DateFormatSymbols.PATTERN_CHARS));
    }

    private static String translate(String pattern, String from, String to) {
        StringBuilder result = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < pattern.length(); i++) {
            char c = pattern.charAt(i);
            if (c == '\'') {
                quoted = !quoted;
            } else if (!quoted && (c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z')) {
                int index = from.indexOf(c);
                if (index < 0) throw new IllegalArgumentException("Illegal pattern  character '" + c + "'");
                // The local letters may be fewer.
                if (index < to.length()) c = to.charAt(index);
            }
            result.append(c);
        }
        if (quoted) throw new IllegalArgumentException("Unfinished quote in pattern");
        return result.toString();
    }

    public DateFormatSymbols getDateFormatSymbols() {
        return (DateFormatSymbols) formatData.clone();
    }

    public void setDateFormatSymbols(DateFormatSymbols newFormatSymbols) {
        formatData = (DateFormatSymbols) newFormatSymbols.clone();
        ownWords = true;
    }

    public Object clone() {
        SimpleDateFormat other = (SimpleDateFormat) super.clone();
        other.formatData = (DateFormatSymbols) formatData.clone();
        return other;
    }

    public int hashCode() {
        return pattern.hashCode();
    }

    public boolean equals(Object obj) {
        if (!super.equals(obj)) return false;
        SimpleDateFormat other = (SimpleDateFormat) obj;
        return Objects.equals(pattern, other.pattern) && formatData.equals(other.formatData);
    }
}
