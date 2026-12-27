package java.text;

import java.io.InvalidObjectException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import sun.util.resources.Texts;

public class MessageFormat extends Format {
    private static final long serialVersionUID = 6479157306784022952L;

    /** The styles of `DateFormat` by their numbers there, with that of no style in the place of the medium one. */
    private static final String[] STYLES = {"full", "long", "", "short"};

    public static class Field extends Format.Field {
        private static final long serialVersionUID = 7899943957617360810L;

        public static final Field ARGUMENT = new Field("message argument field");

        protected Field(String name) {
            super(name);
        }

        protected Object readResolve() throws InvalidObjectException {
            if (getClass() != Field.class) throw new InvalidObjectException("subclass didn't correctly implement readResolve");
            return ARGUMENT;
        }
    }

    private Locale locale;
    /** The text before each argument, and that after the last one. */
    private String[] texts = {""};
    private int[] arguments = {};
    private Format[] formats = {};

    public MessageFormat(String pattern) {
        this(pattern, Locale.getDefault(Locale.Category.FORMAT));
    }

    public MessageFormat(String pattern, Locale locale) {
        this.locale = locale;
        applyPattern(pattern);
    }

    public void setLocale(Locale locale) {
        this.locale = locale;
    }

    public Locale getLocale() {
        return locale;
    }

    public void applyPattern(String pattern) {
        ArrayList<String> texts = new ArrayList<>();
        ArrayList<Integer> arguments = new ArrayList<>();
        ArrayList<Format> formats = new ArrayList<>();
        // The text outside, and the number, the type and the style of an argument.
        StringBuilder[] parts = {new StringBuilder(), new StringBuilder(), new StringBuilder(), new StringBuilder()};
        int part = 0;
        int depth = 0;
        boolean quoted = false;
        for (int i = 0; i < pattern.length(); i++) {
            char c = pattern.charAt(i);
            if (part == 0) {
                if (c == '\'') {
                    if (i + 1 < pattern.length() && pattern.charAt(i + 1) == '\'') {
                        parts[0].append(c);
                        i++;
                    } else {
                        quoted = !quoted;
                    }
                } else if (c == '{' && !quoted) {
                    part = 1;
                } else {
                    parts[0].append(c);
                }
                continue;
            }
            if (c == '\'') {
                quoted = !quoted;
            } else if (!quoted) {
                if (c == ' ' && part == 2 && parts[2].length() == 0) continue;
                if (c == ',' && part < 3) {
                    part++;
                    continue;
                }
                if (c == '{') depth++;
                if (c == '}' && depth-- == 0) {
                    depth = 0;
                    part = 0;
                    arguments.add(number(parts[1].toString()));
                    formats.add(format(parts[2].toString(), parts[3].toString()));
                    texts.add(parts[0].toString());
                    for (StringBuilder one : parts) one.setLength(0);
                    continue;
                }
            }
            parts[part].append(c);
        }
        if (part != 0 && depth == 0) throw new IllegalArgumentException("Unmatched braces in the pattern.");
        texts.add(parts[0].toString());
        this.texts = texts.toArray(new String[0]);
        this.formats = formats.toArray(new Format[0]);
        this.arguments = new int[arguments.size()];
        for (int i = 0; i < this.arguments.length; i++) this.arguments[i] = arguments.get(i);
    }

    private static int number(String text) {
        int number;
        try {
            number = Integer.parseInt(text);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("can't parse argument number: " + text, e);
        }
        if (number < 0) throw new IllegalArgumentException("negative argument number: " + number);
        return number;
    }

    private Format format(String type, String style) {
        String word = style.trim().toLowerCase(Locale.ROOT);
        switch (type.trim().toLowerCase(Locale.ROOT)) {
            case "": return null;
            case "number":
                switch (word) {
                    case "": return NumberFormat.getInstance(locale);
                    case "currency": return NumberFormat.getCurrencyInstance(locale);
                    case "percent": return NumberFormat.getPercentInstance(locale);
                    case "integer": return NumberFormat.getIntegerInstance(locale);
                    default: return new DecimalFormat(style, DecimalFormatSymbols.getInstance(locale));
                }
            case "date":
            case "time":
                boolean date = type.trim().equalsIgnoreCase("date");
                int number = word.equals("medium") ? DateFormat.MEDIUM : Arrays.asList(STYLES).indexOf(word);
                if (number < 0) return new SimpleDateFormat(style, locale);
                return date ? DateFormat.getDateInstance(number, locale) : DateFormat.getTimeInstance(number, locale);
            case "choice":
                try {
                    return new ChoiceFormat(style);
                } catch (Exception e) {
                    throw new IllegalArgumentException("Choice Pattern incorrect: " + style, e);
                }
            default: throw new IllegalArgumentException("unknown format type: " + type);
        }
    }

