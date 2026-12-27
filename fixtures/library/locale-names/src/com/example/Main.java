package com.example;

import java.util.*;

/** The names of countries, languages, scripts and variants in English and without a language. */
public final class Main {
    private static final Locale[] IN = {Locale.ROOT, Locale.UK, Locale.US, Locale.ENGLISH};

    private static void print(String text) {
        StringBuilder out = new StringBuilder();
        for (char c : text.toCharArray()) out.append(c < 127 ? String.valueOf(c) : "\\u" + Integer.toHexString(c));
        System.out.println(out);
    }

    public static void main(String[] args) {
        for (String code : Locale.getISOCountries()) {
            Locale locale = new Locale("", code);
            StringBuilder names = new StringBuilder(code);
            for (Locale in : IN) names.append('|').append(locale.getDisplayCountry(in));
            print(names + " " + locale.getISO3Country());
        }
        for (String code : Locale.getISOLanguages()) {
            Locale locale = new Locale(code);
            StringBuilder names = new StringBuilder(code);
            for (Locale in : IN) names.append('|').append(locale.getDisplayLanguage(in));
            print(names + " " + locale.getISO3Language());
        }
        // Java has them in another order.
        TreeMap<String, Locale> all = new TreeMap<>();
        for (Locale locale : Locale.getAvailableLocales()) all.put(locale.toString(), locale);
        for (Locale locale : all.values()) {
            if (!locale.getUnicodeLocaleKeys().isEmpty()) continue;
            for (Locale in : IN) print(locale + "|" + locale.getDisplayLanguage(in) + "|" + locale.getDisplayScript(in) + "|" + locale.getDisplayCountry(in) + "|" + locale.getDisplayVariant(in) + "|" + locale.getDisplayName(in));
        }
        for (String text : new String[] {"de_DE_POSIX", "sl_IT_NEDIS", "de__1996", "zz_ZZ_foo_bar", "__x", "_US_a", "en__a", "_001_", "de_419_", "_ZZ_", "en_EU_"}) {
            String[] parts = text.split("_", 3);
            Locale locale = new Locale(parts[0], parts[1], parts[2]);
            for (Locale in : IN) print(locale.getDisplayName(in) + "|" + locale.getDisplayVariant(in) + "|" + locale.getDisplayCountry(in));
        }
        for (String script : new String[] {"Hans", "Hant", "Latn", "Cyrl", "Arab", "Zzzz", "Jpan", "Abcd"}) {
            Locale locale = new Locale.Builder().setScript(script).build(), chinese = new Locale.Builder().setLanguage("zh").setScript(script).build();
            for (Locale in : IN) print(locale.getDisplayScript(in) + "|" + locale.getDisplayName(in) + "|" + chinese.getDisplayName(in));
        }
        print(Locale.FRANCE.getDisplayName() + Locale.FRANCE.getDisplayLanguage() + Locale.FRANCE.getDisplayCountry() + Locale.FRANCE.getDisplayScript() + Locale.FRANCE.getDisplayVariant());
        try {
            Locale.US.getDisplayName(null);
        } catch (NullPointerException e) {
            print("null");
        }
    }
}
