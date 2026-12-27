package com.example;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.ListResourceBundle;
import java.util.Locale;
import java.util.MissingResourceException;
import java.util.PropertyResourceBundle;
import java.util.ResourceBundle;
import java.util.ResourceBundle.Control;
import java.util.Set;
import java.util.TreeSet;

/** Bundles that are classes and files, for locales, with the rules of a control. */
public final class Main {
    private interface Call {
        Object run() throws Exception;
    }

    private static void show(String what, Call call) {
        try {
            System.out.println(what + ": " + call.run());
        } catch (Throwable e) {
            System.out.println(what + " throws " + e);
            for (Throwable cause = e.getCause(); cause != null; cause = cause.getCause()) System.out.println("  because of " + cause);
            if (e instanceof MissingResourceException it) System.out.println("  " + it.getClassName() + " [" + it.getKey() + "]");
        }
    }

    private static String text(ResourceBundle bundle) {
        StringBuilder out = new StringBuilder(bundle.getClass().getName() + " " + bundle.getBaseBundleName() + " <" + bundle.getLocale() + ">");
        for (String key : new TreeSet<>(bundle.keySet())) {
            Object value = bundle.getObject(key);
            out.append(' ').append(key).append('=').append(value instanceof String[] all ? Arrays.toString(all) : value);
        }
        return out.toString();
    }

    public abstract static class Base extends ListResourceBundle {
        @Override
        protected Object[][] getContents() {
            return new Object[][] {{"own", getClass().getSimpleName()}, {"list", List.of(1, 2)}, {"number", 5}, {"name", new String[] {"x", "y"}}};
        }
    }

    public static class Texts extends Base {
        public Texts() {
            System.out.println("made without " + getBaseBundleName() + " " + getLocale());
        }
    }

    public static class Texts_de extends Base {
        @Override
        protected Object[][] getContents() {
            return new Object[][] {{"own", "de"}, {"only", "de"}};
        }
    }

    public static class Texts_de_CH extends Texts_de {
        @Override
        protected Object[][] getContents() {
            System.out.println("contents");
            return new Object[][] {{"own", "ch"}};
        }
    }

    static class Hidden extends Base {
        public Hidden() {
        }
    }

    public static class Closed extends Base {
        Closed() {
        }
    }

    public abstract static class Abstract extends Base {
        public Abstract() {
        }
    }

    public static class Throwing extends Base {
        public Throwing() throws IOException {
            throw new IOException("from the constructor");
        }
    }

    public static class Unready extends Base {
        static final int ZERO = Integer.parseInt("none");
    }

    public static class Argument extends Base {
        public Argument(int number) {
        }
    }

    public static class Plain {
    }

    public interface Face {
    }

    /** Has neither a list nor properties. */
    public static class Own extends ResourceBundle {
        @Override
        protected Object handleGetObject(String key) {
            return key.length() == 1 ? key + key : null;
        }

        @Override
        public Enumeration<String> getKeys() {
            return Collections.enumeration(List.of("a", "b", "long"));
        }
    }

    public static class Own_en extends Own {
        @Override
        protected Object handleGetObject(String key) {
            return key.equals("a") ? "en" : null;
        }
    }

    /** Says what is asked of it. */
    private static class Told extends Control {
        final long time;

        Told(long time) {
            this.time = time;
        }

        @Override
        public List<String> getFormats(String name) {
            System.out.println("  formats " + name);
            return super.getFormats(name);
        }

        @Override
        public List<Locale> getCandidateLocales(String name, Locale locale) {
            System.out.println("  candidates " + locale);
            return super.getCandidateLocales(name, locale);
        }

        @Override
        public Locale getFallbackLocale(String name, Locale locale) {
            System.out.println("  fallback " + locale);
            return super.getFallbackLocale(name, locale);
        }

        @Override
        public ResourceBundle newBundle(String name, Locale locale, String format, ClassLoader loader, boolean reload) throws IllegalAccessException, InstantiationException, IOException {
            System.out.println("  new " + locale + " " + format + " " + reload);
            if (!format.equals("java.class") || locale.equals(Locale.FRENCH) || locale.equals(Locale.FRANCE)) return null;
            return new ListResourceBundle() {
                @Override
                protected Object[][] getContents() {
                    return new Object[][] {{"key", locale.toString()}};
                }
            };
        }

