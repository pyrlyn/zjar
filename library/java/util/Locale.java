package java.util;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.ObjectStreamField;
import java.io.Serializable;
import sun.util.resources.LocaleTable;
import sun.util.resources.Texts;

/** Look at {@link LocaleParts} for the rules of its parts. */
public final class Locale implements Cloneable, Serializable {
    private static final long serialVersionUID = 9149081749638150636L;

    public static final Locale ENGLISH = new Locale("en", "", "", "", null);
    public static final Locale FRENCH = new Locale("fr", "", "", "", null);
    public static final Locale GERMAN = new Locale("de", "", "", "", null);
    public static final Locale ITALIAN = new Locale("it", "", "", "", null);
    public static final Locale JAPANESE = new Locale("ja", "", "", "", null);
    public static final Locale KOREAN = new Locale("ko", "", "", "", null);
    public static final Locale CHINESE = new Locale("zh", "", "", "", null);
    public static final Locale SIMPLIFIED_CHINESE = new Locale("zh", "", "CN", "", null);
    public static final Locale TRADITIONAL_CHINESE = new Locale("zh", "", "TW", "", null);
    public static final Locale FRANCE = new Locale("fr", "", "FR", "", null);
    public static final Locale GERMANY = new Locale("de", "", "DE", "", null);
    public static final Locale ITALY = new Locale("it", "", "IT", "", null);
    public static final Locale JAPAN = new Locale("ja", "", "JP", "", null);
    public static final Locale KOREA = new Locale("ko", "", "KR", "", null);
    public static final Locale UK = new Locale("en", "", "GB", "", null);
    public static final Locale US = new Locale("en", "", "US", "", null);
    public static final Locale CANADA = new Locale("en", "", "CA", "", null);
    public static final Locale CANADA_FRENCH = new Locale("fr", "", "CA", "", null);
    public static final Locale ROOT = new Locale("", "", "", "", null);
    public static final Locale CHINA = SIMPLIFIED_CHINESE;
    public static final Locale PRC = SIMPLIFIED_CHINESE;
    public static final Locale TAIWAN = TRADITIONAL_CHINESE;
    public static final char PRIVATE_USE_EXTENSION = 'x';
    public static final char UNICODE_LOCALE_EXTENSION = 'u';

    /** Java takes the locale of the system, and this one when that has none. */
    private static Locale display = US, format = US;

    private String language, script, country, variant;
    /** Null if there are none. */
    LocaleExtensions extensions;

    /** The locales that the program made from a tag or parts, which are the same objects each time. */
    private static final class Known {
        static final HashMap<Locale, Locale> ALL = new HashMap<>();

        static {
            for (Locale one : new Locale[] {
                ENGLISH, FRENCH, GERMAN, ITALIAN, JAPANESE, KOREAN, CHINESE, SIMPLIFIED_CHINESE, TRADITIONAL_CHINESE, FRANCE, GERMANY,
                ITALY, JAPAN, KOREA, UK, US, CANADA, CANADA_FRENCH, ROOT
            }) ALL.put(one, one);
        }

        static synchronized Locale of(Locale locale) {
            Locale known = ALL.putIfAbsent(locale, locale);
            return known == null ? locale : known;
        }
    }

    private Locale(String language, String script, String country, String variant, LocaleExtensions extensions) {
        this.language = language;
        this.script = script;
        this.country = country;
        this.variant = variant;
        this.extensions = extensions;
    }

    public Locale(String language, String country, String variant) {
        if (language == null || country == null || variant == null) throw new NullPointerException();
        this.language = LocaleParts.language(language);
        this.script = "";
        this.country = LocaleParts.upper(country);
        this.variant = variant;
        this.extensions = LocaleExtensions.ofOld(this.language, this.country, variant);
    }

    public Locale(String language, String country) {
        this(language, country, "");
    }

    public Locale(String language) {
        this(language, "", "");
    }

