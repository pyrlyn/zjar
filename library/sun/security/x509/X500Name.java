package sun.security.x509;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import sun.security.util.Der;

/** A name in a certificate. An X500Principal is one of these for programs. */
public final class X500Name implements Principal {
    public static final String RFC1779 = "RFC1779";
    public static final String RFC2253 = "RFC2253";
    public static final String CANONICAL = "CANONICAL";

    /** A type and its value, which is kept as it is encoded. */
    private static final class Pair {
        final String type;
        final byte[] value;

        Pair(String type, byte[] value) {
            this.type = type;
            this.value = value;
        }

        byte[] encoded() throws IOException {
            return Der.encode(Der.SEQUENCE, Der.object(type), value);
        }
    }

    /** Names of types, and in which formats each is written: 1 for that of `toString`, 2 for RFC 1779, 4 for RFC 2253. */
    private static final String[][] TYPES = {
        {"CN", "2.5.4.3", "7"}, {"C", "2.5.4.6", "7"}, {"L", "2.5.4.7", "7"}, {"S", "2.5.4.8", "0"}, {"ST", "2.5.4.8", "7"}, {"O", "2.5.4.10", "7"}, {"OU", "2.5.4.11", "7"},
        {"T", "2.5.4.12", "1"}, {"IP", "1.3.6.1.4.1.42.2.11.2.1", "1"}, {"STREET", "2.5.4.9", "7"}, {"DC", "0.9.2342.19200300.100.1.25", "5"}, {"DNQUALIFIER", "2.5.4.46", "0"},
        {"DNQ", "2.5.4.46", "1"}, {"SURNAME", "2.5.4.4", "1"}, {"GIVENNAME", "2.5.4.42", "1"}, {"INITIALS", "2.5.4.43", "1"}, {"GENERATION", "2.5.4.44", "1"},
        {"EMAIL", "1.2.840.113549.1.9.1", "0"}, {"EMAILADDRESS", "1.2.840.113549.1.9.1", "1"}, {"UID", "0.9.2342.19200300.100.1.1", "5"}, {"SERIALNUMBER", "2.5.4.5", "1"}
    };
    private static final int USUAL = 1;
    private static final int OLD = 2;
    private static final int NEW = 4;

    /** From the first one that is encoded. Each has at least one pair, or none if it is empty. */
    private final List<List<Pair>> parts = new ArrayList<>();
    private String canonical;

    public X500Name(String name, Map<String, String> keywordMap) {
        if (name == null) throw new NullPointerException("provided null name");
        if (keywordMap == null) throw new NullPointerException("provided null keyword map");
        try {
            read(name, keywordMap);
        } catch (IOException e) {
            throw new IllegalArgumentException("improperly specified input name: " + name, e);
        }
    }

    public X500Name(byte[] name) {
        try {
            read(name);
        } catch (Exception e) {
            throw new IllegalArgumentException("improperly specified input name", e);
        }
    }

    /** The next one in a certificate. */
    X500Name(Der in) throws IOException {
        List<Der> sets;
        Der rest = in.rest();
        try {
            sets = in.next().parts(Der.SEQUENCE);
        } catch (IOException e) {
            // As in Java, what follows does without the sequence around it.
            sets = rest.parts();
        }
        read(sets);
    }

    boolean isEmpty() {
        for (List<Pair> pairs : parts) if (!pairs.isEmpty()) return false;
        return true;
    }

    public X500Name(InputStream is) {
        if (is == null) throw new NullPointerException("provided null input stream");
        try {
            is.mark(is.available() + 1);
            byte[] all = is.readAllBytes();
            is.reset();
            is.skipNBytes(new Der(all).size());
            read(all);
        } catch (Exception e) {
            throw new IllegalArgumentException("improperly specified input stream", e);
        }
    }

    private void read(byte[] name) throws IOException {
        List<Der> sets;
        try {
            sets = new Der(name).parts(Der.SEQUENCE);
        } catch (IOException e) {
            // As in Java, the parts do without the sequence around them.
            sets = new Der(Der.encode(Der.SEQUENCE, name)).parts();
        }
        read(sets);
    }