        @Override
        public long getTimeToLive(String name, Locale locale) {
            System.out.println("  time " + locale);
            return time;
        }

        @Override
        public boolean needsReload(String name, Locale locale, String format, ClassLoader loader, ResourceBundle bundle, long time) {
            System.out.println("  needs " + locale + " " + format);
            return name.equals("old") && locale.equals(Locale.ROOT);
        }
    }

    private static void find() {
        Control all = Control.getControl(Control.FORMAT_DEFAULT), files = Control.getNoFallbackControl(Control.FORMAT_PROPERTIES), classes = Control.getControl(Control.FORMAT_CLASS);
        ClassLoader app = Main.class.getClassLoader();
        for (String end : new String[] {"Main$Texts", "Main$Hidden", "Main$Closed", "Main$Abstract", "Main$Throwing", "Main$Unready", "Main$Argument", "Main$Plain", "Main$Face", "Main$Own", "Messages", "Latin", "Empty", "Wrong", "Missing"}) {
            String name = "com.example." + end;
            show(name, () -> text(ResourceBundle.getBundle(name)));
            show("de_CH", () -> text(ResourceBundle.getBundle(name, new Locale("de", "CH"))));
            show("de_AT", () -> text(ResourceBundle.getBundle(name, new Locale("de", "AT"), all)));
            show("fr", () -> text(ResourceBundle.getBundle(name, Locale.FRANCE, files)));
            show("ja", () -> text(ResourceBundle.getBundle(name, Locale.JAPAN, classes)));
            show("root", () -> text(ResourceBundle.getBundle(name, Locale.ROOT, app)));
            show("platform", () -> text(ResourceBundle.getBundle(name, Locale.ROOT, app.getParent())));
        }
        for (String name : new String[] {"", "top", "com/example/Messages", "com/example/Main$Texts", "/com/example/Messages", "com.example.None", "file://a"}) show("[" + name + "]", () -> text(ResourceBundle.getBundle(name)));
        for (Locale locale : new Locale[] {Locale.TRADITIONAL_CHINESE, new Locale("zh", "HK"), Locale.CHINA, new Locale("no"), new Locale("nb", "NO"), new Locale("nn"), new Locale("no", "NO", "NY")})
            show("" + locale, () -> text(ResourceBundle.getBundle("com.example.Messages", locale)));

        show("null", () -> ResourceBundle.getBundle(null));
        show("null locale", () -> ResourceBundle.getBundle("top", (Locale) null));
        show("null control", () -> ResourceBundle.getBundle("top", (Control) null));
        show("null loader", () -> ResourceBundle.getBundle("top", Locale.ROOT, (ClassLoader) null));
        show("same", () -> ResourceBundle.getBundle("top") == ResourceBundle.getBundle("top", Locale.CANADA));
        ResourceBundle before = ResourceBundle.getBundle("top");
        ResourceBundle.clearCache(app.getParent());
        System.out.println(before == ResourceBundle.getBundle("top"));
        ResourceBundle.clearCache();
        System.out.println(before == ResourceBundle.getBundle("top"));
        show("null to clear", () -> {
            ResourceBundle.clearCache(null);
            return 0;
        });

        Locale.setDefault(Locale.GERMANY);
        show("another default", () -> text(ResourceBundle.getBundle("com.example.Messages", Locale.KOREA)));
        show("and its own", () -> text(ResourceBundle.getBundle("com.example.Messages")));
        Locale.setDefault(Locale.US);
    }

    private static void ask() {
        ResourceBundle bundle = ResourceBundle.getBundle("com.example.Messages", new Locale("de", "AT"));
        for (String key : new String[] {"a", "b", "c", "e", "none", null}) {
            show("getString " + key, () -> bundle.getString(key));
            show("containsKey " + key, () -> bundle.containsKey(key));
        }
        show("getStringArray", () -> bundle.getStringArray("a"));
        show("getKeys", () -> Collections.list(bundle.getKeys()));
        show("keySet", bundle::keySet);
        ResourceBundle classes = ResourceBundle.getBundle("com.example.Main$Texts", new Locale("de", "CH"));
        show("getKeys", () -> Collections.list(classes.getKeys()));
        show("keySet", classes::keySet);
        show("getStringArray", () -> String.join("+", classes.getStringArray("name")));
        show("getString", () -> classes.getString("number"));
        show("changed", () -> {
            Set<String> keys = classes.keySet();
            keys.add("more");
            return keys.size() - classes.keySet().size();
        });
        show("name", () -> classes.toString().startsWith("com.example.Main$Texts_de_CH@"));
        Enumeration<String> keys = classes.getKeys();
        System.out.println(keys.getClass().getName());
        while (keys.hasMoreElements()) keys.nextElement();
        show("after the last", keys::nextElement);

        ResourceBundle own = new Own(), other = new Own();
        show("without a name", () -> own.getBaseBundleName() + " " + own.getLocale() + " " + own.keySet() + " " + own.containsKey("c") + " " + other.getString("c"));
    }

