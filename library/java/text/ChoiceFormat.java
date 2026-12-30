package java.text;

import java.util.ArrayList;
import java.util.Arrays;

public class ChoiceFormat extends NumberFormat {
    private static final long serialVersionUID = 1795184449645032964L;

    private double[] choiceLimits;
    private String[] choiceFormats;

    public ChoiceFormat(String newPattern) {
        applyPattern(newPattern);
    }

    public ChoiceFormat(double[] limits, String[] formats) {
        setChoices(limits, formats);
    }

    public void applyPattern(String newPattern) {
        ArrayList<Double> limits = new ArrayList<>();
        ArrayList<String> formats = new ArrayList<>();
        StringBuilder number = new StringBuilder();
        StringBuilder text = new StringBuilder();
        boolean inText = false;
        boolean quoted = false;
        double limit = 0;
        double before = Double.NaN;
        for (int i = 0; i < newPattern.length(); i++) {
            char c = newPattern.charAt(i);
            StringBuilder part = inText ? text : number;
            if (c == '\'') {
                if (i + 1 < newPattern.length() && newPattern.charAt(i + 1) == c) {
                    part.append(c);
                    i++;
                } else {
                    quoted = !quoted;
                }
            } else if (quoted) {
                part.append(c);
            } else if (c == '<' || c == '#' || c == '\u2264') {
                if (number.length() == 0) throw new IllegalArgumentException("Each interval must contain a number before a format");
                String value = number.toString();
                limit = value.equals("\u221e") ? Double.POSITIVE_INFINITY : value.equals("-\u221e") ? Double.NEGATIVE_INFINITY : Double.parseDouble(value);
                if (c == '<' && !Double.isInfinite(limit)) limit = nextDouble(limit);
                if (limit <= before) throw new IllegalArgumentException("Incorrect order of intervals, must be in ascending order");
                number.setLength(0);
                inText = true;
            } else if (c == '|') {
                limits.add(limit);
                formats.add(text.toString());
                before = limit;
                text.setLength(0);
                inText = false;
            } else {
                part.append(c);
            }
        }
        if (inText) {
            limits.add(limit);
            formats.add(text.toString());
        }
        choiceLimits = new double[limits.size()];
        for (int i = 0; i < choiceLimits.length; i++) choiceLimits[i] = limits.get(i);
        choiceFormats = formats.toArray(new String[0]);
    }

    public String toPattern() {
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < choiceLimits.length; i++) {
            if (i != 0) result.append('|');
            // Of the limit and the number below it, the one that is nearer to a whole number.
            double limit = choiceLimits[i];
            double less = previousDouble(limit);
            if (Math.abs(Math.IEEEremainder(limit, 1)) < Math.abs(Math.IEEEremainder(less, 1))) {
                result.append(limit).append('#');
            } else {
                if (Double.isInfinite(limit)) result.append(limit > 0 ? "\u221e" : "-\u221e");
                else result.append(less);
                result.append('<');
            }
            String text = choiceFormats[i];
            boolean quote = text.indexOf('<') >= 0 || text.indexOf('#') >= 0 || text.indexOf('\u2264') >= 0 || text.indexOf('|') >= 0;
            if (quote) result.append('\'');
            result.append(text.replace("'", "''"));
            if (quote) result.append('\'');
        }
        return result.toString();
    }

    public void setChoices(double[] limits, String[] formats) {
        if (limits.length != formats.length) throw new IllegalArgumentException("Input arrays must be of the same length.");
        choiceLimits = Arrays.copyOf(limits, limits.length);
        choiceFormats = Arrays.copyOf(formats, formats.length);
    }

    public double[] getLimits() {
        return Arrays.copyOf(choiceLimits, choiceLimits.length);
    }

    public Object[] getFormats() {
        return Arrays.copyOf(choiceFormats, choiceFormats.length);
    }

    public StringBuffer format(long number, StringBuffer toAppendTo, FieldPosition status) {
        return format((double) number, toAppendTo, status);
    }

    public StringBuffer format(double number, StringBuffer toAppendTo, FieldPosition status) {
        int i = 0;
        while (i < choiceLimits.length && number >= choiceLimits[i]) i++;
        return toAppendTo.append(choiceFormats[Math.max(i - 1, 0)]);
    }

    public Number parse(String text, ParsePosition status) {
        int start = status.index;
        int furthest = start;
        double best = Double.NaN;
        for (int i = 0; i < choiceFormats.length; i++) {
            String format = choiceFormats[i];
            if (!text.regionMatches(start, format, 0, format.length()) || start + format.length() <= furthest) continue;
            furthest = start + format.length();
            best = choiceLimits[i];
        }
        status.index = furthest;
        if (furthest == start) status.errorIndex = furthest;
        return best;
    }

    public static final double nextDouble(double d) {
        return Math.nextUp(d);
    }

    public static final double previousDouble(double d) {
        return Math.nextDown(d);
    }

    public static double nextDouble(double d, boolean positive) {
        return positive ? Math.nextUp(d) : Math.nextDown(d);
    }

    public Object clone() {
        ChoiceFormat other = (ChoiceFormat) super.clone();
        other.choiceLimits = choiceLimits.clone();
        other.choiceFormats = choiceFormats.clone();
        return other;
    }

    public int hashCode() {
        int result = choiceLimits.length;
        return choiceFormats.length == 0 ? result : result ^ choiceFormats[choiceFormats.length - 1].hashCode();
    }

    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;
        ChoiceFormat other = (ChoiceFormat) obj;
        return Arrays.equals(choiceLimits, other.choiceLimits) && Arrays.equals(choiceFormats, other.choiceFormats);
    }
}
