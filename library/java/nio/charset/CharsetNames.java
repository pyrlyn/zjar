package java.nio.charset;

import java.io.UnsupportedEncodingException;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

/** Finds the charsets by a name, which `Charset` and what takes a name use. */
final class CharsetNames {
    /** The other names of each charset, in the order that `aliases` has in Java. */
    private static final String[][] ALIASES = {
        {"ANSI_X3.4-1968", "cp367", "csASCII", "iso-ir-6", "ASCII", "iso_646.irv:1983", "ANSI_X3.4-1986", "ascii7", "default", "ISO_646.irv:1991", "ISO646-US", "IBM367", "646", "us"},
        {"819", "ISO8859-1", "l1", "ISO_8859-1:1987", "ISO_8859-1", "8859_1", "iso-ir-100", "latin1", "cp819", "ISO8859_1", "IBM819", "ISO_8859_1", "IBM-819", "csISOLatin1"},
        {"unicode-1-1-utf-8", "UTF8"},
        {"X-UTF-16BE", "UTF_16BE", "ISO-10646-UCS-2", "UnicodeBigUnmarked"},
        {"UnicodeLittleUnmarked", "UTF_16LE", "X-UTF-16LE"},
        {"UTF_16", "unicode", "utf16", "UnicodeBig"},
    };
    private static final Charset[] CHARSETS = {
        StandardCharsets.US_ASCII, StandardCharsets.ISO_8859_1, StandardCharsets.UTF_8, StandardCharsets.UTF_16BE, StandardCharsets.UTF_16LE, StandardCharsets.UTF_16,
    };
    /** The names from before there was `Charset`, which `getEncoding` gives. */
    private static final String[] OLD = {"ASCII", "ISO8859_1", "UTF8", "UnicodeBigUnmarked", "UnicodeLittleUnmarked", "UTF-16"};
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static final Set<String>[] SETS = new Set[ALIASES.length];

    private CharsetNames() {
    }

    static void check(String s) {
        if (s.length() == 0 || !isLegal(s)) throw new IllegalCharsetNameException(s);
    }

    private static boolean isLegal(String name) {
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c >= '0' && c <= '9') continue;
            if (i == 0 || c != '-' && c != '+' && c != '.' && c != ':' && c != '_') return false;
        }
        return !name.isEmpty();
    }

    /** The charset with this legal name, or null if Java has none either. */
    private static Charset find(String name) {
        for (int i = 0; i < CHARSETS.length; i++) {
            if (CHARSETS[i].name().equalsIgnoreCase(name)) return CHARSETS[i];
            for (String alias : ALIASES[i]) if (alias.equalsIgnoreCase(name)) return CHARSETS[i];
        }
        return OtherCharsets.find(name);
    }

    private static Charset checked(String name) {
        if (name == null) throw new IllegalArgumentException("Null charset name");
        if (!isLegal(name)) throw new IllegalCharsetNameException(name);
        return find(name);
    }

    static Charset forName(String name) {
        Charset charset = checked(name);
        if (charset == null) throw new UnsupportedCharsetException(name);
        return charset;
    }

    static boolean isSupported(String name) {
        return checked(name) != null;
    }

    /** For the methods of `String`. */
    static Charset ofText(String name) throws UnsupportedEncodingException {
        if (name == null) throw new NullPointerException();
        Charset charset = isLegal(name) ? find(name) : null;
        if (charset == null) throw new UnsupportedEncodingException(name);
        return charset;
    }

    /** For readers and writers. */
    static Charset ofStream(String name) throws UnsupportedEncodingException {
        return ofText(Objects.requireNonNull(name, "charsetName"));
    }

    static Set<String> aliases(int kind) {
        if (SETS[kind] == null) SETS[kind] = Collections.unmodifiableSet(new LinkedHashSet<>(Arrays.asList(ALIASES[kind])));
        return SETS[kind];
    }

    /** Whether the charset has all characters of the other one. */
    static boolean contains(int kind, Charset cs) {
        if (kind < 2) return cs == CHARSETS[0] || cs == CHARSETS[kind];
        for (Charset each : CHARSETS) if (cs == each) return true;
        return OtherCharsets.contains(CHARSETS[kind].name(), cs);
    }

    static boolean isRegistered(String name) {
        return !name.startsWith("x-") && !name.startsWith("X-");
    }

    static String oldName(int kind) {
        return OLD[kind];
    }

    static String oldName(Charset charset) {
        for (int i = 0; i < CHARSETS.length; i++) if (charset == CHARSETS[i]) return OLD[i];
        return OtherCharsets.oldName(charset);
    }
}
