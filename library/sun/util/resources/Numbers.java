package sun.util.resources;

import java.util.Locale;

/** How a locale writes numbers and money, from {@link LocaleTable}. */
public final class Numbers {
    private static final String COMMON = "0.,";
    /** The one that was asked for last. */
    private static Numbers last;

    private final Locale locale;
    private final String[] symbols;
    public final String percent, money, number;
    private final String currencies;

    private Numbers(Locale locale) {
        this.locale = locale;
        if (hasOwnRules(locale)) Texts.stop("numbers in the locale", locale);
        String[] parts = Texts.cut(row(LocaleTable.LOCALES, locale), '|');
        symbols = Texts.cut(Texts.cut(LocaleTable.SYMBOLS, '\n')[Integer.parseInt(parts[1]) + 1], '|');
        String[] patterns = Texts.cut(Texts.cut(LocaleTable.PATTERNS, '\n')[Integer.parseInt(parts[2]) + 1], '|');
        percent = patterns[0];
        money = patterns[1];
        number = patterns[2];
        currencies = Texts.cut(LocaleTable.MONEY, '\n')[Integer.parseInt(parts[3]) + 1];
    }

    /** The line of a locale, or else of its language, or else of `Locale.ROOT`. */
    static String row(String table, Locale locale) {
        String language = locale.getLanguage(), script = locale.getScript(), country = locale.getCountry(), variant = locale.getVariant(), found = null;
        for (int i = script.isEmpty() ? 3 : 0; i < 6 && found == null; i++) {
            found = line(table, name(language, i < 3 ? script : "", i % 3 < 2 ? country : "", i % 3 == 0 ? variant : "") + '|');
        }
        return found == null ? line(table, "|") : found;
    }

    /** Whether the locale itself says how to write something. */
    static boolean hasOwnRules(Locale locale) {
        if (!locale.hasExtensions()) return false;
        for (String key : new String[] {"nu", "cu", "cf", "rg", "fw", "ca", "hc", "tz"}) if (locale.getUnicodeLocaleType(key) != null) return true;
        return false;
    }

    private static String name(String language, String script, String country, String variant) {
        String text = language;
        if (!(script + country + variant).isEmpty()) text += '_' + country;
        if (!variant.isEmpty()) text += '_' + variant;
        return script.isEmpty() ? text : text + "_#" + script;
    }

    /** The line of the table that begins so, or null. */
    static String line(String table, String start) {
        int at = table.indexOf('\n' + start);
        return at < 0 ? null : table.substring(at + 1, table.indexOf('\n', at + 1));
    }

    public static Numbers of(Locale locale) {
        Numbers known = last;
        if (known != null && known.locale.equals(locale)) return known;
        return last = new Numbers(locale);
    }

    /** One of the signs with one character: the zero, the separators, and so on. */
    public char sign(int index) {
        return symbols[0].charAt(index);
    }

    public String symbol(int index) {
        return symbols[index];
    }

    /** The code of the currency of a country, null for a country that has none, and "---" for one without money. */
    public static String currency(String country) {
        String line = country.length() < 2 ? null : line(LocaleTable.CURRENCIES, country);
        return line == null || line.length() != country.length() + 3 ? null : line.substring(country.length());
    }

    /** What the locale writes for a currency, or null if that is what `Locale.ROOT` writes. */
    public static String currencySymbol(Locale locale, String code) {
        String money = of(locale).currencies;
        int at = money.indexOf('|' + code);
        return at < 0 ? null : money.substring(at + 4, money.indexOf('|', at + 4));
    }

    /** The first day of a week, from 1 for Monday, and how many days the first one has at least, as two digits. */
    public static int week(Locale locale) {
        if (locale.getUnicodeLocaleType("fw") != null || locale.getUnicodeLocaleType("rg") != null) Texts.stop("the weeks of the locale", locale);
        String country = locale.getCountry(), line = country.isEmpty() ? "71" : line(LocaleTable.WEEKS, country);
        return line == null || line.length() != country.length() + 2 ? 11 : Integer.parseInt(line.substring(country.length()));
    }

    private static boolean isCommon(Locale locale) {
        return locale == null || locale == Locale.US || of(locale).symbols[0].startsWith(COMMON);
    }

    /** What `Formatter` makes of a number, in the way of the locale. */
    public static String text(int conversion, String text, Locale locale) {
        if (conversion < 'd' || conversion > 'g') return text;
        if (locale != null && text.indexOf(',') >= 0 && of(locale).number.indexOf(',') < 0) {
            int first = 0;
            while (text.charAt(first) < '0') first++;
            // There are as many zeros in front as fit with the separators.
            if (text.charAt(first) == '0') Texts.stop("groups after zeros in the locale", locale);
            return text.replace(",", "");
        }
        if (isCommon(locale)) return text;
        Numbers numbers = of(locale);
        // It has no groups.
        char[] chars = text.toCharArray();
        for (int i = 0; i < chars.length; i++) {
            if (chars[i] >= '0' && chars[i] <= '9') chars[i] += numbers.sign(0) - '0';
            else if (chars[i] == '.') chars[i] = numbers.sign(1);
            else if (chars[i] == ',') chars[i] = numbers.sign(2);
        }
        return new String(chars);
    }

    /** With the digits of the locale. */
    public static String digits(String text, Locale locale) {
        if (isCommon(locale) || of(locale).sign(0) == '0') return text;
        int more = of(locale).sign(0) - '0';
        char[] chars = text.toCharArray();
        for (int i = 0; i < chars.length; i++) if (chars[i] >= '0' && chars[i] <= '9') chars[i] += more;
        return new String(chars);
    }
}
