package java.util;

import sun.util.resources.Texts;

/** The languages where some letters have other cases (SpecialCasing.txt of Unicode). `String` calls these methods. */
final class CaseRules {
    /** The dot above. */
    private static final char DOT = 0x307;
    private static final char BIG_I_WITH_DOT = 0x130, SMALL_I_WITHOUT_DOT = 0x131;

    private CaseRules() {}

    static boolean has(Locale locale) {
        return isTurkish(locale) || isLithuanian(locale);
    }

    private static boolean isTurkish(Locale locale) {
        return locale.getLanguage().equals("tr") || locale.getLanguage().equals("az");
    }

    private static boolean isLithuanian(Locale locale) {
        return locale.getLanguage().equals("lt");
    }

    static String toUpperCase(String text, Locale locale) {
        if (isTurkish(locale)) text = text.replace('i', BIG_I_WITH_DOT);
        // A letter with a dot loses it, also one that is a character of its own.
        else if (isLithuanian(locale) && text.indexOf(DOT) >= 0) Texts.stop("a dot above a letter in the locale", locale);
        return text.toUpperCase();
    }

    static String toLowerCase(String text, Locale locale) {
        if (isTurkish(locale)) text = small(text, locale);
        else if (isLithuanian(locale)) text = withDots(text, locale);
        return text.toLowerCase();
    }

    private static boolean isMark(char c) {
        int type = Character.getType(c);
        return type == Character.NON_SPACING_MARK || type == Character.COMBINING_SPACING_MARK || type == Character.ENCLOSING_MARK || Character.isLowSurrogate(c) || Character.isHighSurrogate(c);
    }

    private static String small(String text, Locale locale) {
        if (text.indexOf('I') < 0 && text.indexOf(BIG_I_WITH_DOT) < 0) return text;
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == BIG_I_WITH_DOT) {
                result.append('i');
            } else if (c != 'I') {
                result.append(c);
            } else if (i + 1 < text.length() && text.charAt(i + 1) == DOT) {
                result.append('i');
                i++;
            } else {
                // Some marks may stand between it and its dot.
                for (int j = i + 1; j < text.length() && isMark(text.charAt(j)); j++) if (text.charAt(j) == DOT) Texts.stop("a dot after other marks in the locale", locale);
                result.append(SMALL_I_WITHOUT_DOT);
            }
        }
        return result.toString();
    }

    /** `i` and `j` keep their dot under an accent. */
    private static String withDots(String text, Locale locale) {
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            int accent = "\u00cc\u00cd\u0128".indexOf(c);
            if (accent >= 0) {
                result.append('i').append(DOT).append("\u0300\u0301\u0303".charAt(accent));
                continue;
            }
            result.append(c);
            if ((c == 'I' || c == 'J' || c == '\u012e') && i + 1 < text.length() && isMark(text.charAt(i + 1))) Texts.stop("a mark on a letter in the locale", locale);
        }
        return result.toString();
    }
}
