package java.util;

/** The rules for the parts of a language tag (RFC 5646), and what `Locale.Builder` has so far. */
final class LocaleParts {
    /** Tags from before the rules, in small letters, and what they are now. */
    private static final String[] OLD = {
        "art-lojban", "jbo", "cel-gaulish", "xtg-x-cel-gaulish", "en-gb-oed", "en-GB-x-oed", "i-ami", "ami", "i-bnn", "bnn", "i-default", "en-x-i-default",
        "i-enochian", "und-x-i-enochian", "i-hak", "hak", "i-klingon", "tlh", "i-lux", "lb", "i-mingo", "see-x-i-mingo", "i-navajo", "nv", "i-pwn", "pwn",
        "i-tao", "tao", "i-tay", "tay", "i-tsu", "tsu", "no-bok", "nb", "no-nyn", "nn", "sgn-be-fr", "sfb", "sgn-be-nl", "vgt", "sgn-ch-de", "sgg",
        "zh-guoyu", "cmn", "zh-hakka", "hak", "zh-min", "nan-x-zh-min", "zh-min-nan", "nan", "zh-xiang", "hsn"
    };
    /** After this part of the private ones comes a variant that is none by the rules. */
    private static final String VARIANT = "lvariant";

    private String language = "", script = "", region = "", variant = "";
    private final TreeMap<Character, String> extensions = new TreeMap<>();
    private final TreeSet<String> attributes = new TreeSet<>();
    private final TreeMap<String, String> keywords = new TreeMap<>();

    static String lower(String text) {
        return text.toLowerCase();
    }

    /** Only letters of ASCII. */
    static String upper(String text) {
        StringBuilder result = new StringBuilder(text);
        for (int i = 0; i < text.length(); i++) if (text.charAt(i) >= 'a' && text.charAt(i) <= 'z') result.setCharAt(i, (char) (text.charAt(i) - 32));
        return result.toString();
    }

    private static String lowerAscii(String text) {
        StringBuilder result = new StringBuilder(text);
        for (int i = 0; i < text.length(); i++) if (text.charAt(i) >= 'A' && text.charAt(i) <= 'Z') result.setCharAt(i, (char) (text.charAt(i) + 32));
        return result.toString();
    }

    /** With the new code of three languages. */
    static String language(String text) {
        String code = lowerAscii(text);
        switch (code) {
            case "iw": return "he";
            case "in": return "id";
            case "ji": return "yi";
            default: return code;
        }
    }

    private static boolean isLetter(char c) {
        return c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z';
    }

    private static boolean isDigit(char c) {
        return c >= '0' && c <= '9';
    }

    private static boolean isAlphabetic(String text) {
        for (int i = 0; i < text.length(); i++) if (!isLetter(text.charAt(i))) return false;
        return true;
    }

    /** Java's message for null has this name. */
    static int length(String s) {
        return s.length();
    }

    static boolean isAlphanumeric(String text) {
        for (int i = 0; i < text.length(); i++) if (!isLetter(text.charAt(i)) && !isDigit(text.charAt(i))) return false;
        return true;
    }

    private static boolean isLanguage(String text) {
        return text.length() >= 2 && text.length() <= 8 && isAlphabetic(text);
    }

    private static boolean isScript(String text) {
        return text.length() == 4 && isAlphabetic(text);
    }

    private static boolean isRegion(String text) {
        return text.length() == 2 && isAlphabetic(text) || text.length() == 3 && isDigit(text.charAt(0)) && isDigit(text.charAt(1)) && isDigit(text.charAt(2));
    }

    private static boolean isVariant(String text) {
        return isAlphanumeric(text) && (text.length() >= 5 && text.length() <= 8 || text.length() == 4 && isDigit(text.charAt(0)));
    }

    private static boolean isSingleton(String text) {
        return text.length() == 1 && isLetter(text.charAt(0)) && (text.charAt(0) | 32) != 'x';
    }

    /** Of the value of an extension with this letter. */
    private static boolean isPart(char key, String text) {
        return text.length() >= (key == 'x' ? 1 : 2) && text.length() <= 8 && isAlphanumeric(text);
    }