    static Locale of(String language, String script, String country, String variant, LocaleExtensions extensions) {
        if (extensions == null && script.isEmpty()) extensions = LocaleExtensions.ofOld(language, country, variant);
        return Known.of(new Locale(language, script, country, variant, extensions));
    }

    public static Locale getDefault() {
        return display;
    }

    /** The one for `Formatter`. */
    static Locale forFormat() {
        return format;
    }

    public static Locale getDefault(Category category) {
        if (category == null) throw new NullPointerException();
        return category == Category.DISPLAY ? display : format;
    }

    public static synchronized void setDefault(Locale newLocale) {
        setDefault(Category.DISPLAY, newLocale);
        setDefault(Category.FORMAT, newLocale);
    }

    public static synchronized void setDefault(Category category, Locale newLocale) {
        if (category == null) throw new NullPointerException("Category cannot be NULL");
        if (newLocale == null) throw new NullPointerException("Can't set default locale to NULL");
        // `toUpperCase` and `toLowerCase` do not know it.
        if (CaseRules.has(newLocale)) Texts.stop("a default locale with other small and big letters:", newLocale);
        if (category == Category.DISPLAY) display = newLocale;
        else format = newLocale;
    }

    /** The ones whose numbers are known. */
    public static Locale[] getAvailableLocales() {
        String all = LocaleTable.LOCALES;
        ArrayList<Locale> locales = new ArrayList<>();
        for (int at = 1; at < all.length(); at = all.indexOf('\n', at) + 1) {
            String[] parts = all.substring(at, all.indexOf('|', at)).split("_", -1);
            boolean hasScript = parts[parts.length - 1].startsWith("#");
            int count = hasScript ? parts.length - 1 : parts.length;
            String script = hasScript ? parts[count].substring(1) : "";
            locales.add(of(parts[0], script, count > 1 ? parts[1] : "", count > 2 ? parts[2] : "", null));
        }
        // The table does not have the one with other digits.
        locales.add(new Locale("th", "TH", "TH"));
        return locales.toArray(new Locale[0]);
    }

    public static String[] getISOCountries() {
        return codes(LocaleTable.COUNTRIES, 0, 2, 5);
    }

    public static Set<String> getISOCountries(IsoCountryCode type) {
        Objects.requireNonNull(type);
        return type.all();
    }

    public static String[] getISOLanguages() {
        return codes(LocaleTable.LANGUAGES, 0, 2, 5);
    }

    private static String[] codes(String table, int from, int length, int step) {
        String[] codes = new String[table.length() / step];
        for (int i = 0; i < codes.length; i++) codes[i] = table.substring(i * step + from, i * step + from + length);
        return codes;
    }

    public String getLanguage() {
        return language;
    }

    public String getScript() {
        return script;
    }

    public String getCountry() {
        return country;
    }

    public String getVariant() {
        return variant;
    }

    public boolean hasExtensions() {
        return extensions != null;
    }

    public Locale stripExtensions() {
        return extensions == null ? this : of(language, script, country, variant, null);
    }

    public String getExtension(char key) {
        if (!LocaleParts.isExtensionKey(key)) throw new IllegalArgumentException("Ill-formed extension key: " + key);
        return extensions == null ? null : extensions.values.get(Character.toLowerCase(key));
    }

    public Set<Character> getExtensionKeys() {
        return extensions == null ? Collections.emptySet() : Collections.unmodifiableSet(extensions.values.keySet());
    }

    public Set<String> getUnicodeLocaleAttributes() {
        return extensions == null ? Collections.emptySet() : Collections.unmodifiableSet(extensions.attributes);
    }

    public String getUnicodeLocaleType(String key) {
        if (LocaleParts.length(key) != 2 || !LocaleParts.isAlphanumeric(key)) throw new IllegalArgumentException("Ill-formed Unicode locale key: " + key);
        return extensions == null ? null : extensions.keywords.get(LocaleParts.lower(key));
    }

