package com.example;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
import java.util.Random;

/** Patterns of DecimalFormat that are unusual or wrong, and all ways to round. */
public class Main {
    public static void main(String[] args) {
        currencySigns();
        rounding();
        oddPatterns();
    }

    static void currencySigns() {
        for (String s : new String[] {"0\u00a4\u00a4", "#,#0\u00a4\u00a4", "#,#0.0\u00a4\u00a4", "\u00a4\u00a40\u00a4\u00a4", "\u00a4\u00a40", "\u00a4\u00a40a\u00a4\u00a4",
                "0\u00a4\u00a4;0", "0;0\u00a4\u00a4", "0\u00a4\u00a4\u00a4", "\u00a4\u00a4\u00a40\u00a4a\u00a4\u00a4", "0a\u00a4\u00a4", "0 \u00a4\u00a4", "0\u00a4\u00a4a",
                "0E0\u00a4\u00a4", "0\u00a4\u00a4%", "-0\u00a4\u00a4"}) {
            DecimalFormat d;
            try {
                d = new DecimalFormat(s);
            } catch (Exception e) {
                System.out.println(s + " " + e.getMessage());
                continue;
            }
            System.out.println(s + " " + d.toPattern() + " " + d.format(1) + " " + d.format(-1));
            DecimalFormat e = new DecimalFormat("0.0x");
            e.applyLocalizedPattern(d.toLocalizedPattern());
            System.out.println("   " + e.toPattern() + " " + e.format(-1));
        }
        for (RoundingMode m : RoundingMode.values()) {
            if (m == RoundingMode.UNNECESSARY) continue;
            for (String p : new String[] {"#.##E0", "0.0#", "0.00E0", "##0.#E0"}) {
                DecimalFormat d = new DecimalFormat(p);
                d.setRoundingMode(m);
                d.setMultiplier(-100);
                System.out.println(m + " " + p + " " + d.format(-96.25) + " " + d.format(96.25) + " " + d.format(1.00125) + " " + d.format(-0.00004) + " "
                        + d.format(new BigDecimal("-96.25")) + " " + d.format(-9625L) + " " + d.format(BigInteger.valueOf(9625)) + " "
                        + d.format(BigInteger.valueOf(-9625).pow(9)));
            }
        }
    }

    static void rounding() {
        Random r = new Random(5);
        for (RoundingMode m : RoundingMode.values()) for (String p : new String[] {"#.##E0", "0.0#", "0", "##0.#E0", "0.###"}) for (int k : new int[] {1, -1, -100, 1000}) {
            DecimalFormat d = new DecimalFormat(p, DecimalFormatSymbols.getInstance(Locale.ROOT));
            d.setRoundingMode(m);
            d.setMultiplier(k);
            StringBuilder b = new StringBuilder(m + " " + p + " " + k + ":");
            for (String s : new String[] {"-96.25", "96.25", "96.250", "-96.35", "0.9625", "0.0125", "-0.1235", "1.5", "2.5", "0.5", "-0.5", "-2.50", "99.95", "0.05", "0.005",
                    "0", "-0.0", "1E3", "-1.25E5", "12.3450001"}) {
                for (Number n : new Number[] {Double.valueOf(s), new BigDecimal(s), new BigDecimal(s).longValue(), new BigDecimal(s).toBigInteger()}) try {
                    b.append(' ').append(d.format(n));
                } catch (ArithmeticException e) {
                    b.append(' ').append(e.getMessage());
                }
            }
            System.out.println(b);
        }
    }

    static void oddPatterns() {
        for (String s : new String[] {"0;E0", "0;0E0", "0;0E0E0", "0;a0E0", "0;-0E", "0;-0E0", "0;(0.0E0)", "0;0.0", "0.0E0;(0.0E0)", "0E0;0E0E", "0E0E;E0E0", "0;0#0,.", "0;",
                "0;;", "0;a;", "0;a0;", "0;a0b0c", "0;'", "0;%", "%0%", "0;-%0%", "0;0%\u2030", "0'a", "'", "0E", "E0", "0;(0E)", "0;-", "0;x"}) {
            try {
                DecimalFormat d = new DecimalFormat(s, DecimalFormatSymbols.getInstance(Locale.ROOT));
                System.out.println(s + " -> " + d.toPattern() + " " + d.format(-1.5) + " " + d.format(1.5) + " [" + d.getNegativePrefix() + "][" + d.getNegativeSuffix() + "]"
                        + d.getMultiplier());
            } catch (Exception e) {
                System.out.println(s + " " + e);
            }
        }
        for (String s : new String[] {"0.000E00E0", "0.000E00E", "0a0", "a0b0", "0E0a0", "0E0a0;x", "0E0a0;(0)", "0a0;x", "0a0;x0a0", "0E0E0", "0E0E0;", "0E0b0c", "0a.0b",
                "0.0a.0", "0a#", "#a0", "#,#a0", "0,0a00", "0,0a0,0"}) {
            try {
                DecimalFormat d = new DecimalFormat(s, DecimalFormatSymbols.getInstance(Locale.ROOT));
                System.out.println(s + " -> " + d.toPattern() + " " + d.format(-1.5) + " " + d.format(1.5) + " [" + d.getNegativePrefix() + "][" + d.getNegativeSuffix() + "]"
                        + d.getMultiplier());
            } catch (Exception e) {
                System.out.println(s + " " + e);
            }
        }
    }
}