    static boolean isExtensionKey(char key) {
        return isLetter(key);
    }

    static String title(String text) {
        String small = lowerAscii(text);
        return small.isEmpty() ? small : upper(small.substring(0, 1)) + small.substring(1);
    }

    void clear() {
        language = "";
        script = "";
        region = "";
        variant = "";
        clearExtensions();
    }

    void clearExtensions() {
        extensions.clear();
        attributes.clear();
        keywords.clear();
    }

    private static boolean isNone(String text) {
        return text == null || text.isEmpty();
    }

    private static IllformedLocaleException wrong(String what, String text, int at) {
        return new IllformedLocaleException("Ill-formed " + what + ": " + text, at);
    }

    void setLanguage(String text) {
        if (isNone(text)) {
            language = "";
            return;
        }
        if (!isLanguage(text)) throw wrong("language", text, 0);
        language = text;
    }

    void setScript(String text) {
        if (isNone(text)) {
            script = "";
            return;
        }
        if (!isScript(text)) throw wrong("script", text, 0);
        script = text;
    }

    void setRegion(String text) {
        if (isNone(text)) {
            region = "";
            return;
        }
        if (!isRegion(text)) throw wrong("region", text, 0);
        region = text;
    }

    /** The parts with `_` between them, or fails. */
    private static String variantOf(String text) {
        String all = text.replace('-', '_');
        int at = wrongVariant(all);
        if (at >= 0) throw wrong("variant", text, at);
        return all;
    }

    /** Where the first part is that is none by the rules, or -1. */
    private static int wrongVariant(String text) {
        for (int from = 0;;) {
            int end = text.indexOf('_', from);
            if (!isVariant(text.substring(from, end < 0 ? text.length() : end))) return from;
            if (end < 0) return -1;
            from = end + 1;
        }
    }

    void setVariant(String text) {
        variant = isNone(text) ? "" : variantOf(text);
    }

    void setExtension(char key, String value) {
        if (!isExtensionKey(key)) throw wrong("extension key", String.valueOf(key), 0);
        char letter = Character.toLowerCase(key);
        if (isNone(value)) {
            if (letter == 'u') {
                attributes.clear();
                keywords.clear();
            } else {
                extensions.remove(letter);
            }
            return;
        }
        String all = value.replace('_', '-');
        for (int from = 0; from <= all.length();) {
            int end = all.indexOf('-', from);
            if (end < 0) end = all.length();
            if (!isPart(letter, all.substring(from, end))) throw wrong("extension value", all.substring(from, end), from);
            from = end + 1;
        }
        if (letter == 'u') setUnicode(all);
        else extensions.put(letter, all);
    }

    private void setUnicode(String value) {
        attributes.clear();
        keywords.clear();
        String key = null;
        StringBuilder type = new StringBuilder();
        boolean known = false;
        for (String part : value.split("-")) {
            String small = lowerAscii(part);
            if (part.length() == 2) {
                if (key != null && !known) keywords.put(key, type.toString());
                key = small;
                known = keywords.containsKey(small);
                type.setLength(0);
            } else if (key == null) {
                attributes.add(small);
            } else {
                if (type.length() > 0) type.append('-');
                type.append(small);
            }
        }
        if (key != null && !known) keywords.put(key, type.toString());
    }

    void setKeyword(String key, String type) {
        if (length(key) != 2 || !isAlphanumeric(key)) throw wrong("Unicode locale keyword key", key, 0);
        String small = lowerAscii(key);
        if (type == null) {
            keywords.remove(small);
            return;
        }
        String all = type.replace('_', '-');
        if (!all.isEmpty()) {
            for (int from = 0; from <= all.length();) {
                int end = all.indexOf('-', from);
                if (end < 0) end = all.length();
                if (end - from < 3 || end - from > 8 || !isAlphanumeric(all.substring(from, end))) throw wrong("Unicode locale keyword type", type, from);
                from = end + 1;
            }
        }
        keywords.put(small, lowerAscii(all));
    }

