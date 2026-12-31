package java.util;

import java.io.Serializable;
import sun.util.resources.Currencies;
import sun.util.resources.Numbers;
import sun.util.resources.Texts;

public final class Currency implements Serializable {
    private static final long serialVersionUID = -158308464356906721L;

    private static final HashMap<String, Currency> ALL = new HashMap<>(512);

    static {
        for (String line : Currencies.ALL.split("\n")) {
            Currency one = new Currency(line);
            ALL.put(one.currencyCode, one);
        }
    }

    /** The code, a digit for the fraction, three for the number, and the names. */
    private final transient String line;
    private final String currencyCode;

    private Currency(String line) {
        this.line = line;
        currencyCode = line.substring(0, 3);
    }

    public static Currency getInstance(String currencyCode) {
        Currency result = ALL.get(Objects.requireNonNull(currencyCode));
        if (currencyCode.length() != 3) throw new IllegalArgumentException("The input currency code: \"" + currencyCode + "\" must have a length of 3 characters");
        for (int i = 0; i < 2; i++) {
            if (currencyCode.charAt(i) < 'A' || currencyCode.charAt(i) > 'Z') throw new IllegalArgumentException("The country code: \"" + currencyCode.substring(0, 2) + "\" is not a valid ISO 3166 code");
        }
        if (result == null) throw new IllegalArgumentException("The input currency code: \"" + currencyCode + "\" is not a valid ISO 4217 code");
        return result;
    }

    public static Currency getInstance(Locale locale) {
        String country = locale.getCountry();
        if (locale.getUnicodeLocaleType("cu") != null || locale.getUnicodeLocaleType("rg") != null) Texts.stop("the currency of the locale", locale);
        String code = Numbers.currency(country);
        if (code == null) throw new IllegalArgumentException("The country of the input locale: \"" + locale + "\" is not a valid ISO 3166 country code");
        return code.equals("---") ? null : getInstance(code);
    }

    public static Set<Currency> getAvailableCurrencies() {
        return new HashSet<>(ALL.values());
    }

    public String getCurrencyCode() {
        return line.substring(0, 3);
    }

    public String getSymbol() {
        return getSymbol(Locale.getDefault(Locale.Category.DISPLAY));
    }

    public String getSymbol(Locale locale) {
        String own = Numbers.currencySymbol(locale, getCurrencyCode());
        if (own != null) return own;
        String symbol = line.substring(line.lastIndexOf('|') + 1);
        return symbol.isEmpty() ? getCurrencyCode() : symbol;
    }

    public int getDefaultFractionDigits() {
        return line.charAt(3) == '-' ? -1 : line.charAt(3) - '0';
    }

    public int getNumericCode() {
        return Integer.parseInt(getNumericCodeAsString());
    }

    public String getNumericCodeAsString() {
        return line.substring(4, 7);
    }

    public String getDisplayName() {
        return getDisplayName(Locale.getDefault(Locale.Category.DISPLAY));
    }

    public String getDisplayName(Locale locale) {
        Texts.need(locale);
        String[] parts = line.split("\\|", -1);
        String name = locale.getLanguage().isEmpty() ? parts[1] : locale.getCountry().equals("GB") && !parts[2].isEmpty() ? parts[2] : parts[3];
        return name.isEmpty() ? getCurrencyCode() : name;
    }

    public String toString() {
        return getCurrencyCode();
    }

    private Object readResolve() {
        return getInstance(currencyCode);
    }
}
