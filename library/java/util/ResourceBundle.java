package java.util;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.InvocationTargetException;
import java.util.concurrent.ConcurrentHashMap;
import jdk.internal.loader.ClassLoaders;

public abstract class ResourceBundle {
    /** What `getBundle` has found so far. */
    private static final ConcurrentHashMap<Key, ResourceBundle> found = new ConcurrentHashMap<>();

    protected ResourceBundle parent;
    private String baseName;
    private Locale locale;
    /** Which way of `Control` has made it. */
    private String format;
    private long loaded;
    /** When its `Control` wants to see it again. */
    private long ends = Long.MAX_VALUE;
    private volatile Set<String> keys;

    /** The name is null in the message of an exception. */
    private static final class Key {
        private final String name;
        private final Locale locale;
        private final ClassLoader loader;

        Key(String name, Locale locale, ClassLoader loader) {
            this.name = name;
            this.locale = locale;
            this.loader = loader;
        }

        public int hashCode() {
            return (this.name.hashCode() * 31 + locale.hashCode()) * 31 + loader.hashCode();
        }

        public boolean equals(Object other) {
            return other instanceof Key it && name.equals(it.name) && locale.equals(it.locale) && loader == it.loader;
        }
    }

    /** Stands for a bundle that is not there. */
    private static final class Missing extends ResourceBundle {
        protected Object handleGetObject(String key) {
            return null;
        }

        public Enumeration<String> getKeys() {
            return Collections.emptyEnumeration();
        }
    }

    public ResourceBundle() {}

    public String getBaseBundleName() {
        return baseName;
    }

    public Locale getLocale() {
        return locale;
    }

    protected void setParent(ResourceBundle parent) {
        this.parent = parent;
    }

    protected abstract Object handleGetObject(String key);

    public abstract Enumeration<String> getKeys();

    public final Object getObject(String key) {
        Object value = handleGetObject(key);
        if (value == null && parent != null) value = parent.getObject(key);
        if (value == null) {
            String own = getClass().getName();
            throw new MissingResourceException("Can't find resource for bundle " + own + ", key " + key, own, key);
        }
        return value;
    }

    public final String getString(String key) {
        return (String) getObject(key);
    }

    public final String[] getStringArray(String key) {
        return (String[]) getObject(key);
    }

    public boolean containsKey(String key) {
        if (key == null) throw new NullPointerException();
        return handleKeySet().contains(key) || parent != null && parent.containsKey(key);
    }

    public Set<String> keySet() {
        Set<String> all = new HashSet<>(handleKeySet());
        if (parent != null) all.addAll(parent.keySet());
        return all;
    }

    protected Set<String> handleKeySet() {
        if (keys == null) {
            synchronized (this) {
                if (keys == null) {
                    Set<String> own = new HashSet<>();
                    for (Enumeration<String> all = getKeys(); all.hasMoreElements(); ) {
                        String key = all.nextElement();
                        if (handleGetObject(key) != null) own.add(key);
                    }
                    keys = own;
                }
            }
        }
        return keys;
    }

    public static final ResourceBundle getBundle(String baseName) {
        return getBundle(baseName, Locale.getDefault(), ClassLoaders.app, Control.ALL);
    }

    public static final ResourceBundle getBundle(String baseName, Control control) {
        return getBundle(baseName, Locale.getDefault(), ClassLoaders.app, control);
    }

    public static final ResourceBundle getBundle(String baseName, Locale locale) {
        return getBundle(baseName, locale, ClassLoaders.app, Control.ALL);
    }

    public static final ResourceBundle getBundle(String baseName, Locale targetLocale, Control control) {
        return getBundle(baseName, targetLocale, ClassLoaders.app, control);
    }

    public static ResourceBundle getBundle(String baseName, Locale locale, ClassLoader loader) {
        return getBundle(baseName, locale, loader, Control.ALL);
    }

    public static ResourceBundle getBundle(String baseName, Locale targetLocale, ClassLoader loader, Control control) {
        if (targetLocale == null || loader == null || control == null) throw new NullPointerException();
        ResourceBundle known = found.get(new Key(baseName, targetLocale, loader));
        if (known != null && !(known instanceof Missing) && known.isFresh()) return known;
        return new Search(baseName, loader, control).run(targetLocale);
    }

