package com.example;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.NumberFormat;
import java.text.ParsePosition;
import java.time.format.DecimalStyle;
import java.time.temporal.WeekFields;
import java.util.Calendar;
import java.util.Currency;
import java.util.Date;
import java.util.InputMismatchException;
import java.util.Locale;
import java.util.Scanner;
import java.util.TreeMap;

/** Numbers, money and weeks in all locales. */
public final class Main {
    private static void print(String text) {
        StringBuilder out = new StringBuilder();
        for (char c : text.toCharArray()) out.append(c < 127 ? String.valueOf(c) : "\\u" + Integer.toHexString(c));
        System.out.println(out);
    }

    private static String currency(Locale locale) {
        try {
            return String.valueOf(Currency.getInstance(locale));
        } catch (IllegalArgumentException e) {
            return e.getMessage();
        }
    }

    private static void show(Locale locale) {
        DecimalFormat number = (DecimalFormat) NumberFormat.getInstance(locale), money = (DecimalFormat) NumberFormat.getCurrencyInstance(locale);
        String text = number.format(-1234567.891);
        print(locale + " " + text + " " + number.parse(text, new ParsePosition(0)) + " " + number.toLocalizedPattern() + " " + NumberFormat.getPercentInstance(locale).format(-12.5)
            + " " + money.toPattern() + " " + money.format(1234.5) + " " + money.format(-0.5) + " " + money.getCurrency() + " " + money.getDecimalFormatSymbols().getCurrencySymbol()
            + " " + NumberFormat.getIntegerInstance(locale).format(2.5) + " " + new DecimalFormat("0.##E0", DecimalFormatSymbols.getInstance(locale)).format(-0.00012) + " " + number.format(Double.NaN) + number.format(Double.NEGATIVE_INFINITY));
        print("  " + DecimalStyle.of(locale) + " " + WeekFields.of(locale) + " " + Calendar.getInstance(locale).getFirstDayOfWeek() + " " + currency(locale));
    }

    private static void format(Locale locale) {
        print(locale + " " + String.format(locale, "%d|%,d|%05d|%.2f|%,.2f|%e|%g|%x|%o|%a|%(,.2f|%+d|%08.1f|%s|%S|%,d|%h|%f|%#x|%-6d|%010.2e|% d", -1234567, 1234567, 42, 3.14159, -1234567.891, 12345.678, 0.0001234,
            255, 8, 1.5, -1234.5, 5, -2.25, 1.5, "a", new BigInteger("-12345678901234567890"), "q", Double.NaN, 255, 7, 1e100, 3));
        print("  " + String.format(locale, "%tY %<tm %<td %<tH:%<tM:%<tS.%<tL %<ts %<tj %<te %<tC %<ty %<tk %<tl %<tI %<tQ %<tN %<tD %<tF %<tR %<tT", new Date(1234567890123L)));
        print("  " + String.format(locale, "%.3f|%,.2f|%e", new BigDecimal("-12345.6789"), new BigDecimal("12345.6789"), new BigDecimal("12345.6789")));
    }

    private static void scan(Locale locale, String text) {
        Scanner scanner = new Scanner(text).useLocale(locale);
        StringBuilder out = new StringBuilder(locale + ":");
        while (scanner.hasNext()) {
            out.append(' ').append(scanner.hasNextInt()).append(scanner.hasNextDouble()).append(scanner.hasNextBigDecimal());
            try {
                out.append(scanner.hasNextInt() ? scanner.nextInt() : scanner.hasNextDouble() ? scanner.nextDouble() : scanner.next());
            } catch (InputMismatchException e) {
                out.append(e.getMessage());
                scanner.next();
            }
        }
        print(out.toString());
    }

    public static void main(String[] args) {
        TreeMap<String, Locale> all = new TreeMap<>();
        for (Locale locale : Locale.getAvailableLocales()) all.put(locale.toString(), locale);
        for (Locale locale : all.values()) if (locale.getUnicodeLocaleKeys().isEmpty()) show(locale);
        for (String tag : new String[] {"xx-DE", "de-US", "de-ZZ", "en-ZZ", "zh-Hant-US", "de-Latn-DE", "es-ZZ", "und-DE", "en-JP", "pt-CH", "sr-ME", "de-AQ", "de-BH", "de-CH-x-lvariant-foo", "ar-JP", "de-CS", "de-XK"}) show(Locale.forLanguageTag(tag));
        for (Locale locale : all.values()) {
            if (!locale.getUnicodeLocaleKeys().isEmpty()) continue;
            StringBuilder symbols = new StringBuilder(locale + " ");
            for (String code : new String[] {"USD", "EUR", "GBP", "JPY", "CNY", "RUB", "XXX", "INR", "UAH", "DEM", "CHF", "BHD"}) symbols.append(' ').append(Currency.getInstance(code).getSymbol(locale));
            print(symbols.toString());
        }
        for (String tag : new String[] {"de-DE", "ar-EG", "de-CH", "fi", "fr-FR", "en-SE", "fa", "hi-IN", "ne", "en-GB", "und", "tr"}) format(Locale.forLanguageTag(tag));
        print(String.format((Locale) null, "%,.2f", 1234.5));
        print(String.format(new Locale("en", "US", "POSIX"), "%,d|%,.2f|%,10d|%(,d|%,d|%.1f|%05d", 1234, 1234567.5, 1234, -1234, 12, 0.5, 7));
        for (String tag : new String[] {"de-DE", "ar-EG", "de-CH", "fi", "fr-FR", "en-US", "fa", "hi-IN", "sv"})
            scan(Locale.forLanguageTag(tag), "1 1.234 1,234 1.234.567 1,234,567 1,5 1.5 -7 \u22127 -2,5 -2.5 1\u202f234,5 1\u00a0234 1\u2019234.5 \u0661\u0662 \u0661\u066b\u0665 NaN \u221e -\u221e x 1e5 1,5e2 1.5E2 true");
        print(new Scanner("").useLocale(Locale.GERMANY).toString());
        Locale.setDefault(Locale.GERMANY);
        print(String.format("%,.2f", 1234.5) + " " + NumberFormat.getInstance().format(1234.5) + " " + new DecimalFormat("#,##0.00").format(1234.5) + " " + new Scanner("1,5").nextDouble() + " " + DecimalStyle.ofDefaultLocale() + " " + Currency.getInstance(Locale.getDefault())
            + " " + WeekFields.of(Locale.getDefault()) + " " + Calendar.getInstance().getFirstDayOfWeek() + " " + Currency.getInstance("EUR").getSymbol() + " " + 1234.5 + " " + String.format("%s %d", 1.5, 1000));
    }
}