    void attribute(String text, boolean there) {
        if (length(text) < 3 || text.length() > 8 || !isAlphanumeric(text)) throw wrong("Unicode locale attribute", text, 0);
        if (there) attributes.add(lowerAscii(text));
        else attributes.remove(lowerAscii(text));
    }

    void set(Locale locale, LocaleExtensions its) {
        String ofLanguage = locale.getLanguage(), ofScript = locale.getScript(), ofRegion = locale.getCountry(), ofVariant = locale.getVariant();
        if (ofLanguage.equals("ja") && ofRegion.equals("JP") && ofVariant.equals("JP") || ofLanguage.equals("th") && ofRegion.equals("TH") && ofVariant.equals("TH")) {
            ofVariant = "";
        } else if (ofLanguage.equals("no") && ofRegion.equals("NO") && ofVariant.equals("NY")) {
            ofLanguage = "nn";
            ofVariant = "";
        }
        if (!ofLanguage.isEmpty() && !isLanguage(ofLanguage)) throw wrong("language", ofLanguage, 0);
        if (!ofScript.isEmpty() && !isScript(ofScript)) throw wrong("script", ofScript, 0);
        if (!ofRegion.isEmpty() && !isRegion(ofRegion)) throw wrong("region", ofRegion, 0);
        if (!ofVariant.isEmpty()) ofVariant = variantOf(ofVariant);
        clear();
        language = ofLanguage;
        script = ofScript;
        region = ofRegion;
        variant = ofVariant;
        if (its == null) return;
        extensions.putAll(its.values);
        extensions.remove('u');
        attributes.addAll(its.attributes);
        keywords.putAll(its.keywords);
    }

    private void addExtensions(Tag parts) {
        while (parts.is() && isSingleton(parts.part)) {
            char key = Character.toLowerCase(parts.part.charAt(0));
            String value = parts.value('e');
            if (value == null) break;
            if (key == 'u') {
                if (attributes.isEmpty() && keywords.isEmpty()) setUnicode(value);
            } else {
                extensions.putIfAbsent(key, value);
            }
        }
    }

    private void addOwn(Tag parts) {
        if (!parts.is() || !parts.part.equalsIgnoreCase("x")) return;
        String value = parts.value('x');
        if (value != null) extensions.put('x', value);
    }

    /** Takes the parts of a tag until one that is wrong, or fails there. */
    void parse(String tag, boolean strict) {
        length(tag);
        String known = lowerAscii(tag);
        for (int i = 0; i < OLD.length; i += 2) {
            if (!OLD[i].equals(known)) continue;
            tag = OLD[i + 1];
            break;
        }
        clear();
        Tag parts = new Tag(tag);
        if (parts.is() && isLanguage(parts.part)) {
            language = parts.part;
            parts.next();
            // Up to three languages in it. The first one is the language then.
            for (int i = 0; i < 3 && parts.is() && parts.part.length() == 3 && isAlphabetic(parts.part); i++) {
                if (i == 0) language = parts.part;
                parts.next();
            }
            if (parts.is() && isScript(parts.part)) {
                script = parts.part;
                parts.next();
            }
            if (parts.is() && isRegion(parts.part)) {
                region = parts.part;
                parts.next();
            }
            while (parts.is() && isVariant(parts.part)) {
                variant += variant.isEmpty() ? parts.part : '_' + parts.part;
                parts.next();
            }
            addExtensions(parts);
        }
        addOwn(parts);
        if (language.equalsIgnoreCase("und")) language = "";
        if (!strict || parts.isDone()) return;
        clear();
        throw new IllformedLocaleException(parts.wrong != null ? parts.wrong : parts.part.isEmpty() ? "Empty subtag" : "Invalid subtag: " + parts.part, parts.at);
    }

    /** From the text that {@code LocaleExtensions} makes. */
    static LocaleExtensions extensions(String text) {
        LocaleParts all = new LocaleParts();
        Tag parts = new Tag(text);
        all.addExtensions(parts);
        all.addOwn(parts);
        if (!parts.isDone()) throw new IllformedLocaleException("Ill-formed extension subtags:" + text.substring(parts.at));
        return all.make().extensions;
    }