    public Set<String> getUnicodeLocaleKeys() {
        return extensions == null ? Collections.emptySet() : Collections.unmodifiableSet(extensions.keywords.keySet());
    }

    public final String toString() {
        boolean known = !language.isEmpty() || !country.isEmpty();
        boolean more = !script.isEmpty() || extensions != null;
        if (!known) return "";
        StringBuilder text = new StringBuilder(language);
        if (!country.isEmpty() || !language.isEmpty() && (!variant.isEmpty() || more)) text.append('_').append(country);
        if (!variant.isEmpty()) text.append('_').append(variant);
        if (more) text.append("_#").append(script);
        if (extensions != null) {
            if (!script.isEmpty()) text.append('_');
            text.append(extensions.text);
        }
        return text.toString();
    }

    public String toLanguageTag() {
        return LocaleParts.tag(this, extensions);
    }

    public static Locale forLanguageTag(String languageTag) {
        LocaleParts parts = new LocaleParts();
        parts.parse(languageTag, false);
        return parts.make();
    }

    private static String third(String table, String code) {
        for (int i = 0; i < table.length(); i += 5) if (table.startsWith(code, i)) return table.substring(i + 2, i + 5);
        return null;
    }

    public String getISO3Language() throws MissingResourceException {
        if (language.length() == 3) return language;
        if (language.isEmpty()) return "";
        String found = language.length() == 2 ? third(LocaleTable.LANGUAGES, language) : null;
        if (found == null) throw new MissingResourceException("Couldn't find 3-letter language code for " + language, "FormatData_" + this, "ShortLanguage");
        return found;
    }

    public String getISO3Country() throws MissingResourceException {
        if (country.isEmpty()) return "";
        String found = country.length() == 2 ? third(LocaleTable.COUNTRIES, country) : null;
        if (found == null) throw new MissingResourceException("Couldn't find 3-letter country code for " + country, "FormatData_" + this, "ShortCountry");
        return found;
    }

    public final String getDisplayLanguage() {
        return getDisplayLanguage(display);
    }

    public String getDisplayLanguage(Locale inLocale) {
        return named(language, "", inLocale);
    }

    public String getDisplayScript() {
        return getDisplayScript(display);
    }

    public String getDisplayScript(Locale inLocale) {
        return named(script, "", inLocale);
    }

    public final String getDisplayCountry() {
        return getDisplayCountry(display);
    }

    public String getDisplayCountry(Locale inLocale) {
        return named(country, "", inLocale);
    }

    /** The name for the code in the table, or the code. */
    private static String named(String code, String kind, Locale in) {
        Texts.need(Objects.requireNonNull(in));
        if (code.isEmpty()) return "";
        String other = in.getLanguage().isEmpty() ? "=" : in.getCountry().equals("GB") ? "GB=" : null, name = other == null ? null : LocaleTable.name(other + kind + code);
        if (name == null) name = LocaleTable.name(kind + code);
        return name == null ? code : name;
    }

    public final String getDisplayVariant() {
        return getDisplayVariant(display);
    }

    public String getDisplayVariant(Locale inLocale) {
        String[] names = variants(inLocale);
        return String.join(", ", names);
    }

    private String[] variants(Locale in) {
        Texts.need(Objects.requireNonNull(in));
        if (variant.isEmpty()) return new String[0];
        StringTokenizer parts = new StringTokenizer(variant, "_");
        String[] names = new String[parts.countTokens()];
        for (int i = 0; i < names.length; i++) names[i] = named(parts.nextToken(), "%", in);
        return names;
    }

    public final String getDisplayName() {
        return getDisplayName(display);
    }