    private boolean isFresh() {
        long now = System.currentTimeMillis();
        for (ResourceBundle it = this; it != null; it = it.parent) if (it.ends <= now) return false;
        return true;
    }

    public static final void clearCache() {
        clearCache(ClassLoaders.app);
    }

    public static final void clearCache(ClassLoader loader) {
        if (loader == null) throw new NullPointerException();
        found.keySet().removeIf(key -> key.loader == loader);
    }

    /** One call of `getBundle`. */
    private static final class Search {
        private final String baseName;
        private final ClassLoader loader;
        private final Control control;
        private final List<String> formats;
        /** The one for no locale. It counts when there is no better one, also for the other locales to try. */
        private ResourceBundle base;
        /** What went wrong first. */
        private Throwable cause;

        Search(String baseName, ClassLoader loader, Control control) {
            this.baseName = baseName;
            this.loader = loader;
            this.control = control;
            formats = control.getFormats(baseName);
            if (!isList(formats)) throw new IllegalArgumentException("Invalid Control: getFormats");
        }

        private static boolean isList(List<?> list) {
            if (list == null || list.isEmpty()) return false;
            for (Object each : list) if (each == null) return false;
            return true;
        }

        ResourceBundle run(Locale wanted) {
            for (Locale target = wanted; target != null; target = control.getFallbackLocale(baseName, target)) {
                List<Locale> candidates = control.getCandidateLocales(baseName, target);
                if (!isList(candidates)) throw new IllegalArgumentException("Invalid Control: getCandidateLocales");
                ResourceBundle best = find(candidates, 0);
                if (best == null) continue;
                if (!best.locale.equals(Locale.ROOT) || wanted.equals(Locale.ROOT) || candidates.size() == 1 && candidates.get(0).equals(Locale.ROOT)) return best;
                if (base == null) base = best;
            }
            if (base != null) return base;
            throw new MissingResourceException("Can't find bundle for base name " + baseName + ", locale " + wanted, baseName + "_" + wanted, "", cause);
        }

        /** The bundle for the candidate at this place, or for the next one that has one. The later ones are its parents. */
        private ResourceBundle find(List<Locale> candidates, int at) {
            Locale locale = candidates.get(at);
            ResourceBundle parent = null;
            if (at + 1 < candidates.size()) parent = find(candidates, at + 1);
            else if (base != null && locale.equals(Locale.ROOT)) return base;
            Key key = new Key(baseName, locale, loader);
            ResourceBundle known = found.get(key);
            // A bundle keeps its parent, so another parent needs another bundle.
            if (known != null && !(known instanceof Missing) && known.parent != parent) known = null;
            boolean reloads = false;
            if (known != null && known.ends <= System.currentTimeMillis()) {
                if (known instanceof Missing) {
                    known = null;
                } else {
                    try {
                        reloads = control.needsReload(baseName, locale, known.format, loader, known, known.loaded);
                    } catch (Exception e) {
                        keep(e);
                    }
                    if (!reloads) put(key, known);
                }
            }
            if (known instanceof Missing) return parent;
            if (known != null && !reloads) return known;
            ResourceBundle made = load(locale, reloads);
            if (made == null) {
                put(key, new Missing());
                return parent;
            }
            if (made.parent == null) made.setParent(parent);
            made.baseName = baseName;
            made.locale = locale;
            put(key, made);
            return made;
        }

        private ResourceBundle load(Locale locale, boolean reloads) {
            for (String format : formats) {
                try {
                    ResourceBundle made = control.newBundle(baseName, locale, format, loader, reloads);
                    if (made == null) continue;
                    made.format = format;
                    return made;
                } catch (LinkageError | Exception e) {
                    keep(e);
                }
            }
            return null;
        }

        private void keep(Throwable e) {
            if (cause == null) cause = e;
        }

