package com.example;

import java.text.Bidi;
import java.text.BreakIterator;
import java.text.Collator;
import java.text.CompactNumberFormat;
import java.text.DateFormat;
import java.text.DecimalFormatSymbols;
import java.text.NumberFormat;
import java.text.ParseException;
import java.text.RuleBasedCollator;
import java.text.StringCharacterIterator;
import java.time.DayOfWeek;
import java.time.format.TextStyle;
import java.time.temporal.WeekFields;
import java.util.Currency;
import java.util.Date;
import java.util.Locale;

/** What zjar does not know about a locale. `expected.stops` has what it says for each argument. */
public final class Main {
    private static String ask(String what) {
        switch (what) {
            case "month": return String.format(Locale.GERMANY, "%tB", new Date(0));
            case "day": return DayOfWeek.MONDAY.getDisplayName(TextStyle.FULL, Locale.FRANCE);
            case "date": return DateFormat.getDateInstance(DateFormat.LONG, Locale.JAPAN).format(new Date(0));
            case "language": return Locale.GERMAN.getDisplayLanguage(Locale.GERMAN);
            case "name": return Locale.forLanguageTag("de-u-co-phonebk").getDisplayName();
            case "currency-name": return Currency.getInstance("EUR").getDisplayName(Locale.ITALY);
            case "digits": return NumberFormat.getInstance(Locale.forLanguageTag("ar-u-nu-latn")).format(1.5);
            case "currency": return Currency.getInstance(Locale.forLanguageTag("de-DE-u-cu-usd")).toString();
            case "week": return WeekFields.of(Locale.forLanguageTag("de-DE-u-fw-sun")).toString();
            case "groups": return String.format(new Locale("en", "US", "POSIX"), "%,010d", 1234);
            case "default":
                Locale.setDefault(new Locale("tr"));
                return "i".toUpperCase();
            case "dot": return "I\u0323\u0307".toLowerCase(new Locale("tr"));
            case "mark": return "I\u0300".toLowerCase(new Locale("lt"));
            case "above": return "i\u0307".toUpperCase(new Locale("lt"));
            case "compact-form": return compact("0", "{one:{one:0K}").format(1);
            case "compact-parse":
                try {
                    return compact("0%", "0K").parse("1K").toString();
                } catch (ParseException e) {
                    return e.toString();
                }
            case "collator-rules": return ((RuleBasedCollator) Collator.getInstance(Locale.ROOT)).getRules();
            case "collator-pair":
                try {
                    return new RuleBasedCollator("< a < \ud83d\ude00").getRules();
                } catch (ParseException e) {
                    return e.toString();
                }
            case "collator-part": return "" + ((RuleBasedCollator) Collator.getInstance(Locale.ROOT)).getCollationElementIterator(new StringCharacterIterator("abc", 1, 3, 1)).next();
            case "break-thai": return BreakIterator.getWordInstance(new Locale("th", "TH")).toString();
            case "break-within":
                BreakIterator words = BreakIterator.getWordInstance(Locale.ROOT);
                words.setText("a\ud840\udc00b");
                return "" + words.following(2);
            case "bidi-levels": return new Bidi("a\nb".toCharArray(), 0, new byte[] {2, 2, 2}, 0, 3, 0).toString();
            case "bidi-run": return "" + new Bidi("\u05d0\na\n\u05d0", Bidi.DIRECTION_DEFAULT_LEFT_TO_RIGHT).createLineBidi(0, 5).getRunLevel(1);
            case "bidi-text": return new Bidi("\u202e(a)", Bidi.DIRECTION_RIGHT_TO_LEFT).toString();
            default: return "nothing";
        }
    }

    private static CompactNumberFormat compact(String decimal, String form) {
        return new CompactNumberFormat(decimal, DecimalFormatSymbols.getInstance(Locale.US), new String[] {"", "", "", form});
    }

    public static void main(String[] args) {
        System.out.println("before");
        System.out.println(ask(args.length == 0 ? "" : args[0]));
    }
}
