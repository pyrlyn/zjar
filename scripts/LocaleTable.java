import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.NumberFormat;
import java.time.temporal.WeekFields;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Currency;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;
import java.util.function.Function;

/** Prints library/sun/util/resources/LocaleTable.java: codes, English names and number formats of the Java that runs this. */
public class LocaleTable {
    private static final StringBuilder RESULT = new StringBuilder();

    private static void table(String name, String comment, List<String> parts, String end) {
        RESULT.append("\n    /** ").append(comment).append(" */\n    public static final String ").append(name).append(" = \"").append(end.isEmpty() ? "" : "\\n").append('"');
        StringBuilder line = new StringBuilder();
        for (String part : parts) {
            line.append(part.replace("\\", "\\\\").replace("\"", "\\\"")).append(end.isEmpty() ? "" : "\\n");
            if (line.length() < 150) continue;
            RESULT.append("\n        + \"").append(line).append('"');
            line.setLength(0);
        }
        if (line.length() > 0) RESULT.append("\n        + \"").append(line).append('"');
        RESULT.append(";\n");
    }

    /** Each code after its kind with its name, then the names that are others for Britain and for no language. */
    private static void names(List<String> to, String kind, String code, Function<Locale, String> name) {
        String english = name.apply(Locale.ENGLISH);
        if (!english.equals(name.apply(Locale.US))) throw new IllegalStateException(code);
        if (!english.equals(code)) to.add(kind + code + '|' + english);
        for (Locale other : new Locale[] {Locale.UK, Locale.ROOT}) {
            String text = name.apply(other);
            if (!text.equals(english)) to.add((other == Locale.UK ? "GB" : "") + '=' + kind + code + '|' + text);
        }
    }

    private static List<String> words(String letters, int count) {
        List<String> result = new ArrayList<>(List.of(""));
        for (int i = 0; i < count; i++) {
            List<String> longer = new ArrayList<>();
            for (String word : result) for (char c : letters.toCharArray()) longer.add(word + c);
            result = longer;
        }
        return result;
    }

    private static List<String> countries() {
        List<String> all = words("ABCDEFGHIJKLMNOPQRSTUVWXYZ", 2);
        all.addAll(words("0123456789", 3));
        return all;
    }

    /** The variants that the IANA has registered, and some older ones of Java. Those without a name are left out. */
    private static final String VARIANTS = "1606NICT 1694ACAD 1901 1959ACAD 1994 1996 ABL1943 ALALC97 ALUKU AO1990 AREVELA AREVMDA B BAKU1926 BALANKA BARLA"
        + " BISKE BOHORIC BOONT COLB1945 DAJNKO EKAVSK EMODENG EURO FONIPA FONUPA HEPBURN IJEKAVSK KKCOR KSCOR LIPAW METELKO MONOTON NDYUKA NEDIS NJIVA"
        + " NULIK NY OSOJS OXENDICT PAMAKA PINYIN POLYTON POSIX REVISED RIGIK ROZAJ SAAHO SCOTLAND SCOUSE SOLBA SOTAV TARASK UCCOR UCRCOR UNIFON"
        + " VALENCIA WADEGILE";

    private static Currency currency(String country) {
        try {
            return Currency.getInstance(new Locale("", country));
        } catch (IllegalArgumentException e) {
            return Currency.getInstance("XXX");
        }
    }

    private static int index(List<String> all, String one) {
        if (!all.contains(one)) all.add(one);
        return all.indexOf(one);
    }

    private static String pattern(NumberFormat format) {
        return ((DecimalFormat) format).toPattern();
    }

