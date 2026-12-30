import java.util.Currency;
import java.util.Locale;
import java.util.TreeMap;

/** Prints library/sun/util/resources/Currencies.java: the currencies of the Java that runs this. */
public class Currencies {
    private static String other(String text, String code) {
        return text.equals(code) ? "" : text;
    }

    public static void main(String[] args) {
        TreeMap<String, Currency> all = new TreeMap<>();
        for (Currency currency : Currency.getAvailableCurrencies()) all.put(currency.getCurrencyCode(), currency);
        StringBuilder result = new StringBuilder("package sun.util.resources;\n\n");
        result.append("/** Made by scripts/Currencies.java: code, digits of the fraction, number, the names for no language, for Britain and for English, and the symbol for no language. */\n");
        result.append("public final class Currencies {\n    public static final String ALL = \"\"");
        for (Currency currency : all.values()) {
            String code = currency.getCurrencyCode();
            int digits = currency.getDefaultFractionDigits();
            result.append("\n        + \"").append(code).append(digits < 0 ? "-" : digits).append(currency.getNumericCodeAsString());
            String english = currency.getDisplayName(Locale.US), british = currency.getDisplayName(Locale.UK);
            if (!english.equals(currency.getDisplayName(Locale.ENGLISH))) throw new IllegalStateException(code);
            for (String text : new String[] {other(currency.getDisplayName(Locale.ROOT), code), british.equals(english) ? "" : british, other(english, code), other(currency.getSymbol(Locale.ROOT), code)}) result.append('|').append(text);
            result.append("\\n\"");
        }
        result.append(";\n\n    private Currencies() {}\n}\n");
        for (char c : result.toString().toCharArray()) System.out.print(c < 128 ? String.valueOf(c) : String.format("\\u%04x", (int) c));
    }
}
