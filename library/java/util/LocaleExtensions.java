package java.util;

/** What a locale has after its variant. It does not change. */
final class LocaleExtensions {
    /** By their letters. */
    final TreeMap<Character, String> values;
    /** What the value of `u` has. */
    final TreeSet<String> attributes;
    final TreeMap<String, String> keywords;
    /** As in a language tag. */
    final String text;

    /** There is one at least. */
    LocaleExtensions(TreeMap<Character, String> values, TreeSet<String> attributes, TreeMap<String, String> keywords) {
        this.values = values;
        this.attributes = attributes;
        this.keywords = keywords;
        StringBuilder all = new StringBuilder(), own = new StringBuilder();
        for (Map.Entry<Character, String> one : values.entrySet()) {
            StringBuilder to = one.getKey() == 'x' ? own : all;
            if (to.length() > 0) to.append('-');
            to.append(one.getKey().charValue()).append('-').append(one.getValue());
        }
        if (own.length() > 0 && all.length() > 0) all.append('-');
        text = all.append(own).toString();
    }

    /** What `u` has as a value for these. Empty if there are none. */
    static String unicode(TreeSet<String> attributes, TreeMap<String, String> keywords) {
        StringBuilder text = new StringBuilder();
        for (String one : attributes) text.append('-').append(one);
        for (Map.Entry<String, String> one : keywords.entrySet()) {
            text.append('-').append(one.getKey());
            if (!one.getValue().isEmpty()) text.append('-').append(one.getValue());
        }
        return text.length() == 0 ? "" : text.substring(1);
    }

    /** Two locales have some that programs before Java 7 could not write. */
    static LocaleExtensions ofOld(String language, String country, String variant) {
        String key, type;
        if (language.equals("ja") && country.equals("JP") && variant.equals("JP")) {
            key = "ca";
            type = "japanese";
        } else if (language.equals("th") && country.equals("TH") && variant.equals("TH")) {
            key = "nu";
            type = "thai";
        } else {
            return null;
        }
        TreeMap<Character, String> values = new TreeMap<>();
        TreeMap<String, String> keywords = new TreeMap<>();
        keywords.put(key, type);
        values.put('u', key + '-' + type);
        return new LocaleExtensions(values, new TreeSet<>(), keywords);
    }
}
