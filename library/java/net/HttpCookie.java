package java.net;

import java.text.DateFormat;
import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.TimeZone;

public final class HttpCookie implements Cloneable {
    /** A year of two digits is one of the 100 years since 1970. */
    private static final String[] DATES = {"EEE, dd-MMM-yy HH:mm:ss 'GMT'", "EEE, dd MMM yy HH:mm:ss 'GMT'", "EEE MMM dd yy HH:mm:ss 'GMT'Z"};

    private final String name;
    private String value;
    private String comment;
    private String commentURL;
    private String domain;
    private String path;
    private String portlist;
    private boolean discard;
    private boolean secure;
    private boolean httpOnly;
    private long maxAge = -1;
    private int version = 1;
    final long made = System.currentTimeMillis();

    public HttpCookie(String name, String value) {
        this.name = name.trim();
        this.value = value;
        boolean good = !this.name.isEmpty() && this.name.charAt(0) != '$';
        for (int i = 0; i < this.name.length(); i++) {
            char c = this.name.charAt(i);
            if (c <= ' ' || c >= 127 || c == ',' || c == ';') good = false;
        }
        if (!good) throw new IllegalArgumentException("Illegal cookie name");
    }

    // Reading

    public static List<HttpCookie> parse(String header) {
        String low = header.toLowerCase();
        boolean second = low.startsWith("set-cookie2:");
        String text = header.substring(second ? 12 : low.startsWith("set-cookie:") ? 11 : 0);
        // The older kind has a date with a comma, so there is only one.
        if (low.contains("expires=") || !second && !low.contains("version=") && !low.contains("max-age")) return List.of(one(text, 0));
        List<HttpCookie> all = new ArrayList<>();
        int from = 0;
        boolean quoted = false;
        for (int i = 0; i <= text.length(); i++) {
            char c = i == text.length() ? ',' : text.charAt(i);
            if (c == '"') quoted = !quoted;
            if (i < text.length() && (c != ',' || quoted)) continue;
            all.add(one(text.substring(from, i), 1));
            from = i + 1;
        }
        return all;
    }

    private static String bare(String text) {
        int last = text.length() - 1;
        if (last > 1 && (text.charAt(0) == '"' || text.charAt(0) == '\'') && text.charAt(last) == text.charAt(0)) return text.substring(1, last);
        return text;
    }

    private static HttpCookie one(String text, int version) {
        HttpCookie its = null;
        for (String part : text.split(";")) {
            if (part.isEmpty()) continue;
            int is = part.indexOf('=');
            String name = (is < 0 ? part : part.substring(0, is)).trim();
            String value = is < 0 ? null : bare(part.substring(is + 1).trim());
            if (its != null) {
                its.take(name.toLowerCase(Locale.ROOT), value);
                continue;
            }
            if (value == null) throw new IllegalArgumentException("Invalid cookie name-value pair");
            its = new HttpCookie(name, value);
        }
        if (its == null) throw new IllegalArgumentException("Empty cookie header string");
        its.version = version;
        return its;
    }

    /** The first one of a name counts. */
    private void take(String name, String value) {
        switch (name) {
            case "comment" -> comment = comment == null ? value : comment;
            case "commenturl" -> commentURL = commentURL == null ? value : commentURL;
            case "discard" -> discard = true;
            case "domain" -> {
                if (domain == null) setDomain(value);
            }
            case "expires" -> {
                if (maxAge == -1) maxAge = secondsUntil(value);
            }
            case "httponly" -> httpOnly = true;
            case "max-age" -> {
                try {
                    long seconds = Long.parseLong(value);
                    if (maxAge == -1) maxAge = seconds;
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException("Illegal cookie max-age attribute");
                }
            }
            case "path" -> path = path == null ? value : path;
            case "port" -> {
                if (portlist == null) portlist = value == null ? "" : value;
            }
            case "secure" -> secure = true;
            case "version" -> {
                try {
                    setVersion(Integer.parseInt(value));
                } catch (NumberFormatException e) {
                    // Java takes no notice.
                }
            }
            default -> {}
        }
    }