    private static final class Tag {
        private final String text;
        private int end;
        /** Of this part. */
        int at;
        String part, wrong;

        Tag(String text) {
            this.text = text;
            end = -1;
            next();
        }

        void next() {
            at = end + 1;
            if (at > text.length()) {
                part = "";
                return;
            }
            end = text.indexOf('-', at);
            if (end < 0) end = text.length();
            part = text.substring(at, end);
        }

        boolean isDone() {
            return at > text.length();
        }

        boolean is() {
            return !isDone() && wrong == null && !part.isEmpty();
        }

        /** What is after the letter. Null, and the letter stays, if nothing is. */
        String value(char kind) {
            int start = at;
            String letter = part;
            StringBuilder value = new StringBuilder();
            next();
            while (is() && isPart(kind, part)) {
                if (value.length() > 0) value.append('-');
                value.append(part);
                next();
            }
            if (value.length() > 0) return value.toString();
            wrong = kind == 'x' ? "Incomplete privateuse" : "Incomplete extension '" + letter + "'";
            at = start;
            part = letter;
            return null;
        }
    }

    Locale make() {
        TreeMap<Character, String> values = new TreeMap<>();
        for (Map.Entry<Character, String> one : extensions.entrySet()) if (one.getKey() != 'x') values.put(one.getKey(), lowerAscii(one.getValue()));
        String unicode = LocaleExtensions.unicode(attributes, keywords);
        if (!unicode.isEmpty()) values.put('u', unicode);
        String own = extensions.get('x'), all = variant;
        if (own != null) {
            String text = '-' + own + '-';
            int at = lowerAscii(text).indexOf('-' + VARIANT + '-');
            if (at >= 0 && at + VARIANT.length() + 2 < text.length()) {
                String more = own.substring(at + VARIANT.length() + 1).replace('-', '_');
                all = all.isEmpty() ? more : all + '_' + more;
                own = at == 0 ? null : own.substring(0, at - 1);
            }
            if (own != null) values.put('x', lowerAscii(own));
        }
        LocaleExtensions its = values.isEmpty() ? null : new LocaleExtensions(values, new TreeSet<>(attributes), new TreeMap<>(keywords));
        return Locale.of(language(language), script.isEmpty() ? "" : title(script), upper(region), all, its);
    }

    static String tag(Locale locale, LocaleExtensions extensions) {
        String language = locale.getLanguage(), script = locale.getScript(), region = locale.getCountry(), variant = locale.getVariant();
        if (language.equals("no") && region.equals("NO") && variant.equals("NY")) {
            language = "nn";
            variant = "";
        }
        StringBuilder tag = new StringBuilder();
        if (isScript(script)) tag.append('-').append(title(script));
        if (isRegion(region)) tag.append('-').append(upper(region));
        String own = null;
        StringTokenizer parts = new StringTokenizer(variant, "_");
        String part = null;
        while (parts.hasMoreTokens() && isVariant(part = parts.nextToken())) {
            tag.append('-').append(part);
            part = null;
        }
        if (part != null) {
            StringBuilder rest = new StringBuilder();
            while (part != null && isPart('x', part)) {
                rest.append('-').append(part);
                part = parts.hasMoreTokens() ? parts.nextToken() : null;
            }
            if (rest.length() > 0) own = VARIANT + rest;
        }
        if (extensions != null) {
            for (Map.Entry<Character, String> one : extensions.values.entrySet()) {
                if (one.getKey() == 'x') own = own == null ? one.getValue() : one.getValue() + '-' + own;
                else tag.append('-').append(one.getKey().charValue()).append('-').append(one.getValue());
            }
        }
        if (isLanguage(language)) tag.insert(0, language);
        else if (tag.length() > 0 || own == null) tag.insert(0, "und");
        if (own != null) tag.append(tag.length() == 0 ? "x-" : "-x-").append(own);
        return tag.toString();
    }
}