        private void put(Key key, ResourceBundle bundle) {
            long time = control.getTimeToLive(baseName, key.locale);
            if (time < Control.TTL_NO_EXPIRATION_CONTROL) throw new IllegalArgumentException("Invalid Control: TTL=" + time);
            if (time == Control.TTL_DONT_CACHE) {
                found.remove(key);
                return;
            }
            bundle.loaded = System.currentTimeMillis();
            bundle.ends = time < 0 || time > Long.MAX_VALUE - bundle.loaded ? Long.MAX_VALUE : bundle.loaded + time;
            found.put(key, bundle);
        }
    }

    public static class Control {
        private static final String CLASS = "java.class", PROPERTIES = "java.properties";

        public static final List<String> FORMAT_DEFAULT = List.of(CLASS, PROPERTIES);
        public static final List<String> FORMAT_CLASS = List.of(CLASS);
        public static final List<String> FORMAT_PROPERTIES = List.of(PROPERTIES);
        public static final long TTL_DONT_CACHE = -1;
        public static final long TTL_NO_EXPIRATION_CONTROL = -2;

        private static final Control ALL = new Control();

        /** With other formats, or without another locale to try. */
        private static final class Fixed extends Control {
            private final List<String> formats;
            private final boolean hasFallback;

            Fixed(List<String> formats, boolean hasFallback) {
                this.formats = formats;
                this.hasFallback = hasFallback;
            }

            public List<String> getFormats(String baseName) {
                if (baseName == null) throw new NullPointerException();
                return formats;
            }

            public Locale getFallbackLocale(String baseName, Locale locale) {
                if (baseName == null || locale == null) throw new NullPointerException();
                return hasFallback ? super.getFallbackLocale(baseName, locale) : null;
            }
        }

        protected Control() {}

        private static List<String> known(List<String> formats) {
            if (formats.equals(FORMAT_PROPERTIES)) return FORMAT_PROPERTIES;
            if (formats.equals(FORMAT_CLASS)) return FORMAT_CLASS;
            if (formats.equals(FORMAT_DEFAULT)) return FORMAT_DEFAULT;
            throw new IllegalArgumentException();
        }

        public static final Control getControl(List<String> formats) {
            List<String> all = known(formats);
            return all == FORMAT_DEFAULT ? ALL : new Fixed(all, true);
        }

        public static final Control getNoFallbackControl(List<String> formats) {
            return new Fixed(known(formats), false);
        }

        public List<String> getFormats(String baseName) {
            if (baseName == null) throw new NullPointerException();
            return FORMAT_DEFAULT;
        }

        public List<Locale> getCandidateLocales(String baseName, Locale locale) {
            if (baseName == null) throw new NullPointerException();
            return Candidates.of(locale);
        }

        public Locale getFallbackLocale(String baseName, Locale locale) {
            if (baseName == null) throw new NullPointerException();
            Locale other = Locale.getDefault();
            return locale.equals(other) ? null : other;
        }

        public ResourceBundle newBundle(String baseName, Locale locale, String format, ClassLoader loader, boolean reload) throws IllegalAccessException, InstantiationException, IOException {
            String bundleName = toBundleName(baseName, locale);
            if (format.equals(CLASS)) return ClassLoaders.findsProgram(Objects.requireNonNull(loader)) ? ofClass(bundleName) : null;
            if (!format.equals(PROPERTIES)) throw new IllegalArgumentException("unknown format: " + format);
            if (bundleName.contains("://")) return null;
            try (InputStream stream = loader.getResourceAsStream(toResourceName(bundleName, "properties"))) {
                return stream == null ? null : new PropertyResourceBundle(stream);
            }
        }

        private static ResourceBundle ofClass(String name) throws IllegalAccessException, InstantiationException {
            // Java finds the file and sees another name in it.
            if (name.indexOf('/') >= 0) {
                if (BundleTable.find(name.replace('/', '.'), false) == null) return null;
                throw new NoClassDefFoundError("IllegalName: " + name);
            }
            Object state = BundleTable.find(name, false);
            if (state == null) return null;
            if (state.equals(BundleTable.CLOSED)) throw new IllegalAccessException("no-arg constructor in " + name + " is not publicly accessible.");
            if (state.equals(BundleTable.ABSTRACT)) throw new InstantiationException();
            try {
                return (ResourceBundle) BundleTable.find(name, true);
            } catch (ExceptionInInitializerError | NoClassDefFoundError e) {
                throw e;
            } catch (Throwable e) {
                throw Control.<RuntimeException>unchecked(new InvocationTargetException(e));
            }
        }