    public String toPattern() {
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < arguments.length; i++) {
            quote(texts[i], result);
            result.append('{').append(arguments[i]).append(name(formats[i])).append('}');
        }
        quote(texts[arguments.length], result);
        return result.toString();
    }

    private static void quote(String text, StringBuilder result) {
        boolean quoted = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\'') {
                result.append("''");
                continue;
            }
            if (quoted != (c == '{')) {
                quoted = !quoted;
                result.append('\'');
            }
            result.append(c);
        }
        if (quoted) result.append('\'');
    }

    private String name(Format format) {
        if (format instanceof ChoiceFormat) return ",choice," + ((ChoiceFormat) format).toPattern();
        if (format instanceof NumberFormat) {
            if (format.equals(NumberFormat.getInstance(locale))) return ",number";
            if (format.equals(NumberFormat.getCurrencyInstance(locale))) return ",number,currency";
            if (format.equals(NumberFormat.getPercentInstance(locale))) return ",number,percent";
            if (format.equals(NumberFormat.getIntegerInstance(locale))) return ",number,integer";
            if (format instanceof DecimalFormat) return ",number," + ((DecimalFormat) format).toPattern();
        }
        if (format instanceof DateFormat) {
            for (int style : new int[] {DateFormat.DEFAULT, DateFormat.SHORT, DateFormat.LONG, DateFormat.FULL}) {
                String end = STYLES[style].isEmpty() ? "" : "," + STYLES[style];
                if (format.equals(DateFormat.getDateInstance(style, locale))) return ",date" + end;
                if (format.equals(DateFormat.getTimeInstance(style, locale))) return ",time" + end;
            }
            if (format instanceof SimpleDateFormat) return ",date," + ((SimpleDateFormat) format).toPattern();
        }
        return "";
    }

    public void setFormatsByArgumentIndex(Format[] newFormats) {
        for (int i = 0; i < formats.length; i++) if (arguments[i] < newFormats.length) formats[i] = newFormats[arguments[i]];
    }

    public void setFormats(Format[] newFormats) {
        System.arraycopy(newFormats, 0, formats, 0, Math.min(newFormats.length, formats.length));
    }

    public void setFormatByArgumentIndex(int argumentIndex, Format newFormat) {
        for (int i = 0; i < formats.length; i++) if (arguments[i] == argumentIndex) formats[i] = newFormat;
    }

    public void setFormat(int formatElementIndex, Format newFormat) {
        if (formatElementIndex >= formats.length) throw new ArrayIndexOutOfBoundsException(formatElementIndex);
        formats[formatElementIndex] = newFormat;
    }

    public Format[] getFormatsByArgumentIndex() {
        Format[] result = new Format[highest() + 1];
        for (int i = 0; i < formats.length; i++) result[arguments[i]] = formats[i];
        return result;
    }

    private int highest() {
        int highest = -1;
        for (int argument : arguments) highest = Math.max(highest, argument);
        return highest;
    }

    public Format[] getFormats() {
        return Arrays.copyOf(formats, formats.length);
    }

    public final StringBuffer format(Object[] arguments, StringBuffer result, FieldPosition pos) {
        return format(arguments, result, pos, null);
    }

    public static String format(String pattern, Object... arguments) {
        return new MessageFormat(pattern).format(arguments);
    }

    public final StringBuffer format(Object arguments, StringBuffer result, FieldPosition pos) {
        return format((Object[]) arguments, result, pos, null);
    }

    public AttributedCharacterIterator formatToCharacterIterator(Object arguments) {
        if (arguments == null) throw new NullPointerException("formatToCharacterIterator must be passed non-null object");
        Fields.All all = new Fields.All();
        return all.over(format((Object[]) arguments, new StringBuffer(), null, all).toString());
    }

    private StringBuffer format(Object[] given, StringBuffer result, FieldPosition pos, Fields.All fields) {
        boolean first = pos != null && Field.ARGUMENT.equals(pos.getFieldAttribute());
        for (int i = 0; i < arguments.length; i++) {
            result.append(texts[i]);
            int argument = arguments[i];
            if (given == null || argument >= given.length) {
                result.append('{').append(argument).append('}');
                continue;
            }
            int start = result.length();
            append(formats[i], given[argument], given, result, fields);
            if (fields != null) fields.add(-1, Field.ARGUMENT, argument, start, result.length());
            if (first && start != result.length()) {
                pos.setBeginIndex(start);
                pos.setEndIndex(result.length());
                first = false;
            }
        }
        return result.append(texts[arguments.length]);
    }

    private void append(Format format, Object value, Object[] given, StringBuffer result, Fields.All fields) {
        if (value == null) {
            result.append("null");
            return;
        }
        if (format instanceof ChoiceFormat) {
            String text = format.format(value);
            if (text.indexOf('{') < 0) {
                result.append(text);
                return;
            }
            format = new MessageFormat(text, locale);
            value = given;
        } else if (format == null) {
            if (value instanceof Number) {
                format = NumberFormat.getInstance(locale);
            } else if (value instanceof Date) {
                format = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, locale);
            } else {
                String text = value.toString();
                result.append(text == null ? "null" : text);
                return;
            }
        }
        if (fields == null) {
            result.append(format.format(value));
            return;
        }
        AttributedCharacterIterator text = format.formatToCharacterIterator(value);
        int at = result.length() - text.getBeginIndex();
        for (char c = text.first(); text.getIndex() < text.getEndIndex(); c = text.next()) {
            if (text.getIndex() == text.getRunStart()) {
                Map<AttributedCharacterIterator.Attribute, Object> all = text.getAttributes();
                for (AttributedCharacterIterator.Attribute one : all.keySet()) fields.add(one, all.get(one), at + text.getIndex(), at + text.getRunLimit());
            }
            result.append(c);
        }
    }

    public Object[] parse(String source, ParsePosition pos) {
        if (source == null) return new Object[0];
        Object[] result = new Object[highest() + 1];
        int at = pos.index;
        ParsePosition place = new ParsePosition(0);
        for (int i = 0; i <= arguments.length; i++) {
            String text = texts[i];
            if (!text.isEmpty() && !source.regionMatches(at, text, 0, text.length())) return stop(pos, at);
            at += text.length();
            if (i == arguments.length) break;
            if (formats[i] != null) {
                place.index = at;
                result[arguments[i]] = formats[i].parseObject(source, place);
                if (place.index == at) return stop(pos, at);
                at = place.index;
                continue;
            }
            // To the first place that has the text after the argument, or to the end.
            int end = texts[i + 1].isEmpty() ? source.length() : source.indexOf(texts[i + 1], at);
            if (end < 0) return stop(pos, at);
            String value = source.substring(at, end);
            if (!value.equals("{" + arguments[i] + "}")) result[arguments[i]] = value;
            at = end;
        }
        pos.index = at;
        return result;
    }

    private static Object[] stop(ParsePosition pos, int at) {
        pos.errorIndex = at;
        return null;
    }

    public Object[] parse(String source) throws ParseException {
        ParsePosition pos = new ParsePosition(0);
        Object[] result = parse(source, pos);
        if (pos.index == 0) throw new ParseException("MessageFormat parse error!", pos.errorIndex);
        return result;
    }

    public Object parseObject(String source, ParsePosition pos) {
        return parse(source, pos);
    }

    public Object clone() {
        MessageFormat other = (MessageFormat) super.clone();
        other.formats = formats.clone();
        for (int i = 0; i < formats.length; i++) if (formats[i] != null) other.formats[i] = (Format) formats[i].clone();
        return other;
    }

    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;
        MessageFormat other = (MessageFormat) obj;
        return Objects.equals(locale, other.locale) && Arrays.equals(texts, other.texts) && Arrays.equals(arguments, other.arguments) && Arrays.equals(formats, other.formats);
    }

    public int hashCode() {
        return String.join("", texts).hashCode();
    }
}
