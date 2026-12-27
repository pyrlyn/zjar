package com.example;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.FieldPosition;
import java.text.NumberFormat;
import java.text.ParseException;
import java.text.ParsePosition;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Currency;
import java.util.List;
import java.util.Locale;

/** Number formats of the locales, currencies, symbols, and what they refuse. */
public class Main {
    interface T {
        Object a() throws Exception;
    }

    static void t(String n, T t) {
        Object o;
        try {
            o = t.a();
        } catch (Exception e) {
            o = e + (e instanceof ParseException ? " " + ((ParseException) e).getErrorOffset() : "");
        }
        System.out.println(n + ": " + o);
    }

    static void nf(String n, NumberFormat f) {
        System.out.println(n + " " + ((DecimalFormat) f).toPattern() + " " + f.format(-1234567.891) + " " + f.format(12345678901L) + " " + f.getMaximumFractionDigits()
                + f.getMinimumFractionDigits() + f.getMaximumIntegerDigits() + f.getMinimumIntegerDigits() + f.getRoundingMode() + f.isParseIntegerOnly() + f.isGroupingUsed()
                + f.hashCode() + f.getCurrency() + f.equals(f.clone()) + f.equals(null));
    }

    static class Mine extends NumberFormat {
        public StringBuffer format(double d, StringBuffer b, FieldPosition p) {
            return b.append("d" + d);
        }
        public StringBuffer format(long d, StringBuffer b, FieldPosition p) {
            return b.append("l" + d);
        }
        public Number parse(String s, ParsePosition p) {
            p.setIndex(s.length() / 2);
            return s.length();
        }
    }