    /** 0 for no date and for one that is over. */
    private long secondsUntil(String date) {
        if (date == null) return 0;
        for (String pattern : DATES) {
            SimpleDateFormat format = new SimpleDateFormat(pattern, Locale.US);
            format.setTimeZone(TimeZone.getTimeZone("GMT"));
            format.setLenient(false);
            format.set2DigitYearStart(new Date(0));
            Date its = format.parse(date, new ParsePosition(0));
            if (its != null) return Math.max(0, (its.getTime() - made) / 1000);
        }
        return 0;
    }

    // What it is

    public boolean hasExpired() {
        return maxAge == 0 || maxAge > 0 && (System.currentTimeMillis() - made) / 1000 > maxAge;
    }

    public void setComment(String purpose) {
        comment = purpose;
    }

    public String getComment() {
        return comment;
    }

    public void setCommentURL(String purpose) {
        commentURL = purpose;
    }

    public String getCommentURL() {
        return commentURL;
    }

    public void setDiscard(boolean discard) {
        this.discard = discard;
    }

    public boolean getDiscard() {
        return discard;
    }

    public void setPortlist(String ports) {
        portlist = ports;
    }

    public String getPortlist() {
        return portlist;
    }

    public void setDomain(String pattern) {
        domain = pattern == null ? null : pattern.toLowerCase(Locale.ROOT);
    }

    public String getDomain() {
        return domain;
    }

    public void setMaxAge(long expiry) {
        maxAge = expiry;
    }

    public long getMaxAge() {
        return maxAge;
    }

    public void setPath(String uri) {
        path = uri;
    }

    public String getPath() {
        return path;
    }

    public void setSecure(boolean flag) {
        secure = flag;
    }

    public boolean getSecure() {
        return secure;
    }

    public String getName() {
        return name;
    }

    public void setValue(String newValue) {
        value = newValue;
    }

    public String getValue() {
        return value;
    }

    public int getVersion() {
        return version;
    }

    public void setVersion(int v) {
        if (v != 0 && v != 1) throw new IllegalArgumentException("cookie version should be 0 or 1");
        version = v;
    }

    public boolean isHttpOnly() {
        return httpOnly;
    }

    public void setHttpOnly(boolean httpOnly) {
        this.httpOnly = httpOnly;
    }

    /** Whether a domain has a dot inside, or is the one of the hosts without a dot. */
    private static boolean isWide(String domain) {
        int dot = domain.indexOf('.', 1);
        return domain.equalsIgnoreCase(".local") || dot > 0 && dot < domain.length() - 1;
    }

    public static boolean domainMatches(String domain, String host) {
        return matches(domain, host, false);
    }

    /** `deep` is the older rule: more than one name can be in front of the domain. */
    static boolean matches(String domain, String host, boolean deep) {
        if (domain == null || host == null || domain.isEmpty() || !isWide(domain)) return false;
        if (host.indexOf('.') < 0 && (domain.equalsIgnoreCase(".local") || domain.equalsIgnoreCase(host + ".local"))) return true;
        int more = host.length() - domain.length();
        if (more < 0) return more == -1 && domain.charAt(0) == '.' && domain.regionMatches(true, 1, host, 0, host.length());
        return host.regionMatches(true, more, domain, 0, domain.length()) && (deep || host.lastIndexOf('.', more - 1) < 0);
    }

    public String toString() {
        if (version == 0) return name + "=" + value;
        StringBuilder all = new StringBuilder(name).append("=\"").append(value).append('"');
        if (path != null) all.append(";$Path=\"").append(path).append('"');
        if (domain != null) all.append(";$Domain=\"").append(domain).append('"');
        if (portlist != null) all.append(";$Port=\"").append(portlist).append('"');
        return all.toString();
    }

    public boolean equals(Object obj) {
        return obj instanceof HttpCookie other && name.equalsIgnoreCase(other.name) && (domain == null ? other.domain == null : domain.equalsIgnoreCase(other.domain)) && Objects.equals(path, other.path);
    }

    public int hashCode() {
        return name.toLowerCase().hashCode() + (domain == null ? 0 : domain.toLowerCase().hashCode()) + (path == null ? 0 : path.hashCode());
    }

    public Object clone() {
        try {
            return super.clone();
        } catch (CloneNotSupportedException e) {
            throw new RuntimeException(e.getMessage());
        }
    }
}
