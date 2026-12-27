package java.util;

import java.io.Serializable;
import sun.util.resources.Currencies;
import sun.util.resources.Texts;

public final class Currency implements Serializable {
    private static final long serialVersionUID = -158308464356906721L;

    private static final HashMap<String, Currency> ALL = new HashMap<>(512);

    static {
        for (String line : Currencies.ALL.split("\n")) ALL.put(line.substring(0, 3), new Currency(line));
    }

    /** The code, a digit for the fraction, three for the number, and the names. */
    private final String line;

    private Currency(String line) {
        this.line = line;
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
        if (country.isEmpty()) throw new IllegalArgumentException("The country of the input locale: \"" + locale + "\" is not a valid ISO 3166 country code");
        return getInstance(country.equals("GB") ? "GBP" : "USD");
    }

    public static Set<Currency> getAvailableCurrencies() {
        return new HashSet<>(ALL.values());
    }

    public String getCurrencyCode() {
        return line.substring(0, 3);
    }

    public String getSymbol() {
        return getSymbol(Texts.LOCALE);
    }

    public String getSymbol(Locale locale) {
        String symbol = part(4, locale);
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
        return getDisplayName(Texts.LOCALE);
    }

    public String getDisplayName(Locale locale) {
        String name = part(1, locale);
        return name.isEmpty() ? getCurrencyCode() : name;
    }

    /** There are three of each: for no language, for Britain where it is another one, and for English. */
    private String part(int first, Locale locale) {
        String[] parts = line.split("\\|", -1);
        if (locale.getLanguage().isEmpty()) return parts[first];
        String british = parts[first + 1];
        return locale.getCountry().equals("GB") && !british.isEmpty() ? british : parts[first + 2];
    }

    public String toString() {
        return getCurrencyCode();
    }
}