    public String getDisplayName(Locale inLocale) {
        Texts.need(inLocale);
        if (extensions != null && extensions.values.containsKey('u')) Texts.stop("the name of the locale", this);
        ArrayList<String> names = new ArrayList<>();
        if (!language.isEmpty()) names.add(named(language, "", inLocale));
        if (!script.isEmpty()) names.add(getDisplayScript(inLocale));
        if (!country.isEmpty()) names.add(getDisplayCountry(inLocale));
        Collections.addAll(names, variants(inLocale));
        if (names.size() < 2) return names.isEmpty() ? "" : names.get(0);
        return names.get(0) + " (" + String.join(", ", names.subList(1, names.size())) + ")";
    }

    public Object clone() {
        try {
            return super.clone();
        } catch (CloneNotSupportedException e) {
            throw new InternalError(e);
        }
    }

    public int hashCode() {
        int hash = ((language.hashCode() * 31 + script.hashCode()) * 31 + country.hashCode()) * 31 + variant.hashCode();
        return extensions == null ? hash : hash ^ extensions.text.hashCode();
    }

    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (!(obj instanceof Locale)) return false;
        Locale other = (Locale) obj;
        return language.equals(other.language) && country.equals(other.country) && variant.equals(other.variant) && script.equals(other.script)
            && (extensions == null ? other.extensions == null : other.extensions != null && extensions.text.equals(other.extensions.text));
    }

    public enum Category {
        DISPLAY,
        FORMAT
    }

    public static enum IsoCountryCode {
        PART1_ALPHA2 {
            Set<String> all() {
                return Set.of(getISOCountries());
            }
        },
        PART1_ALPHA3 {
            Set<String> all() {
                return Set.of(codes(LocaleTable.COUNTRIES, 2, 3, 5));
            }
        },
        PART3 {
            Set<String> all() {
                return Set.of(codes(LocaleTable.FORMER_COUNTRIES, 0, 4, 4));
            }
        };

        abstract Set<String> all();
    }

    public static List<Locale> filter(List<LanguageRange> priorityList, Collection<Locale> locales, FilteringMode mode) {
        return LanguageRanges.filter(priorityList, locales, mode);
    }

    public static List<Locale> filter(List<LanguageRange> priorityList, Collection<Locale> locales) {
        return filter(priorityList, locales, FilteringMode.AUTOSELECT_FILTERING);
    }

    public static List<String> filterTags(List<LanguageRange> priorityList, Collection<String> tags, FilteringMode mode) {
        return LanguageRanges.filterTags(priorityList, tags, mode);
    }

    public static List<String> filterTags(List<LanguageRange> priorityList, Collection<String> tags) {
        return filterTags(priorityList, tags, FilteringMode.AUTOSELECT_FILTERING);
    }

    public static Locale lookup(List<LanguageRange> priorityList, Collection<Locale> locales) {
        return LanguageRanges.lookup(priorityList, locales);
    }

    public static String lookupTag(List<LanguageRange> priorityList, Collection<String> tags) {
        return LanguageRanges.lookupTag(priorityList, tags);
    }

    public static enum FilteringMode {
        AUTOSELECT_FILTERING, EXTENDED_FILTERING, IGNORE_EXTENDED_RANGES, MAP_EXTENDED_RANGES, REJECT_EXTENDED_RANGES
    }

    public static final class LanguageRange {
        public static final double MAX_WEIGHT = 1.0;
        public static final double MIN_WEIGHT = 0.0;

        private final String range;
        private final double weight;

        public LanguageRange(String range) {
            this(range, MAX_WEIGHT);
        }

        public LanguageRange(String range, double weight) {
            if (range == null) throw new NullPointerException();
            if (weight < MIN_WEIGHT || weight > MAX_WEIGHT) throw new IllegalArgumentException("weight=" + weight);
            range = range.toLowerCase(ROOT);
            String[] parts = range.split("-");
            boolean good = isPart(parts[0], false) && !range.endsWith("-");
            for (int i = 1; i < parts.length; i++) good &= isPart(parts[i], true);
            if (!good) throw new IllegalArgumentException("range=" + range);
            this.range = range;
            this.weight = weight;
        }

        private static boolean isPart(String part, boolean digits) {
            if (part.equals("*")) return true;
            if (part.isEmpty() || part.length() > 8) return false;
            for (int i = 0; i < part.length(); i++) {
                char one = part.charAt(i);
                if (!(one >= 'a' && one <= 'z' || digits && one >= '0' && one <= '9')) return false;
            }
            return true;
        }

        public String getRange() {
            return range;
        }

        public double getWeight() {
            return weight;
        }

        public static List<LanguageRange> parse(String ranges) {
            return LanguageRanges.parse(ranges);
        }

        public static List<LanguageRange> parse(String ranges, Map<String, List<String>> map) {
            return mapEquivalents(parse(ranges), map);
        }

        public static List<LanguageRange> mapEquivalents(List<LanguageRange> priorityList, Map<String, List<String>> map) {
            return LanguageRanges.mapEquivalents(priorityList, map);
        }

        @Override
        public int hashCode() {
            return 37 * (37 * 17 + range.hashCode()) + Double.hashCode(weight);
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof LanguageRange)) return false;
            LanguageRange other = (LanguageRange) obj;
            return range.equals(other.range) && weight == other.weight;
        }

        @Override
        public String toString() {
            return weight == MAX_WEIGHT ? range : range + ";q=" + weight;
        }
    }

    public static final class Builder {
        private final LocaleParts parts = new LocaleParts();

        public Builder() {}

        public Builder setLocale(Locale locale) {
            parts.set(locale, locale.extensions);
            return this;
        }

        public Builder setLanguageTag(String languageTag) {
            parts.parse(languageTag, true);
            return this;
        }

        public Builder setLanguage(String language) {
            parts.setLanguage(language);
            return this;
        }

        public Builder setScript(String script) {
            parts.setScript(script);
            return this;
        }

        public Builder setRegion(String region) {
            parts.setRegion(region);
            return this;
        }

        public Builder setVariant(String variant) {
            parts.setVariant(variant);
            return this;
        }

        public Builder setExtension(char key, String value) {
            parts.setExtension(key, value);
            return this;
        }

        public Builder setUnicodeLocaleKeyword(String key, String type) {
            parts.setKeyword(key, type);
            return this;
        }

        public Builder addUnicodeLocaleAttribute(String attribute) {
            parts.attribute(attribute, true);
            return this;
        }

        public Builder removeUnicodeLocaleAttribute(String attribute) {
            parts.attribute(attribute, false);
            return this;
        }

        public Builder clear() {
            parts.clear();
            return this;
        }

        public Builder clearExtensions() {
            parts.clearExtensions();
            return this;
        }

        public Locale build() {
            return parts.make();
        }
    }

    private static final ObjectStreamField[] serialPersistentFields = {
        new ObjectStreamField("language", String.class), new ObjectStreamField("country", String.class), new ObjectStreamField("variant", String.class),
        new ObjectStreamField("hashcode", int.class), new ObjectStreamField("script", String.class), new ObjectStreamField("extensions", String.class)
    };

    private void writeObject(ObjectOutputStream s) throws IOException {
        ObjectOutputStream.PutField fields = s.putFields();
        // Java has only one text of each kind, so the stream has it once.
        fields.put("language", language.intern());
        fields.put("script", script.intern());
        fields.put("country", country.intern());
        fields.put("variant", variant.intern());
        fields.put("extensions", extensions == null ? "" : extensions.text);
        fields.put("hashcode", -1);
        s.writeFields();
    }

    private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
        ObjectInputStream.GetField fields = s.readFields();
        language = LocaleParts.language((String) fields.get("language", ""));
        script = LocaleParts.title((String) fields.get("script", ""));
        country = LocaleParts.upper((String) fields.get("country", ""));
        variant = (String) fields.get("variant", "");
        String text = (String) fields.get("extensions", "");
        if (!text.isEmpty()) extensions = LocaleParts.extensions(text);
    }

    private Object readResolve() {
        return of(language, script, country, variant, extensions);
    }
}
