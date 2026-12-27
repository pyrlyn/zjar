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
        result.append("/** Made by scripts/Currencies.java: code, digits of the fraction, number, and names and symbols for no language, for Britain and for English. */\n");
        result.append("public final class Currencies {\n    public static final String ALL = \"\"");
        for (Currency currency : all.values()) {
            String code = currency.getCurrencyCode();
            int digits = currency.getDefaultFractionDigits();
            result.append("\n        + \"").append(code).append(digits < 0 ? "-" : digits).append(currency.getNumericCodeAsString());
            for (int kind = 0; kind < 2; kind++) {
                String[] texts = new String[3];
                Locale[] locales = {Locale.ROOT, Locale.UK, Locale.US};
                for (int i = 0; i < 3; i++) texts[i] = kind == 0 ? currency.getDisplayName(locales[i]) : currency.getSymbol(locales[i]);
                String english = kind == 0 ? currency.getDisplayName(Locale.ENGLISH) : currency.getSymbol(Locale.ENGLISH);
                if (!english.equals(texts[2])) throw new IllegalStateException(code + ": " + english + " and " + texts[2]);
                String british = texts[1].equals(texts[2]) ? "" : texts[1];
                for (String text : new String[] {other(texts[0], code), british, other(texts[2], code)}) result.append('|').append(text);
            }
            result.append("\\n\"");
        }
        result.append(";\n\n    private Currencies() {}\n}\n");
        for (char c : result.toString().toCharArray()) System.out.print(c < 128 ? String.valueOf(c) : String.format("\\u%04x", (int) c));
    }
}