    public static void main(String[] args) throws Exception {
        List<String> parts = new ArrayList<>();
        for (String code : Locale.getISOCountries()) parts.add(code + new Locale("", code).getISO3Country());
        table("COUNTRIES", "Each code of ISO 3166 with two letters, and the one with three.", parts, "");
        parts.clear();
        for (String code : new TreeSet<>(Locale.getISOCountries(Locale.IsoCountryCode.PART3))) parts.add(code);
        table("FORMER_COUNTRIES", "The codes of ISO 3166-3, with four letters.", parts, "");
        parts.clear();
        for (String code : Locale.getISOLanguages()) parts.add(new Locale(code).getLanguage().equals(code) ? code + new Locale(code).getISO3Language() : code + "   ");
        table("LANGUAGES", "Each code of ISO 639 with two letters, and the one with three. An old code has none.", parts, "");

        parts.clear();
        for (int length = 2; length <= 3; length++) for (String code : words("abcdefghijklmnopqrstuvwxyz", length)) if (new Locale(code).getLanguage().equals(code)) names(parts, "", code, in -> new Locale(code).getDisplayLanguage(in));
        for (String code : countries()) names(parts, "", code, in -> new Locale("", code).getDisplayCountry(in));
        for (String word : words("abcdefghijklmnopqrstuvwxyz", 4)) {
            String code = Character.toUpperCase(word.charAt(0)) + word.substring(1);
            Locale locale = new Locale.Builder().setLanguage("zh").setScript(code).build();
            if (locale.getDisplayScript(Locale.ENGLISH).equals(code)) continue;
            names(parts, "", code, locale::getDisplayScript);
            if (!locale.getDisplayName(Locale.ENGLISH).equals("Chinese (" + locale.getDisplayScript(Locale.ENGLISH) + ")")) throw new IllegalStateException(code);
        }
        for (String code : VARIANTS.split(" ")) names(parts, "%", code, in -> new Locale("", "", code).getDisplayVariant(in));
        table("NAMES", "English names of languages, countries, scripts and, after %, variants. Before = are those of other locales.", parts, "\n");

        parts.clear();
        for (String code : countries()) {
            WeekFields week = WeekFields.of(new Locale("", code));
            String rule = "" + week.getFirstDayOfWeek().getValue() + week.getMinimalDaysInFirstWeek();
            if (!rule.equals("11")) parts.add(code + rule);
        }
        table("WEEKS", "The first day and the shortest first week of a country, if they are not 1 and 1.", parts, "\n");
        parts.clear();
        for (String code : countries()) {
            Currency currency = currency(code);
            if (currency == null) parts.add(code + "---");
            else if (!currency.getCurrencyCode().equals("XXX")) parts.add(code + currency);
        }
        table("CURRENCIES", "Each country with its currency.", parts, "\n");

        List<String> symbols = new ArrayList<>(), patterns = new ArrayList<>(), symbolsOfMoney = new ArrayList<>();
        TreeSet<Currency> currencies = new TreeSet<>(Comparator.comparing(Currency::getCurrencyCode));
        currencies.addAll(Currency.getAvailableCurrencies());
        parts.clear();
        Locale[] locales = Locale.getAvailableLocales();
        Arrays.sort(locales, (one, other) -> one.toString().compareTo(other.toString()));
        for (Locale locale : locales) {
            // Its digits are not those of its language.
            if (locale.getUnicodeLocaleType("nu") != null) continue;
            DecimalFormatSymbols of = DecimalFormatSymbols.getInstance(locale);
            if (of.getDigit() != '#') throw new IllegalStateException(locale.toString());
            String set = "" + of.getZeroDigit() + of.getDecimalSeparator() + of.getGroupingSeparator() + of.getPercent() + of.getPerMill() + of.getMinusSign() + of.getMonetaryDecimalSeparator()
                + of.getMonetaryGroupingSeparator() + of.getPatternSeparator() + '|' + of.getInfinity() + '|' + of.getNaN() + '|' + of.getExponentSeparator();
            for (String sign : new String[] {"%", "\u2030", "-"}) set += "|" + new DecimalFormat(sign + "0", of).getPositivePrefix();
            String number = pattern(NumberFormat.getInstance(locale));
            if (!pattern(NumberFormat.getIntegerInstance(locale)).equals(number.substring(0, number.indexOf('.')))) throw new IllegalStateException(locale + number);
            StringBuilder money = new StringBuilder("|");
            for (Currency currency : currencies) if (!currency.getSymbol(locale).equals(currency.getSymbol(Locale.ROOT))) money.append(currency).append(currency.getSymbol(locale)).append('|');
            parts.add(locale.stripExtensions() + "|" + index(symbols, set) + '|' + index(patterns, pattern(NumberFormat.getPercentInstance(locale)) + '|' + pattern(NumberFormat.getCurrencyInstance(locale)) + '|' + number) + '|' + index(symbolsOfMoney, money.toString()));
        }
        table("LOCALES", "Each locale with the numbers of its symbols, of its patterns and of its currencies.", parts, "\n");
        table("SYMBOLS", "Of numbers: the zero, the separators of the fraction and of groups, percent, per mille, minus, both separators of money, the one of patterns; infinity, not a number, the exponent, and the texts for percent, per mille and minus.", symbols, "\n");
        table("PATTERNS", "Of percents, of money and of other numbers.", patterns, "\n");
        table("MONEY", "The symbols of currencies that are others than in Locale.ROOT, each after its code.", symbolsOfMoney, "\n");

        System.out.print("package sun.util.resources;\n\n/** Made by scripts/LocaleTable.java. */\npublic final class LocaleTable {\n    private LocaleTable() {}\n\n    /** What stands after the code in NAMES, or null. */\n    public static String name(String code) {\n        String line = Numbers.line(NAMES, code + '|');\n        return line == null ? null : line.substring(code.length() + 1);\n    }\n");
        for (char c : RESULT.append("}\n").toString().toCharArray()) System.out.print(c < 128 ? String.valueOf(c) : String.format("\\u%04x", (int) c));
    }
}