    private static ListResourceBundle listOf(Object[]... contents) {
        return new ListResourceBundle() {
            @Override
            protected Object[][] getContents() {
                return contents;
            }
        };
    }

    private static ResourceBundle read(int... codes) throws IOException {
        byte[] bytes = new byte[codes.length + 2];
        bytes[0] = 'a';
        bytes[1] = '=';
        for (int i = 0; i < codes.length; i++) bytes[i + 2] = (byte) codes[i];
        return new PropertyResourceBundle(new ByteArrayInputStream(bytes));
    }

    private static void make() {
        show("null key", () -> listOf(new Object[] {null, 1}).getString("x"));
        show("null value", () -> listOf(new Object[] {"x", null}).getString("x"));
        show("null list", () -> listOf((Object[][]) null).getString("x"));
        show("no value", () -> listOf(new Object[] {"x"}).keySet());
        show("no text", () -> listOf(new Object[] {1, 2}).keySet());
        show("twice", () -> listOf(new Object[] {"x", 1}, new Object[] {"x", 2}).getObject("x"));
        show("asks for null", () -> listOf(new Object[] {"x", 1}).handleGetObject(null));

        show("UTF-8", () -> read(0xc3, 0xa4, 0xe2, 0x82, 0xac).getString("a"));
        show("ISO-8859-1", () -> read(0xe4, 'b').getString("a"));
        show("mixed", () -> read(0xc3, 0xa4, 0xe4, 'b').getString("a"));
        show("cut", () -> read(0xc3).getString("a"));
        show("wrong", () -> read('\\', 'u', '1'));
        show("reader", () -> text(new PropertyResourceBundle(new StringReader("b=1\na:2\n"))));
        show("null stream", () -> new PropertyResourceBundle((InputStream) null));
        show("null reader", () -> new PropertyResourceBundle((Reader) null));
    }

