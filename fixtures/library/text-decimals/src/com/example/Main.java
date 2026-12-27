package com.example;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.text.AttributedCharacterIterator;
import java.text.CharacterIterator;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.FieldPosition;
import java.text.Format;
import java.text.ParsePosition;
import java.util.Currency;
import java.util.Locale;
import java.util.Random;
import java.util.TreeSet;

/** Random patterns and numbers for DecimalFormat, there and back. */
public class Main {
    static String u(Object o) {
        String s = String.valueOf(o);
        StringBuilder b = new StringBuilder();
        for (char c : s.toCharArray()) if (c < 32 || c > 126) b.append("\\u").append(Integer.toHexString(c));
        else b.append(c);
        return b.toString();
    }

    static StringBuilder b = new StringBuilder();
    static void p(Object...a) {
        b.setLength(0);
        for (Object o : a) b.append(u(o)).append('|');
        System.out.println(b);
    }

    static final String[] PIECE = {"#", "0", "#", "0", ",", ".", "E0", "E00", "%", "\u2030", "\u00a4", "\u00a4\u00a4", "'", "'#'", "a", "-", ";", "''", " ", "#,##0", "0.00",
            "#.##", "x'y'", "##0.##E0", "+"};
    static final String[] GOOD = {"0", "#", "#.#", "0.0", "#,##0.00", "#,##0.###", "00.00", "0.###E0", "##0.##E0", "00.###E0", "###E0", "0E0", "#0.0#E00", "#%", "0.0%",
            "0.0\u2030", "\u00a4#,##0.00;(\u00a4#,##0.00)", "\u00a4\u00a4 0.00", "0;neg0", "0.00;-0.00", "0.00;0.00-", "#,####.##", "#,##,##0.0", "'#'0", "a''b0c", "",
            "000000", "#.", "0.", ".0", ".#", "#,##0.", "0.0000000000", "#.####################", "'-'0;-0-", "-0", "0-", "00000.#E000", "#.##E0", "0,0", "#,#"};
    static double num(Random r) {
        switch (r.nextInt(9)) {
            case 0:
                return r.nextInt(2000) - 1000;
            case 1:
                return r.nextGaussian();
            case 2:
                return (r.nextInt(2000) - 1000) / 8.0;
            case 3:
                return (r.nextInt(200000) - 100000) / 1000.0;
            case 4:
                return Double.longBitsToDouble(r.nextLong());
            case 5:
                return r.nextGaussian() * Math.pow(10, r.nextInt(30) - 15);
            case 6:
                return new double[] {0, -0.0, Double.NaN, 1 / 0.0, -1 / 0.0, Double.MIN_VALUE, Double.MAX_VALUE, 0.5, 1.5, 2.5, -0.5, 0.05, 0.005, 999.9999, 0.95, 0.995, 99.5,
                        1e15, 1e16, 1e17, 9.999e22}[r.nextInt(21)];
            case 7:
                return (float) r.nextGaussian();
            default:
                return r.nextLong() / (double)(1L << r.nextInt(60));
        }
    }

    static Number any(Random r) {
        switch (r.nextInt(6)) {
            case 0:
                return r.nextLong() >> r.nextInt(63);
            case 1:
                return new BigInteger(r.nextInt(120), r).negate();
            case 2:
                return new BigDecimal(new BigInteger(r.nextInt(90), r), r.nextInt(40) - 15);
            case 3:
                return new long[] {0, Long.MIN_VALUE, Long.MAX_VALUE, 1, -1, 10, 100}[r.nextInt(7)];
            default:
                return num(r);
        }
    }

    static void fields(Format f, Object n) {
        AttributedCharacterIterator it = f.formatToCharacterIterator(n);
        StringBuilder s = new StringBuilder();
        for (char c = it.first(); c != CharacterIterator.DONE; c = it.setIndex(it.getRunLimit())) {
            TreeSet<String> k = new TreeSet<>();
            for (Object o : it.getAttributes().keySet()) k.add(o.toString().replace("java.text.NumberFormat$Field", ""));
            s.append(it.getIndex()).append(k);
        }
        p(s);
    }

    static void all(DecimalFormat d, Random r) {
        p(d.getMaximumFractionDigits() > 400 ? "long" : d.toPattern(), d.getMaximumIntegerDigits(), d.getMinimumIntegerDigits(), d.getMaximumFractionDigits(),
                d.getMinimumFractionDigits(), d.getMultiplier(), d.getGroupingSize(), d.isGroupingUsed(), d.isDecimalSeparatorAlwaysShown(), d.getPositivePrefix(),
                d.getPositiveSuffix(), d.getNegativePrefix(), d.getNegativeSuffix(), d.hashCode());
        for (int i = 0; i < 12; i++) {
            Number n = any(r);
            Object o;
            try {
                o = d.format(n);
            } catch (Exception e) {
                o = e;
            }
            p(n, o);
            if (i % 4 == 0 && !(o instanceof Exception)) {
                fields(d, n);
                for (int f = 0; f < 2; f++) {
                    FieldPosition q = new FieldPosition(f);
                    d.format(n, new StringBuffer("ab"), q);
                    p(q.getBeginIndex(), q.getEndIndex());
                }
            }
            if (o instanceof String) {
                parse(d, (String) o);
                String t = (String) o;
                if (t.length() > 0) {
                    int k = r.nextInt(t.length());
                    parse(d, t.substring(0, k) + new String[] {"", ",", ".", "E", "E5", "E-3", "-", " ", "0", "7", "\u0663", "E+1", "%"}[r.nextInt(13)]
                            + t.substring(r.nextBoolean() ? k : k + 1));
                }
            }
        }
    }

