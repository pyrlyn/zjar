package com.example;

import java.util.Locale;

/** Small and big letters in Turkish, Azerbaijani and Lithuanian (SpecialCasing.txt of Unicode). */
public final class Main {
    private static void print(String text) {
        StringBuilder out = new StringBuilder();
        for (char c : text.toCharArray()) out.append(c < 127 ? String.valueOf(c) : "\\u" + Integer.toHexString(c));
        System.out.println(out);
    }

    public static void main(String[] args) {
        String[] texts = {"", "title", "TITLE", "Istanbul \u0130zmir \u0131\u0131", "I\u0307x", "II\u0307I", "i\u0307", "\u00cc\u00cd\u0128", "stra\u00dfe \ufb01", "\u03a3\u0391\u03a3", "\ud801\udc00I", "J\u012e", "\u00ec\u00ed\u0129", "I \u0307"};
        for (String tag : new String[] {"tr", "az", "lt", "en", "und", "tr-TR", "de", "el"}) {
            Locale locale = Locale.forLanguageTag(tag);
            for (String text : texts) {
                // What zjar does not know of Lithuanian.
                if (tag.equals("lt") && text.indexOf('\u0307') >= 0) continue;
                print(tag + " " + text + " " + text.toLowerCase(locale) + " " + text.toUpperCase(locale));
            }
        }
        for (int i = 0; i < 2; i++) {
            try {
                print(i == 0 ? "a".toLowerCase(null) : "a".toUpperCase(null));
            } catch (NullPointerException e) {
                print("null");
            }
        }
    }
}
