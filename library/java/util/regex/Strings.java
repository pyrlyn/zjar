package java.util.regex;

/** The methods of `String` that take a regular expression. src/library.zig calls these. */
final class Strings {
    private Strings() {
    }

    static boolean matches(String text, String regex) {
        return Pattern.matches(regex, text);
    }

    static String replaceFirst(String text, String regex, String replacement) {
        return Pattern.compile(regex).matcher(text).replaceFirst(replacement);
    }

    static String replaceAll(String text, String regex, String replacement) {
        return Pattern.compile(regex).matcher(text).replaceAll(replacement);
    }

    static String[] split(String text, String regex, int limit) {
        char separator = separator(regex);
        if (separator == 0) return Pattern.compile(regex).split(text, limit);
        // The same parts without a Matcher.
        int count = 1, filled = 0, done = 0;
        for (int at; (limit <= 0 || count < limit) && (at = text.indexOf(separator, done)) >= 0; done = at + 1) {
            if (at > done) filled = count;
            count++;
        }
        if (count == 1) return new String[] {text};
        if (limit == 0 && done == text.length()) count = filled;
        String[] parts = new String[count];
        done = 0;
        for (int i = 0; i < count; i++) {
            int at = i == limit - 1 ? -1 : text.indexOf(separator, done);
            parts[i] = text.substring(done, at < 0 ? text.length() : at);
            done = at + 1;
        }
        return parts;
    }

    /** The one character that the pattern stands for, or 0. */
    private static char separator(String regex) {
        int length = regex.length();
        if (length == 0 || length > 2) return 0;
        char c = regex.charAt(length - 1);
        if (Character.isSurrogate(c)) return 0;
        if (length == 1) return ".$|()[{^?*+\\".indexOf(c) < 0 ? c : 0;
        return regex.charAt(0) == '\\' && c < 0x80 && !Character.isLetterOrDigit(c) ? c : 0;
    }
}