    static void parse(DecimalFormat d, String t) {
        ParsePosition q = new ParsePosition(0);
        Object v;
        try {
            v = d.parse(t, q);
        } catch (Exception e) {
            v = e;
        }
        p(" parse", t, v == null ? null : v.getClass().getSimpleName(), v, q.getIndex(), q.getErrorIndex());
    }

    public static void main(String[] x) {
        for (int s = 0; s < 200; s++) {
            Random r = new Random(s);
            String pat;
            if (s % 3 != 0) pat = GOOD[r.nextInt(GOOD.length)];
            else {
                StringBuilder c = new StringBuilder();
                for (int i = r.nextInt(7) + 1; i > 0; i--) c.append(PIECE[r.nextInt(PIECE.length)]);
                pat = c.toString();
            }
            DecimalFormat d;
            p("==", s, pat);
            try {
                d = new DecimalFormat(pat, DecimalFormatSymbols.getInstance(new Locale[] {Locale.ROOT, Locale.US, Locale.UK}[r.nextInt(3)]));
            } catch (Exception e) {
                p(e);
                continue;
            }
            if (r.nextInt(3) == 0) {
                d.setRoundingMode(RoundingMode.values()[r.nextInt(8)]);
                p(d.getRoundingMode());
            }
            if (r.nextInt(8) == 0) d.setMultiplier(new int[] {0, 1, -1, 7, -100, 1000000007}[r.nextInt(6)]);
            if (r.nextInt(8) == 0) d.setMaximumIntegerDigits(r.nextInt(8));
            if (r.nextInt(8) == 0) d.setMinimumIntegerDigits(r.nextInt(8));
            if (r.nextInt(8) == 0) d.setMaximumFractionDigits(r.nextInt(8));
            if (r.nextInt(8) == 0) d.setMinimumFractionDigits(r.nextInt(8));
            if (r.nextInt(8) == 0) d.setParseBigDecimal(true);
            if (r.nextInt(8) == 0) d.setParseIntegerOnly(true);
            if (r.nextInt(10) == 0) d.setGroupingSize(r.nextInt(5));
            if (r.nextInt(10) == 0) d.setGroupingUsed(r.nextBoolean());
            if (r.nextInt(10) == 0) d.setDecimalSeparatorAlwaysShown(true);
            if (r.nextInt(12) == 0) {
                d.setNegativePrefix(new String[] {"-", "", "(", "a'%"}[r.nextInt(4)]);
                p("np");
            }
            if (r.nextInt(12) == 0) d.setPositivePrefix(new String[] {"+", "", "x#"}[r.nextInt(3)]);
            if (r.nextInt(12) == 0) d.setNegativeSuffix(")");
            if (r.nextInt(12) == 0) d.setPositiveSuffix("%");
            if (r.nextInt(8) == 0) {
                DecimalFormatSymbols y = d.getDecimalFormatSymbols();
                if (r.nextBoolean()) y.setZeroDigit('\u0660');
                if (r.nextBoolean()) y.setDecimalSeparator(',');
                if (r.nextBoolean()) y.setGroupingSeparator('.');
                if (r.nextBoolean()) y.setMinusSign('~');
                if (r.nextBoolean()) y.setExponentSeparator("x10^");
                if (r.nextBoolean()) y.setPercent('p');
                if (r.nextBoolean()) y.setDigit('@');
                if (r.nextBoolean()) y.setPatternSeparator('/');
                if (r.nextBoolean()) y.setMonetaryDecimalSeparator(':');
                d.setDecimalFormatSymbols(y);
                if (d.getMaximumFractionDigits() < 400) {
                    String l = d.toLocalizedPattern();
                    p("loc", l);
                    try {
                        DecimalFormat e = (DecimalFormat) d.clone();
                        e.applyLocalizedPattern(l);
                        p("again", e.toPattern());
                    } catch (Exception e) {
                        p(e);
                    }
                }
            }
            if (r.nextInt(12) == 0) d.setCurrency(Currency.getInstance(new String[] {"JPY", "EUR", "XXX"}[r.nextInt(3)]));
            all(d, r);
        }
    }
}