    private void read(List<Der> sets) throws IOException {
        for (Der part : sets) {
            if (part.tag != Der.SET) throw new IOException("X500 RDN");
            List<Pair> pairs = new ArrayList<>();
            for (Der pair : new Der(part.encoded()).parts()) {
                if (pair.tag != Der.SEQUENCE) throw new IOException("AVA not a sequence");
                String type = pair.next().object();
                byte[] value = pair.next().encoded();
                if (pair.hasMore()) throw new IOException("AVA, extra bytes = " + (pair.length() - Der.object(type).length - value.length));
                pairs.add(new Pair(type, value));
            }
            parts.add(pairs);
        }
    }

    // From here on, a name as text.

    private void read(String name, Map<String, String> keywords) throws IOException {
        if (name.isEmpty()) return;
        for (String part : split(name, ',', ';')) {
            List<Pair> pairs = new ArrayList<>();
            for (String pair : split(part, '+', '+')) {
                if (pair.isEmpty()) throw new IOException("empty AVA in RDN \"" + part + "\"");
                pairs.add(pair(pair, keywords));
            }
            parts.add(0, pairs);
        }
    }

    private static List<String> split(String text, char one, char other) {
        List<String> parts = new ArrayList<>();
        int from = 0;
        int seen = 0;
        int quotes = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            boolean isAfter = i > 0 && text.charAt(i - 1) == '\\';
            if (c == '"' && !isAfter) quotes++;
            if (c != one && c != other || quotes == 1) continue;
            // As in Java, a plus that comes first or after any backslash is no sign between two, and all backslashes since the last sign count for the others.
            boolean isPart = c == '+' ? i != 0 && !isAfter : !isAfter || i > 1 && text.charAt(i - 2) == '\\' && count(text, seen, i) % 2 == 0;
            seen = i + 1;
            if (!isPart) continue;
            quotes = 0;
            parts.add(text.substring(from, i));
            from = i + 1;
        }
        parts.add(text.substring(from));
        return parts;
    }

    private static int count(String text, int from, int to) {
        int count = 0;
        for (int i = from; i < to; i++) if (text.charAt(i) == '\\') count++;
        return count;
    }

    private static Pair pair(String text, Map<String, String> keywords) throws IOException {
        int is = text.indexOf('=');
        if (is < 0) throw new IOException("Incorrect AVA format");
        String type = type(text.substring(0, is), keywords);
        int at = is + 1;
        while (at < text.length() && (text.charAt(at) == ' ' || text.charAt(at) == '\n')) at++;
        if (at == text.length()) return new Pair(type, Der.encode(Der.PRINTABLE));
        if (text.charAt(at) == '#') return new Pair(type, bytes(text.substring(at + 1)));
        boolean isQuoted = text.charAt(at) == '"';
        return new Pair(type, isQuoted ? quoted(type, text, at + 1) : plain(type, text, at));
    }

    private static byte[] bytes(String digits) throws IOException {
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        int count = 0;
        int last = 0;
        for (int i = 0; i < digits.length(); i++) {
            char c = digits.charAt(i);
            int digit = "0123456789ABCDEF".indexOf(Character.toUpperCase(c));
            if (digit < 0) throw new IOException("AVA parse, invalid hex digit: " + c);
            if (count++ % 2 == 0) last = digit;
            else bytes.write(last << 4 | digit);
        }
        if (count == 0) throw new IOException("AVA parse, zero hex digits");
        if (count % 2 != 0) throw new IOException("AVA parse, odd number of hex digits");
        Der value = new Der(bytes.toByteArray());
        if (value.size() != bytes.size()) throw new IOException("extra data at the end");
        return value.encoded();
    }

    private static String type(String word, Map<String, String> keywords) throws IOException {
        word = word.toUpperCase(Locale.ENGLISH);
        word = word.trim();
        String type = keywords.get(word);
        if (type == null) {
            for (String[] known : TYPES) if (known[0].equals(word)) return known[1];
            type = word.startsWith("OID.") ? word.substring(4) : word;
            if (type.isEmpty() || type.charAt(0) < '0' || type.charAt(0) > '9') throw new IOException("Invalid keyword \"" + type + "\"");
        }
        return new Der(Der.object(type)).object();
    }

    private static int hex(String text, int at) {
        return at < text.length() ? Character.digit(text.charAt(at) < 128 ? text.charAt(at) : ' ', 16) : -1;
    }

    private static void needTwo(String text, int at) throws IOException {
        if (hex(text, at) < 0) return;
        throw new IOException((at + 1 == text.length() ? "unexpected EOF - " : "") + "escaped hex value must include two valid digits");
    }

    /** Characters in UTF-8 that are written as pairs of digits. Returns their count. */
    private static int escapes(String text, int at, StringBuilder value) {
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        int from = at;
        while (at + 2 < text.length() && text.charAt(at) == '\\' && hex(text, at + 1) >= 0 && hex(text, at + 2) >= 0) {
            bytes.write(hex(text, at + 1) << 4 | hex(text, at + 2));
            at += 3;
        }
        value.append(new String(bytes.toByteArray(), StandardCharsets.UTF_8));
        return at - from;
    }

    private static byte[] quoted(String type, String text, int at) throws IOException {
        StringBuilder value = new StringBuilder();
        boolean isPrintable = true;
        while (true) {
            if (at >= text.length()) throw new IOException("Quoted string did not end in quote");
            char c = text.charAt(at);
            if (c == '"') break;
            if (c == '\\') {
                int count = escapes(text, at, value);
                if (count > 0) {
                    isPrintable = false;
                    at += count;
                    continue;
                }
                if (++at >= text.length()) throw new IOException("Quoted string did not end in quote");
                needTwo(text, at);
                c = text.charAt(at);
                if (",+<>#;\n\"\\=".indexOf(c) < 0) throw new IOException("Invalid escaped character in AVA: " + c);
            }
            isPrintable &= isPrintable(c);
            value.append(c);
            at++;
        }
        while (++at < text.length()) if (text.charAt(at) != ' ' && text.charAt(at) != '\n') throw new IOException("AVA had characters other than whitespace after terminating quote");
        return value(type, value.toString().trim(), isPrintable);
    }

    private static byte[] plain(String type, String text, int at) throws IOException {
        StringBuilder value = new StringBuilder();
        boolean isPrintable = true;
        int spaces = 0;
        while (at < text.length()) {
            char c = text.charAt(at);
            if (c == '\\') {
                int before = value.length();
                int count = escapes(text, at, value);
                if (count > 0) {
                    // As in Java, the spaces before these are lost at the end.
                    if (at + count == text.length()) value.delete(before - spaces, before);
                    isPrintable = false;
                    at += count;
                    spaces = 0;
                    continue;
                }
                if (++at >= text.length()) throw new IOException("Invalid trailing backslash");
                needTwo(text, at);
                c = text.charAt(at);
                if (" ,=+<>#;\n\\\"".indexOf(c) < 0) throw new IOException("Invalid escaped character in AVA: '" + c + "'");
                spaces = 0;
            } else if (c == ',' || c == ';' || c == '+') {
                break;
            } else if ("<>\"".indexOf(c) >= 0) {
                throw new IOException("Character '" + c + "' in AVA appears without escape");
            } else if (c == ' ') {
                spaces++;
            } else {
                spaces = 0;
            }
            isPrintable &= isPrintable(c);
            value.append(c);
            at++;
        }
        return value(type, value.substring(0, value.length() - spaces), isPrintable);
    }

    private static byte[] value(String type, String value, boolean isPrintable) {
        if (type.equals("1.2.840.113549.1.9.1") || type.equals("0.9.2342.19200300.100.1.25")) return Der.encode(Der.IA5, value.getBytes(StandardCharsets.US_ASCII));
        return isPrintable ? Der.encode(Der.PRINTABLE, value.getBytes(StandardCharsets.US_ASCII)) : Der.encode(Der.UTF8, value.getBytes(StandardCharsets.UTF_8));
    }

    private static boolean isPrintable(char c) {
        return c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c >= '0' && c <= '9' || " '()+,-./:=?".indexOf(c) >= 0;
    }

    /** The last one, or null. */
    public String commonName() {
        for (int i = parts.size() - 1; i >= 0; i--) for (Pair pair : parts.get(i)) if (pair.type.equals("2.5.4.3")) return words(pair);
        return null;
    }

    // From here on, a name for people.

    public String getName() {
        return toString();
    }

    public String getName(String format) {
        if (format != null) {
            if (format.equalsIgnoreCase(RFC1779)) return text(OLD, Collections.emptyMap());
            if (format.equalsIgnoreCase(RFC2253)) return text(NEW, Collections.emptyMap());
            if (format.equalsIgnoreCase(CANONICAL)) return canonical();
        }
        throw new IllegalArgumentException("invalid format specified");
    }

    public String getName(String format, Map<String, String> oidMap) {
        if (oidMap == null) throw new NullPointerException("provided null OID map");
        if (format != null) {
            if (format.equalsIgnoreCase(RFC1779)) return text(OLD, oidMap);
            if (format.equalsIgnoreCase(RFC2253)) return text(NEW, oidMap);
        }
        throw new IllegalArgumentException("invalid format specified");
    }

    public String toString() {
        return text(USUAL, Collections.emptyMap());
    }

    private String text(int format, Map<String, String> names) {
        StringBuilder all = new StringBuilder();
        for (int i = parts.size() - 1; i >= 0; i--) {
            List<Pair> pairs = parts.get(i);
            for (int n = 0; n < pairs.size(); n++) {
                if (n > 0) all.append(format == NEW ? "+" : " + ");
                Pair pair = pairs.get(n);
                String word = word(pair.type, format, names);
                boolean isNumber = word == null;
                all.append(isNumber ? format == NEW ? pair.type : "OID." + pair.type : word).append('=');
                all.append(format == NEW ? escaped(pair, isNumber) : inQuotes(pair));
            }
            if (i > 0) all.append(format == NEW ? "," : ", ");
        }
        return all.toString();
    }

    /** Null if there is none. */
    private static String word(String type, int format, Map<String, String> names) {
        String name = names.get(type);
        if (name == null) {
            for (String[] known : TYPES) if (known[1].equals(type) && (known[2].charAt(0) - '0' & format) != 0) return known[0];
            return null;
        }
        if (name.isEmpty()) throw new IllegalArgumentException("keyword cannot be empty");
        name = name.trim();
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            boolean isLetter = c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z';
            if (i == 0 && !isLetter) throw new IllegalArgumentException("keyword does not start with letter");
            if (!isLetter && (c < '0' || c > '9') && c != '_') throw new IllegalArgumentException("keyword character is not a letter, digit, or underscore");
        }
        return name;
    }

    private static String digits(byte[] value) {
        StringBuilder all = new StringBuilder("#");
        for (byte b : value) all.append(Character.forDigit(b >> 4 & 15, 16)).append(Character.forDigit(b & 15, 16));
        return all.toString();
    }

    private static byte[] content(Pair pair) {
        try {
            return new Der(pair.value).content();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Null if the value is no text. */
    private static String words(Pair pair) {
        byte[] bytes = content(pair);
        return switch (pair.value[0]) {
            case Der.UTF8 -> new String(bytes, StandardCharsets.UTF_8);
            case Der.PRINTABLE, Der.IA5, Der.GENERAL -> new String(bytes, StandardCharsets.US_ASCII);
            case Der.T61 -> new String(bytes, StandardCharsets.ISO_8859_1);
            case Der.BMP -> new String(bytes, StandardCharsets.UTF_16BE);
            case Der.UNIVERSAL -> wide(bytes);
            default -> null;
        };
    }

    private static String wide(byte[] bytes) {
        StringBuilder all = new StringBuilder();
        for (int i = 0; i < bytes.length; i += 4) {
            int c = -1;
            if (i + 4 <= bytes.length) c = bytes[i] << 24 | (bytes[i + 1] & 0xFF) << 16 | (bytes[i + 2] & 0xFF) << 8 | bytes[i + 3] & 0xFF;
            if (c < 0 || c > 0x10FFFF) all.append('\ufffd');
            else all.appendCodePoint(c);
        }
        return all.toString();
    }

    private static String inQuotes(Pair pair) {
        String text = words(pair);
        if (text == null) return digits(pair.value);
        boolean isQuoted = text.length() > 1 && text.startsWith("\"") && text.endsWith("\"");
        StringBuilder all = new StringBuilder();
        boolean needs = false;
        boolean isSpace = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (isPrintable(c) || ",+=\n<>#;\\\"".indexOf(c) >= 0) {
                if ((c == ' ' || c == '\n') && i == 0 || ",+=\n<>#;\\\"".indexOf(c) >= 0) needs = true;
                if (c != ' ' && c != '\n') isSpace = false;
                else {
                    if (isSpace) needs = true;
                    isSpace = true;
                }
                if (c == '\\' || c == '"' && !(isQuoted && (i == 0 || i == text.length() - 1))) all.append('\\');
            } else {
                isSpace = false;
            }
            all.append(c);
        }
        if (!all.isEmpty()) {
            char last = all.charAt(all.length() - 1);
            if (last == ' ' || last == '\n') needs = true;
        }
        return needs && !isQuoted ? '"' + all.toString() + '"' : all.toString();
    }

    private static String escaped(Pair pair, boolean isNumber) {
        int tag = pair.value[0];
        if (isNumber || tag != Der.UTF8 && tag != Der.PRINTABLE && tag != Der.IA5 && tag != Der.GENERAL && tag != Der.T61 && tag != Der.BMP) return digits(pair.value);
        String text = tag == Der.UTF8 || tag == Der.BMP ? words(pair) : new String(content(pair), StandardCharsets.ISO_8859_1);
        StringBuilder all = new StringBuilder();
        int first = 0;
        while (first < text.length() && (text.charAt(first) == ' ' || text.charAt(first) == '\r')) first++;
        int last = text.length() - 1;
        while (last >= 0 && (text.charAt(last) == ' ' || text.charAt(last) == '\r')) last--;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == 0) {
                all.append("\\00");
                continue;
            }
            if (",=+<>#;\"\\".indexOf(c) >= 0 || i < first || i > last) all.append('\\');
            all.append(c);
        }
        return all.toString();
    }

    private String canonical() {
        if (canonical != null) return canonical;
        StringBuilder all = new StringBuilder();
        for (int i = parts.size() - 1; i >= 0; i--) {
            String[] pairs = new String[parts.get(i).size()];
            for (int n = 0; n < pairs.length; n++) pairs[n] = canonical(parts.get(i).get(n));
            // Those with a name come first.
            Arrays.sort(pairs, Comparator.comparing((String pair) -> Character.isDigit(pair.charAt(0))).thenComparing(Comparator.naturalOrder()));
            all.append(String.join("+", pairs));
            if (i > 0) all.append(',');
        }
        return canonical = all.toString();
    }

    private static String canonical(Pair pair) {
        String word = word(pair.type, NEW, Collections.emptyMap());
        StringBuilder all = new StringBuilder(word == null ? pair.type : word).append('=');
        int tag = pair.value[0];
        if (word == null || tag != Der.UTF8 && tag != Der.PRINTABLE) {
            all.append(digits(pair.value));
        } else {
            String text = tag == Der.UTF8 ? words(pair) : new String(content(pair), StandardCharsets.ISO_8859_1);
            boolean isSpace = false;
            StringBuilder value = new StringBuilder();
            for (int i = 0; i < text.length(); i++) {
                char c = text.charAt(i);
                boolean isSign = ",+<>;\"\\".indexOf(c) >= 0;
                if (isPrintable(c) || isSign || i == 0 && c == '#') {
                    if (isSign || i == 0 && c == '#') value.append('\\');
                    if (c != ' ') {
                        isSpace = false;
                        value.append(c);
                    } else if (!isSpace) {
                        isSpace = true;
                        value.append(c);
                    }
                } else {
                    isSpace = false;
                    value.append(c);
                }
            }
            all.append(value.toString().trim());
        }
        String one = all.toString().toUpperCase(Locale.US).toLowerCase(Locale.US);
        return Normalizer.normalize(one, Normalizer.Form.NFKD);
    }

    /** The order of a set. */
    private static int compare(byte[] a, byte[] b) {
        for (int i = 0; i < a.length && i < b.length; i++) if (a[i] != b[i]) return (a[i] & 0xFF) - (b[i] & 0xFF);
        return a.length - b.length;
    }

    public byte[] getEncoded() {
        try {
            byte[][] all = new byte[parts.size()][];
            for (int i = 0; i < all.length; i++) {
                List<Pair> pairs = parts.get(i);
                byte[][] each = new byte[pairs.size()][];
                for (int n = 0; n < each.length; n++) each[n] = pairs.get(n).encoded();
                Arrays.sort(each, X500Name::compare);
                all[i] = Der.encode(Der.SET, each);
            }
            return Der.encode(Der.SEQUENCE, all);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    public boolean equals(Object o) {
        return this == o || o instanceof X500Name other && canonical().equals(other.canonical());
    }

    public int hashCode() {
        return canonical().hashCode();
    }
}
