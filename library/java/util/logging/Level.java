package java.util.logging;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.MissingResourceException;
import java.util.ResourceBundle;
import sun.util.resources.Texts;

public class Level implements Serializable {
    private static final long serialVersionUID = -8176160795706313070L;

    private static final String BUNDLE = "sun.util.logging.resources.logging";
    /** In these languages Java has other names. */
    private static final String TRANSLATED = " de es fr it ja ko sv zh ";

    /** All levels there are, the first ones first. */
    private static final List<Level> known = new ArrayList<>();

    public static final Level OFF = new Level("OFF", Integer.MAX_VALUE, BUNDLE, null);
    public static final Level SEVERE = new Level("SEVERE", 1000, BUNDLE, null);
    public static final Level WARNING = new Level("WARNING", 900, BUNDLE, null);
    public static final Level INFO = new Level("INFO", 800, BUNDLE, null);
    public static final Level CONFIG = new Level("CONFIG", 700, BUNDLE, null);
    public static final Level FINE = new Level("FINE", 500, BUNDLE, null);
    public static final Level FINER = new Level("FINER", 400, BUNDLE, null);
    public static final Level FINEST = new Level("FINEST", 300, BUNDLE, null);
    public static final Level ALL = new Level("ALL", Integer.MIN_VALUE, BUNDLE, null);

    private final String name;
    private final int value;
    private final String resourceBundleName;
    private final transient Words words;

    protected Level(String name, int value) {
        this(name, value, null, null);
    }

    protected Level(String name, int value, String resourceBundleName) {
        this(name, value, resourceBundleName, resourceBundleName == null ? null : new Words.Named(resourceBundleName));
    }

    private Level(String name, int value, String resourceBundleName, Words words) {
        if (name == null) throw new NullPointerException();
        this.name = name;
        this.value = value;
        this.resourceBundleName = resourceBundleName;
        this.words = words;
        synchronized (known) {
            known.add(this);
        }
    }

    public String getResourceBundleName() {
        return resourceBundleName;
    }

    public String getName() {
        return name;
    }

    public String getLocalizedName() {
        if (words != null) {
            ResourceBundle bundle = words.bundle();
            if (bundle == null) return name;
            try {
                return bundle.getString(name);
            } catch (MissingResourceException | ClassCastException e) {
                return name;
            }
        }
        if (resourceBundleName != null) {
            Locale locale = Locale.getDefault();
            String language = locale.getLanguage();
            if (!language.isEmpty() && TRANSLATED.contains(' ' + language + ' ') || language.equals("pt") && locale.getCountry().equals("BR")) Texts.stop("the names of levels in the locale", locale);
        }
        return name;
    }

    @Override
    public final String toString() {
        return name;
    }

    public final int intValue() {
        return value;
    }

    /** Null if the text is neither a name nor a number. */
    static Level find(String name) {
        synchronized (known) {
            for (Level level : known) if (name.equals(level.name)) return level;
            try {
                int value = Integer.parseInt(name);
                for (Level level : known) if (level.value == value) return level;
                return new Level(name, value);
            } catch (NumberFormatException e) {
                for (Level level : known) if (name.equals(level.getLocalizedName())) return level;
                return null;
            }
        }
    }

    public static synchronized Level parse(String name) throws IllegalArgumentException {
        name.length();
        Level level = find(name);
        if (level == null) throw new IllegalArgumentException("Bad level \"" + name + "\"");
        return level;
    }

    @Override
    public boolean equals(Object ox) {
        return ox instanceof Level && ((Level) ox).value == value;
    }

    @Override
    public int hashCode() {
        return value;
    }
}
