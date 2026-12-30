package java.text;

import java.util.Comparator;
import java.util.Locale;

public abstract class Collator implements Comparator<Object>, Cloneable {
    public static final int PRIMARY = 0;
    public static final int SECONDARY = 1;
    public static final int TERTIARY = 2;
    public static final int IDENTICAL = 3;
    public static final int NO_DECOMPOSITION = 0;
    public static final int CANONICAL_DECOMPOSITION = 1;
    public static final int FULL_DECOMPOSITION = 2;

    private int strength = TERTIARY;
    private int decomposition = CANONICAL_DECOMPOSITION;

    protected Collator() {}

    public static synchronized Collator getInstance() {
        return getInstance(Locale.getDefault());
    }

    public static Collator getInstance(Locale desiredLocale) {
        return new RuleBasedCollator(find(desiredLocale));
    }

    public static synchronized Locale[] getAvailableLocales() {
        StringBuilder all = new StringBuilder();
        for (String names : CollationTable.LOCALES) all.append(names).append(' ');
        String[] names = all.toString().trim().split(" +");
        Locale[] locales = new Locale[names.length + 1];
        locales[0] = Locale.ROOT;
        for (int i = 0; i < names.length; i++) {
            // The table has the names that toString() gives.
            String[] parts = names[i].split("_", -1);
            String last = parts[parts.length - 1];
            Locale.Builder builder = new Locale.Builder();
            if (last.startsWith("#u-")) builder.setExtension('u', last.substring(3)); else if (last.startsWith("#")) builder.setScript(last.substring(1));
            String country = parts.length > 1 ? parts[1] : "";
            String variant = parts.length > 2 && !parts[2].startsWith("#") ? parts[2] : "";
            // These variants are too short for a builder.
            if (variant.isEmpty()) locales[i + 1] = builder.setLanguage(parts[0]).setRegion(country).build(); else locales[i + 1] = new Locale(parts[0], country, variant);
        }
        return locales;
    }

    /** The number of the order for the locale. */
    private static int find(Locale locale) {
        String language = locale.getLanguage();
        String country = locale.getCountry();
        String script = locale.getScript();
        int found = named(language + '_' + country + "_#" + script);
        if (found < 0) found = named(language + "__#" + script);
        if (found < 0) found = named(language + '_' + country);
        if (found < 0) found = named(language.equals("nn") ? "no" : language.equals("zh") && script.equals("Hant") && country.isEmpty() ? "zh_TW" : language);
        return Math.max(found, 0);
    }

    private static int named(String name) {
        for (int i = 0; i < CollationTable.LOCALES.length; i++) if ((' ' + CollationTable.LOCALES[i] + ' ').contains(' ' + name + ' ')) return i;
        return -1;
    }

    public abstract int compare(String source, String target);

    @Override
    public int compare(Object o1, Object o2) {
        return compare((String) o1, (String) o2);
    }

    public abstract CollationKey getCollationKey(String source);

    public boolean equals(String source, String target) {
        return compare(source, target) == 0;
    }

    public synchronized int getStrength() {
        return strength;
    }

    public synchronized void setStrength(int newStrength) {
        if (newStrength < PRIMARY || newStrength > IDENTICAL) throw new IllegalArgumentException("Incorrect comparison level.");
        strength = newStrength;
    }

    public synchronized int getDecomposition() {
        return decomposition;
    }

    public synchronized void setDecomposition(int decompositionMode) {
        if (decompositionMode < NO_DECOMPOSITION || decompositionMode > FULL_DECOMPOSITION) throw new IllegalArgumentException("Wrong decomposition mode.");
        decomposition = decompositionMode;
    }

    @Override
    public Object clone() {
        try {
            return super.clone();
        } catch (CloneNotSupportedException e) {
            throw new InternalError(e);
        }
    }

    @Override
    public boolean equals(Object that) {
        if (this == that) return true;
        if (that == null || getClass() != that.getClass()) return false;
        Collator other = (Collator) that;
        return strength == other.strength && decomposition == other.decomposition;
    }

    @Override
    public abstract int hashCode();
}
