package javax.security.auth.x500;

import java.io.InputStream;
import java.io.Serializable;
import java.security.Principal;
import java.util.Collections;
import java.util.Map;
import sun.security.x509.X500Name;

public final class X500Principal implements Principal, Serializable {
    private static final long serialVersionUID = -500463348111345721L;

    public static final String RFC1779 = "RFC1779";
    public static final String RFC2253 = "RFC2253";
    public static final String CANONICAL = "CANONICAL";

    private final transient X500Name name;

    public X500Principal(String name) {
        this(name, Collections.emptyMap());
    }

    public X500Principal(String name, Map<String, String> keywordMap) {
        this.name = new X500Name(name, keywordMap);
    }

    public X500Principal(byte[] name) {
        this.name = new X500Name(name);
    }

    public X500Principal(InputStream is) {
        name = new X500Name(is);
    }

    public String getName() {
        return getName(RFC2253);
    }

    public String getName(String format) {
        return name.getName(format);
    }

    public String getName(String format, Map<String, String> oidMap) {
        return name.getName(format, oidMap);
    }

    public byte[] getEncoded() {
        return name.getEncoded();
    }

    public String toString() {
        return name.toString();
    }

    public boolean equals(Object o) {
        return this == o || o instanceof X500Principal other && name.equals(other.name);
    }

    public int hashCode() {
        return name.hashCode();
    }
}