        /** Java throws this one too, without a word about it. */
        @SuppressWarnings("unchecked")
        private static <T extends Throwable> T unchecked(Throwable e) throws T {
            throw (T) e;
        }

        public long getTimeToLive(String baseName, Locale locale) {
            if (baseName == null || locale == null) throw new NullPointerException();
            return TTL_NO_EXPIRATION_CONTROL;
        }

        /** The files of a program do not change. */
        public boolean needsReload(String baseName, Locale locale, String format, ClassLoader loader, ResourceBundle bundle, long loadTime) {
            if (bundle == null) throw new NullPointerException();
            if (format.equals(CLASS) || format.equals(PROPERTIES)) {
                toBundleName(baseName, locale);
                Objects.requireNonNull(loader);
            }
            return false;
        }

        public String toBundleName(String baseName, Locale locale) {
            String language = locale.getLanguage(), script = locale.getScript(), country = locale.getCountry(), variant = locale.getVariant();
            if (language.isEmpty() && country.isEmpty() && variant.isEmpty()) return baseName;
            StringBuilder name = new StringBuilder(baseName).append('_').append(language);
            if (!script.isEmpty()) name.append('_').append(script);
            if (!country.isEmpty() || !variant.isEmpty()) name.append('_').append(country);
            if (!variant.isEmpty()) name.append('_').append(variant);
            return name.toString();
        }

        public final String toResourceName(String bundleName, String suffix) {
            return new StringBuilder(bundleName.length() + 1 + suffix.length()).append(bundleName.replace('.', '/')).append('.').append(suffix).toString();
        }
    }

    /** The locales to try for one, the best first. */
    private static final class Candidates {
        private final ArrayList<Locale> all = new ArrayList<>();

        static List<Locale> of(Locale locale) {
            String language = locale.getLanguage(), script = locale.getScript(), country = locale.getCountry(), variant = locale.getVariant();
            Candidates it = new Candidates();
            boolean isNynorsk = language.equals("no") && country.equals("NO") && variant.equals("NY");
            if (language.equals("nn") || isNynorsk) {
                it.add("nn", script, country, isNynorsk ? "" : variant);
                it.put("no", "", "NO", "NY");
                it.put("no", "", "NO", "");
                it.put("no", "", "", "");
            } else if (language.equals("nb") || language.equals("no")) {
                Candidates own = new Candidates();
                own.add("nb", script, country, variant);
                Candidates other = new Candidates();
                other.add("no", script, country, variant);
                for (int i = 0; i < own.all.size(); i++) {
                    it.all.add(language.equals("nb") ? own.all.get(i) : other.all.get(i));
                    it.all.add(language.equals("nb") ? other.all.get(i) : own.all.get(i));
                }
            } else {
                if (language.equals("zh")) {
                    if (script.isEmpty()) {
                        if (country.equals("TW") || country.equals("HK") || country.equals("MO")) script = "Hant";
                        if (country.equals("CN") || country.equals("SG")) script = "Hans";
                    } else if (country.isEmpty()) {
                        if (script.equals("Hans")) it.after = "CN";
                        if (script.equals("Hant")) it.after = "TW";
                    }
                }
                it.add(language, script, country, variant);
            }
            it.all.add(Locale.ROOT);
            return it.all;
        }

        /** The country to add when the script is left out. */
        private String after = "";

        private void put(String language, String script, String country, String variant) {
            all.add(Locale.of(language, script, country, variant, null));
        }

        /** Leaves out the parts of the variant from the last one, the country, the script and the language. */
        private void add(String language, String script, String country, String variant) {
            while (true) {
                int end = variant.isEmpty() ? -1 : variant.length();
                for (; end >= 0; end = variant.lastIndexOf('_', end - 1)) put(language, script, country, variant.substring(0, end));
                if (!country.isEmpty()) put(language, script, country, "");
                if (script.isEmpty()) break;
                put(language, script, "", "");
                script = "";
                if (country.isEmpty()) country = after;
            }
            if (!language.isEmpty()) put(language, "", "", "");
        }
    }
}