    public static void main(String[] args) {
        Locale[] L = {Locale.ROOT, Locale.ENGLISH, Locale.US, Locale.UK};
        for (Locale l : L) {
            nf(l + " i", NumberFormat.getInstance(l));
            nf("n", NumberFormat.getNumberInstance(l));
            nf("int", NumberFormat.getIntegerInstance(l));
            nf("p", NumberFormat.getPercentInstance(l));
            nf("c", NumberFormat.getCurrencyInstance(l));
            DecimalFormatSymbols s = DecimalFormatSymbols.getInstance(l);
            System.out.println(s.getCurrency() + s.getCurrencySymbol() + s.getInternationalCurrencySymbol() + s.getInfinity() + s.getNaN() + s.getExponentSeparator()
                    + s.getZeroDigit() + s.getDigit() + s.getMinusSign() + s.getPerMill() + s.getPercent() + s.getPatternSeparator() + s.getMonetaryDecimalSeparator()
                    + s.getMonetaryGroupingSeparator() + s.equals(new DecimalFormatSymbols(l)) + s.equals(s.clone()));
            for (String c : new String[] {"USD", "EUR", "GBP", "JPY", "XXX", "BHD", "CLF", "UAH", "XAU", "CHF", "CAD"}) {
                Currency k = Currency.getInstance(c);
                System.out.print(k.getSymbol(l) + "|" + k.getDisplayName(l) + "|" + k.getDefaultFractionDigits() + k.getNumericCode() + k.getNumericCodeAsString()
                        + k.getSymbol() + k + "; ");
                s.setCurrency(k);
                System.out.print(s.getCurrencySymbol() + s.getInternationalCurrencySymbol());
                s.setInternationalCurrencySymbol(c.toLowerCase());
                System.out.print(s.getCurrency() + s.getCurrencySymbol());
                s.setCurrencySymbol("q");
                System.out.println(s.getCurrency() + s.getInternationalCurrencySymbol());
                NumberFormat f = NumberFormat.getCurrencyInstance(l);
                f.setCurrency(k);
                System.out.println(f.format(-5.5) + f.getMaximumFractionDigits());
            }
            t("cur", () -> Currency.getInstance(l));
        }
        nf("default", NumberFormat.getInstance());
        nf("dc", NumberFormat.getCurrencyInstance());
        nf("dp", NumberFormat.getPercentInstance());
        nf("di", NumberFormat.getIntegerInstance());
        System.out.println(new DecimalFormat().toPattern());
        for (String c : new String[] {"usd", "", "US", "ABC", "USDX"}) t("c " + c, () -> Currency.getInstance(c));
        t("s", () -> {
            DecimalFormatSymbols s = new DecimalFormatSymbols();
            s.setInternationalCurrencySymbol("zzz");
            return s.getCurrency() + s.getCurrencySymbol() + s.getInternationalCurrencySymbol();
        });
        t("s1", () -> {
            new DecimalFormatSymbols().setCurrency(null);
            return 0;
        });
        t("s2", () -> {
            new DecimalFormatSymbols().setExponentSeparator(null);
            return 0;
        });
        t("s4", () -> {
            DecimalFormatSymbols s = new DecimalFormatSymbols();
            s.setInfinity(null);
            s.setNaN(null);
            s.setCurrencySymbol(null);
            return s.getInfinity() + s.getNaN() + s.getCurrencySymbol();
        });
        List<String> all = new ArrayList<>();
        for (Currency c : Currency.getAvailableCurrencies()) all.add(c.getCurrencyCode() + c.getNumericCode() + c.getDefaultFractionDigits() + c.getDisplayName() + c.getSymbol());
        Collections.sort(all);
        System.out.println(all.size() + " " + all);
        Mine m = new Mine();
        System.out.println(m.format(5) + m.format(5.5) + m.format((Object) new BigDecimal("1.5")) + m.format((Object) BigInteger.TEN)
                + m.format((Object) new java.util.concurrent.atomic.AtomicInteger(4)) + m.format((Object)(short) 3) + m.format((Object) 2f) + " "
                + m.getMaximumFractionDigits() + m.getMinimumFractionDigits() + m.getMaximumIntegerDigits() + m.getMinimumIntegerDigits() + m.isGroupingUsed()
                + m.isParseIntegerOnly() + m.hashCode() + m.equals(new Mine()));
        m.setMinimumIntegerDigits(50);
        m.setMaximumFractionDigits(-3);
        System.out.println(m.getMaximumIntegerDigits() + " " + m.getMaximumFractionDigits());
        t("m1", () -> m.format("x"));
        t("m2", () -> m.format(null));
        t("m3", () -> m.getCurrency());
        t("m4", () -> {
            m.setCurrency(Currency.getInstance("USD"));
            return 0;
        });
        t("m5", () -> m.getRoundingMode());
        t("m6", () -> {
            m.setRoundingMode(RoundingMode.UP);
            return 0;
        });
        t("m7", () -> m.parse("abcd"));
        t("m8", () -> m.parse("a"));
        t("m9", () -> m.parseObject("abcd"));
        t("m10", () -> m.parseObject("a"));
        t("m11", () -> m.formatToCharacterIterator(5).last());
        t("m12", () -> m.formatToCharacterIterator(null));
        NumberFormat f = NumberFormat.getInstance(Locale.US);
        t("p1", () -> f.parse("x"));
        t("p2", () -> f.parse("12x"));
        t("p3", () -> f.parse(""));
        t("p4", () -> f.parse(null));
        t("p5", () -> f.parseObject("abc"));
        t("p6", () -> f.format("a"));
        t("p7", () -> f.format((Object) null));
        t("p8", () -> f.parseObject("12", null));
        t("p9", () -> f.parse("x12", new ParsePosition(1)));
        t("p10", () -> f.parse("x12", new ParsePosition(9)));
        t("p11", () -> {
            ParsePosition p = new ParsePosition(-1);
            return f.parse("x12", p) + " " + p;
        });
        t("d1", () -> new DecimalFormat(null));
        t("d2", () -> new DecimalFormat("0", null));
        t("d3", () -> {
            new DecimalFormat().setRoundingMode(null);
            return 0;
        });
        t("d4", () -> {
            new DecimalFormat().setCurrency(null);
            return 0;
        });
        t("d6", () -> new DecimalFormat("0").formatToCharacterIterator(null));
        t("d7", () -> new DecimalFormat("0").formatToCharacterIterator("a"));
        t("d8", () -> {
            new DecimalFormat("0").setGroupingSize(-1);
            return 0;
        });
        t("d9", () -> {
            new DecimalFormat("0").setGroupingSize(200);
            return 0;
        });
        t("d10", () -> {
            DecimalFormat d = new DecimalFormat("0");
            d.setGroupingSize(127);
            return d.getGroupingSize();
        });
        t("d11", () -> {
            DecimalFormat d = new DecimalFormat("0");
            d.setPositivePrefix(null);
            return d.format(1);
        });
        t("d12", () -> {
            DecimalFormat d = new DecimalFormat("0");
            d.setDecimalFormatSymbols(null);
            return d.format(1);
        });
        FieldPosition p = new FieldPosition(NumberFormat.Field.SIGN, 1);
        System.out.println(p + " " + new FieldPosition(3) + " " + p.equals(new FieldPosition(NumberFormat.Field.SIGN, 1)) + " " + new FieldPosition(3).hashCode() + " "
                + new FieldPosition(3).equals(new FieldPosition(3)) + p.getField() + p.getFieldAttribute());
        p.setBeginIndex(4);
        p.setEndIndex(6);
        System.out.println(p.getBeginIndex() + " " + p.getEndIndex() + " " + new FieldPosition(NumberFormat.Field.SIGN) + " " + new ParseException("m", 5)
                + NumberFormat.INTEGER_FIELD + NumberFormat.FRACTION_FIELD);
        for (NumberFormat.Field q : new NumberFormat.Field[] {NumberFormat.Field.SIGN, NumberFormat.Field.CURRENCY, NumberFormat.Field.PERCENT, NumberFormat.Field.PERMILLE,
                NumberFormat.Field.PREFIX, NumberFormat.Field.SUFFIX, NumberFormat.Field.EXPONENT_SIGN}) {
            FieldPosition z = new FieldPosition(q);
            System.out.print(new DecimalFormat("0.0E0\u00a4%").format(-1, new StringBuffer(), z) + " " + z.getBeginIndex() + z.getEndIndex() + " ");
        }
    }
}