    private static void control() {
        Control control = Control.getControl(Control.FORMAT_DEFAULT);
        for (String tag : new String[] {"und", "en", "en-US", "en-US-POSIX", "de-1996", "no", "no-NO", "nb", "nb-NO", "nn", "nn-NO", "zh", "zh-TW", "zh-HK", "zh-MO", "zh-CN", "zh-SG", "zh-US", "zh-Hant", "zh-Hans", "zh-Hant-CN", "zh-Latn", "zh-Hans-SG", "zh-TW-abcde", "zh-Hant-abcde", "sr-Latn-RS", "sr-Latn", "sr-Latn-RS-abcde-fghij", "no-Latn-NO", "nb-Latn-NO-abcde", "nn-Latn-NO-abcde", "und-US", "und-Latn", "und-Latn-US", "iw-IL", "ja-JP-u-ca-japanese"}) {
            Locale locale = Locale.forLanguageTag(tag);
            System.out.println(tag + " " + control.getCandidateLocales("x", locale) + " " + control.toBundleName("a.b", locale) + " " + control.getFallbackLocale("x", locale));
        }
        for (Locale locale : new Locale[] {new Locale("a", "", "X_Y"), new Locale("a", "BC", "X_Y_Z"), new Locale("no", "NO", "NY"), new Locale("no", "NO", "NY_X"), new Locale("no", "", "NY"), new Locale("nn", "NO", "NY"), new Locale("", "", "X"), new Locale("a", "BC", "_X"), new Locale("a", "BC", "X_"), new Locale("a", "BC", "X__Y")})
            System.out.println(locale + " " + control.getCandidateLocales("x", locale) + " " + control.toBundleName("a.b", locale));
        List<Locale> candidates = control.getCandidateLocales("", Locale.US);
        candidates.add(Locale.UK);
        System.out.println(candidates + " " + control.getCandidateLocales("", Locale.US));

        System.out.println(control.toResourceName("a.b.C", "properties") + " " + control.toResourceName("a/b", "") + " " + control.getTimeToLive("", Locale.ROOT) + " " + control.getFormats(""));
        System.out.println(Control.FORMAT_DEFAULT + " " + Control.FORMAT_CLASS + " " + Control.FORMAT_PROPERTIES + " " + Control.TTL_DONT_CACHE + " " + Control.TTL_NO_EXPIRATION_CONTROL);
        show("formats", () -> Control.getControl(new ArrayList<>(List.of("java.properties"))).getFormats("x"));
        show("other formats", () -> Control.getControl(List.of("java.class", "x")));
        show("other order", () -> Control.getNoFallbackControl(List.of("java.properties", "java.class")));
        show("no formats", () -> Control.getControl(null));
        show("changed", () -> Control.FORMAT_DEFAULT.add("x"));
        show("no fallback", () -> Control.getNoFallbackControl(Control.FORMAT_CLASS).getFallbackLocale("", Locale.UK));
        show("fallback", () -> control.getFallbackLocale("", null));
        show("fallback", () -> control.getFallbackLocale(null, Locale.UK));
        show("name", () -> control.toBundleName(null, Locale.ROOT));
        show("name", () -> control.toBundleName("", null));
        show("resource", () -> control.toResourceName(null, ""));
        show("resource", () -> control.toResourceName("", null));

        ClassLoader app = Main.class.getClassLoader();
        show("made", () -> control.newBundle("com.example.Main$Hidden", Locale.ROOT, "java.class", app, false).getObject("list"));
        show("made", () -> control.newBundle("top", Locale.ROOT, "java.properties", app, true).getString("a"));
        show("no class", () -> control.newBundle("top", Locale.ROOT, "java.class", app, false));
        show("no file", () -> control.newBundle("top", Locale.ITALY, "java.properties", app, false));
        show("abstract", () -> control.newBundle("com.example.Main$Abstract", Locale.ROOT, "java.class", app, false));
        show("closed", () -> control.newBundle("com.example.Main$Closed", Locale.ROOT, "java.class", app, false));
        show("throwing", () -> control.newBundle("com.example.Main$Throwing", Locale.ROOT, "java.class", app, false));
        show("format", () -> control.newBundle("top", Locale.ROOT, "x", app, false));
        show("reload", () -> control.needsReload("top", Locale.ROOT, "java.properties", app, new Own(), System.currentTimeMillis()));
        show("reload", () -> control.needsReload("top", Locale.ROOT, "java.properties", app, null, 0));

        for (long time : new long[] {Control.TTL_NO_EXPIRATION_CONTROL, Control.TTL_DONT_CACHE, -3, 0, 1_000_000, Long.MAX_VALUE}) {
            for (Locale locale : new Locale[] {Locale.GERMANY, Locale.FRANCE, Locale.CANADA_FRENCH, Locale.ROOT, Locale.GERMANY}) show(time + " " + locale, () -> ResourceBundle.getBundle("time" + time, locale, new Told(time)).getString("key"));
        }
        for (int i = 0; i < 3; i++) show("old", () -> ResourceBundle.getBundle("old", Locale.GERMANY, new Told(0)).getString("key"));

        for (List<String> formats : Arrays.asList(null, List.<String>of(), Arrays.asList("java.class", null))) {
            show("" + formats, () -> ResourceBundle.getBundle("x", new Control() {
                @Override
                public List<String> getFormats(String name) {
                    return formats;
                }
            }));
        }
        for (List<Locale> locales : Arrays.asList(null, List.<Locale>of(), Arrays.asList(Locale.UK, null), List.of(Locale.UK), List.of(Locale.ROOT, Locale.UK))) {
            show("" + locales, () -> ResourceBundle.getBundle("y", new Control() {
                @Override
                public List<Locale> getCandidateLocales(String name, Locale locale) {
                    return locales;
                }

                @Override
                public ResourceBundle newBundle(String name, Locale locale, String format, ClassLoader loader, boolean reload) {
                    throw new IllegalStateException(format + " " + locale);
                }
            }));
        }
    }

    public static void main(String[] args) {
        find();
        ask();
        make();
        control();
    }
}
