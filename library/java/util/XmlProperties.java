package java.util;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.UnsupportedEncodingException;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.Charset;
import java.nio.charset.CharsetEncoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.IllegalCharsetNameException;
import java.nio.charset.StandardCharsets;
import java.nio.charset.UnsupportedCharsetException;
import jdk.internal.org.xml.sax.SAXException;
import jdk.internal.org.xml.sax.SAXParseException;

/** Properties as an XML document: `Properties.loadFromXML` and `storeToXML`. */
final class XmlProperties {
    private static final String DTD = "http://java.sun.com/dtd/properties.dtd";
    private static final String DOCTYPE = "<!DOCTYPE properties SYSTEM \"" + DTD + "\">";

    private final Properties properties;
    private char[] text;
    private int length;
    private int at;

    /** The entry that takes the text now, or null. */
    private String key;
    private final StringBuilder value = new StringBuilder();
    private boolean commented;
    private boolean declared;

    private XmlProperties(Properties properties) {
        this.properties = properties;
    }

    static void store(Properties properties, OutputStream stream, String comment, Charset charset) throws IOException {
        for (Map.Entry<Object, Object> entry : properties.entrySet()) {
            if (!(entry.getKey() instanceof String) || !(entry.getValue() instanceof String)) {
                throw new ClassCastException("Keys and values in Properties must be Strings");
            }
        }
        CharsetEncoder encoder = charset.newEncoder();
        StringBuilder out = new StringBuilder("<?xml version=\"1.0\" encoding=\"").append(charset.name()).append("\"?>\n");
        out.append(DOCTYPE).append("\n<properties>\n");
        if (comment != null) {
            out.append("<comment>");
            escape(out, comment, encoder, false);
            out.append("</comment>\n");
        }
        for (Map.Entry<Object, Object> entry : properties.entrySet()) {
            out.append("<entry key=\"");
            escape(out, (String) entry.getKey(), encoder, true);
            out.append("\">");
            escape(out, (String) entry.getValue(), encoder, false);
            out.append("</entry>\n");
        }
        BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(stream, encoder));
        writer.append(out).append("</properties>\n").flush();
    }

    private static void escape(StringBuilder out, String text, CharsetEncoder encoder, boolean quoted) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '<') out.append("&lt;");
            else if (c == '>') out.append("&gt;");
            else if (c == '&') out.append("&amp;");
            else if (c == '"' && quoted) out.append("&quot;");
            else if (encoder.canEncode(c)) out.append(c);
            else out.append("&#x").append(Integer.toHexString(c)).append(';');
        }
    }

    static void load(Properties properties, InputStream stream) throws IOException {
        XmlProperties reader = new XmlProperties(properties);
        try {
            // Java leaves the stream open when it refuses the first line.
            reader.decode(stream);
        } catch (SAXException e) {
            throw new InvalidPropertiesFormatException(e);
        }
        try {
            reader.document();
        } catch (SAXException e) {
            stream.close();
            throw new InvalidPropertiesFormatException(e);
        }
        // Java closes it twice: the parser, and the properties after it.
        stream.close();
        stream.close();
    }

    private static SAXParseException wrong() {
        return new SAXParseException("");
    }

    private static SAXParseException invalid(String message) {
        return new SAXParseException(message);
    }

    /** Finds how the bytes are encoded (XML 1.0, appendix F), and makes the text of them. */
    private void decode(InputStream stream) throws IOException, SAXException {
        byte[] bytes = stream.readAllBytes();
        int first = at(bytes, 0), second = at(bytes, 1);
        Charset charset = StandardCharsets.UTF_8;
        int mark = 0;
        boolean known = true;
        if (first == 0xFE && second == 0xFF || first == 0xFF && second == 0xFE) {
            charset = first == 0xFE ? StandardCharsets.UTF_16BE : StandardCharsets.UTF_16LE;
            mark = 2;
        } else if (first == 0xEF && second == 0xBB && at(bytes, 2) == 0xBF) {
            mark = 3;
        } else if (first == 0 && second == '<') {
            charset = StandardCharsets.UTF_16BE;
        } else if (first == '<' && second == 0) {
            charset = StandardCharsets.UTF_16LE;
        } else if (first == 0x4C && second == 0x6F && at(bytes, 2) == 0xA7 && at(bytes, 3) == 0x94) {
            stream.close();
            throw new UnsupportedEncodingException("UTF-32 (or UCS-4) encoding not supported.");
        } else {
            known = false;
        }
        text(bytes, mark, charset);
        if (!starts("<?xml") || length <= 5 || !isSpace(text[5])) return;
        at = 5;
        String encoding = declaration();
        if (encoding == null || known) return;
        int begin = at;
        encoding = encoding.toUpperCase(Locale.ROOT);
        if (encoding.startsWith("UTF-16")) throw wrong();
        try {
            charset = Charset.forName(encoding);
        } catch (IllegalCharsetNameException | UnsupportedCharsetException e) {
            throw new UnsupportedEncodingException(encoding);
        }
        if (charset == StandardCharsets.UTF_8) return;
        text(bytes, 0, charset);
        at = begin;
    }

    private static int at(byte[] bytes, int i) {
        return i < bytes.length ? bytes[i] & 0xFF : -1;
    }

    /** The text ends where bytes are wrong in UTF-8. Then the document has no end, which is an error too. */
    private void text(byte[] bytes, int from, Charset charset) {
        CodingErrorAction action = charset == StandardCharsets.UTF_8 ? CodingErrorAction.REPORT : CodingErrorAction.REPLACE;
        CharBuffer all = CharBuffer.allocate(bytes.length - from);
        charset.newDecoder().onMalformedInput(action).onUnmappableCharacter(action)
            .decode(ByteBuffer.wrap(bytes, from, bytes.length - from), all, true);
        text = all.array();
        length = all.position();
    }

    /** The name of the encoding in the first line, or null. */
    private String declaration() throws SAXException {
        String encoding = null;
        int next = 0;
        for (;;) {
            spaces();
            if (starts("?>")) break;
            String name = name(), given = literal(true);
            int place = name.equals("version") ? 0 : name.equals("encoding") ? 1 : name.equals("standalone") ? 2 : -1;
            if (place < next || next == 0 && place != 0) throw wrong();
            if (place == 0 && !given.equals("1.0") || place == 2 && !given.equals("yes") && !given.equals("no")) throw wrong();
            if (place == 1) encoding = given;
            next = place + 1;
        }
        if (next == 0) throw wrong();
        at += 2;
        return encoding;
    }

    private void document() throws SAXException {
        boolean known = false, done = false;
        for (;;) {
            spaces();
            if (at == length && done) return;
            if (starts("<!--")) {
                comment();
            } else if (starts("<?")) {
                instruction();
            } else if (!done && starts("<!DOCTYPE")) {
                at += 9;
                type();
            } else if (!done && at + 1 < length && text[at] == '<' && isFirst(text[at + 1])) {
                at++;
                content();
                done = true;
            } else {
                throw wrong();
            }
        }
    }

    private void type() throws SAXException {
        if (!isSpace(peek())) throw wrong();
        spaces();
        boolean right = name().equals("properties");
        spaces();
        String system = null;
        if (starts("SYSTEM") || starts("PUBLIC")) {
            boolean open = text[at] == 'P';
            at += 6;
            if (open) literal(false);
            system = literal(false);
        }
        spaces();
        if (!right || !DTD.equals(system)) {
            throw invalid("An XML properties document must contain the DOCTYPE declaration as defined by java.util.Properties.");
        }
        if (peek() == '[') {
            throw invalid("Internal DTD subset is not allowed. The Properties XML document must have the following DOCTYPE declaration: \n" + DOCTYPE);
        }
        if (peek() != '>') throw wrong();
        at++;
        declared = true;
    }

    /** The root, from its name to its end, with all that is in it. */
    private void content() throws SAXException {
        ArrayList<String> open = new ArrayList<>();
        begin(open);
        while (!open.isEmpty()) {
            int c = peek();
            if (c == '<') {
                if (starts("<!--")) {
                    comment();
                } else if (starts("<![CDATA[")) {
                    at += 9;
                    while (!starts("]]>")) put(character());
                    at += 3;
                } else if (starts("<?")) {
                    instruction();
                } else if (starts("</")) {
                    at += 2;
                    String name = name();
                    spaces();
                    if (peek() != '>' || !name.equals(open.remove(open.size() - 1))) throw wrong();
                    at++;
                    end();
                } else {
                    at++;
                    begin(open);
                }
            } else if (c == '&') {
                put(reference(false));
            } else {
                put(character());
            }
        }
    }

    private void begin(List<String> open) throws SAXException {
        String name = name(), given = null;
        for (;;) {
            spaces();
            int c = peek();
            if (c == '>' || c == '/') break;
            String attribute = name(), text = literal(true);
            if (given == null && attribute.equals("key")) given = text;
        }
        boolean empty = text[at++] == '/';
        if (empty && peek() != '>') throw wrong();
        if (empty) at++;
        element(name, given, open.isEmpty());
        if (empty) end();
        else open.add(name);
    }

    private void element(String name, String given, boolean root) throws SAXException {
        if (root) {
            if (!declared) throw invalid("An XML properties document must contain the DOCTYPE declaration as defined by java.util.Properties.");
            if (!name.equals("properties")) throw invalid("Document root element \"" + name + "\", must match DOCTYPE root \"properties\"");
        } else if (name.equals("entry")) {
            if (given == null) throw invalid("Attribute \"key\" is required and must be specified for element type \"entry\"");
            key = given;
        } else if (name.equals("comment")) {
            if (commented) {
                throw invalid("Only one comment element may be allowed. The content of element type \"properties\" must match \"(comment?,entry*)\"");
            }
            commented = true;
        } else {
            throw invalid("Element type \"" + name + "\" must be declared.");
        }
    }

    /** At the end of any element, as in Java: an entry ends with the first element in it. */
    private void end() {
        if (key != null) properties.setProperty(key, value.toString());
        key = null;
        value.setLength(0);
    }

    private void put(int c) {
        if (key != null && c >= 0) value.append((char) c);
    }

    private void comment() throws SAXException {
        at += 4;
        while (!starts("--")) character();
        at += 2;
        if (peek() != '>') throw wrong();
        at++;
    }

    private void instruction() throws SAXException {
        at += 2;
        if (name().equalsIgnoreCase("xml")) throw wrong();
        while (!starts("?>")) character();
        at += 2;
    }

    /** One character, or the end of a line. */
    private char character() throws SAXException {
        int c = peek();
        at++;
        if (c != '\r') return (char) c;
        if (at < length && text[at] == '\n') at++;
        return '\n';
    }

    /** What & and a name or number stand for, or -1 for a name that the document does not explain. */
    private int reference(boolean attribute) throws SAXException {
        at++;
        if (peek() != '#') {
            String name = peek() == ';' ? "" : name();
            if (peek() != ';') throw wrong();
            at++;
            switch (name) {
                case "lt": return '<';
                case "gt": return '>';
                case "amp": return '&';
                case "quot": return '"';
                case "apos": return '\'';
                default:
                    if (attribute) throw wrong();
                    return -1;
            }
        }
        at++;
        int radix = peek() == 'x' ? 16 : 10, number = 0;
        if (radix == 16) at++;
        int begin = at;
        for (int c = peek(); c != ';'; c = peek()) {
            int digit = c < 0x80 ? Character.digit(c, radix) : -1;
            number = number * radix + digit;
            if (digit < 0 || number >= 0xFFFF) throw wrong();
            at++;
        }
        if (at++ == begin) throw wrong();
        return number;
    }

    /** A text in quotes, for an attribute after a =. */
    private String literal(boolean attribute) throws SAXException {
        spaces();
        if (attribute) {
            if (peek() != '=') throw wrong();
            at++;
            spaces();
        }
        int quote = peek();
        if (quote != '"' && quote != '\'') throw wrong();
        at++;
        StringBuilder all = new StringBuilder();
        for (int c = peek(); c != quote; c = peek()) {
            if (attribute && c == '<') throw wrong();
            if (attribute && c == '&') {
                all.append((char) reference(true));
            } else {
                char one = character();
                all.append(isSpace(one) ? ' ' : one);
            }
        }
        at++;
        return all.toString();
    }

    private String name() throws SAXException {
        if (!isFirst(peek())) throw wrong();
        int begin = at;
        while (isFirst(peek()) || Character.isDigit((char) peek()) || peek() == '-' || peek() == '.') at++;
        return new String(text, begin, at - begin);
    }

    private static boolean isFirst(int c) {
        return Character.isLetter((char) c) || c == '_' || c == ':';
    }

    private static boolean isSpace(int c) {
        return c == ' ' || c == '\t' || c == '\n' || c == '\r';
    }

    private void spaces() {
        while (at < length && isSpace(text[at])) at++;
    }

    /** The next character. Nothing that needs one can be at the end, which Java sees in a U+FFFF too. */
    private int peek() throws SAXException {
        if (at >= length || text[at] == 0xFFFF) throw wrong();
        return text[at];
    }

    private boolean starts(String wanted) {
        if (length - at < wanted.length()) return false;
        for (int i = 0; i < wanted.length(); i++) if (text[at + i] != wanted.charAt(i)) return false;
        return true;
    }
}
