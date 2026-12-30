package java.util;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.io.StringReader;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CoderResult;
import java.nio.charset.MalformedInputException;
import java.nio.charset.StandardCharsets;
import sun.util.ResourceBundleEnumeration;

public class PropertyResourceBundle extends ResourceBundle {
    private final Map<String, Object> values;

    public PropertyResourceBundle(InputStream stream) throws IOException {
        this(new StringReader(textOf(stream)));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public PropertyResourceBundle(Reader reader) throws IOException {
        Properties properties = new Properties();
        properties.load(reader);
        values = new HashMap(properties);
    }

    /** UTF-8, or ISO-8859-1 when it is not that. */
    private static String textOf(InputStream stream) throws IOException {
        if (stream == null) throw new NullPointerException();
        byte[] bytes = stream.readAllBytes();
        CharsetDecoder decoder = StandardCharsets.UTF_8.newDecoder();
        ByteBuffer in = ByteBuffer.wrap(bytes);
        CharBuffer out = CharBuffer.allocate(bytes.length);
        CoderResult result = decoder.decode(in, out, false);
        if (result.isError()) return new String(bytes, StandardCharsets.ISO_8859_1);
        if (in.hasRemaining()) throw new MalformedInputException(in.remaining());
        return out.flip().toString();
    }

    public Object handleGetObject(String key) {
        if (key == null) throw new NullPointerException();
        return values.get(key);
    }

    public Enumeration<String> getKeys() {
        return new ResourceBundleEnumeration(values.keySet(), parent == null ? null : parent.getKeys());
    }

    protected Set<String> handleKeySet() {
        return values.keySet();
    }
}
