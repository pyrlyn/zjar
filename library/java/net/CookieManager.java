package java.net;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

public class CookieManager extends CookieHandler {
    private final CookieStore store;
    private CookiePolicy policy;

    public CookieManager() {
        this(null, null);
    }

    public CookieManager(CookieStore store, CookiePolicy cookiePolicy) {
        this.store = store == null ? new Cookies() : store;
        policy = cookiePolicy == null ? CookiePolicy.ACCEPT_ORIGINAL_SERVER : cookiePolicy;
    }

    public void setCookiePolicy(CookiePolicy cookiePolicy) {
        if (cookiePolicy != null) policy = cookiePolicy;
    }

    public CookieStore getCookieStore() {
        return store;
    }

    private static boolean has(String ports, int port) {
        for (String one : ports.split(",")) {
            try {
                if (Integer.parseInt(one) == port) return true;
            } catch (NumberFormatException e) {
                // Java takes no notice.
            }
        }
        return false;
    }

    private static int port(URI uri) {
        if (uri.getPort() != -1) return uri.getPort();
        return "https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80;
    }

    private static int longestFirst(HttpCookie a, HttpCookie b) {
        int order = Integer.compare(b.getPath().length(), a.getPath().length());
        return order != 0 ? order : Long.compare(a.made, b.made);
    }

    public Map<String, List<String>> get(URI uri, Map<String, List<String>> requestHeaders) throws IOException {
        if (uri == null || requestHeaders == null) throw new IllegalArgumentException("Argument is null");
        String scheme = uri.getScheme();
        boolean http = "http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme);
        String path = uri.getPath() == null || uri.getPath().isEmpty() ? "/" : uri.getPath();
        List<HttpCookie> all = new ArrayList<>();
        for (HttpCookie one : store.get(uri)) {
            if (one.getPath() == null || !path.startsWith(one.getPath())) continue;
            if (one.getSecure() && !"https".equalsIgnoreCase(scheme) || one.isHttpOnly() && !http) continue;
            String ports = one.getPortlist();
            if (ports == null || ports.isEmpty() || has(ports, port(uri))) all.add(one);
        }
        all.sort(CookieManager::longestFirst);
        List<String> values = new ArrayList<>();
        if (!all.isEmpty() && all.get(0).getVersion() > 0) values.add("$Version=\"1\"");
        for (HttpCookie one : all) values.add(one.toString());
        return Map.of("Cookie", values);
    }

    /** Whether a cookie may be kept. What it does not say comes from the address. */
    private boolean take(URI uri, HttpCookie one) {
        if (one.getPath() == null) {
            String path = uri.getPath();
            one.setPath(path == null || path.isEmpty() ? "/" : path.substring(0, path.lastIndexOf('/') + 1));
        }
        String host = uri.getHost();
        if (one.getDomain() == null && host != null) one.setDomain(host.indexOf('.') < 0 ? host + ".local" : host);
        String ports = one.getPortlist();
        if (ports != null) {
            if (ports.isEmpty()) one.setPortlist(Integer.toString(port(uri)));
            else if (!has(ports, port(uri))) return false;
        }
        try {
            return policy.shouldAccept(uri, one);
        } catch (Exception e) {
            return false;
        }
    }

    public void put(URI uri, Map<String, List<String>> responseHeaders) throws IOException {
        if (uri == null || responseHeaders == null) throw new IllegalArgumentException("Argument is null");
        for (Map.Entry<String, List<String>> field : responseHeaders.entrySet()) {
            if (!"Set-Cookie".equalsIgnoreCase(field.getKey()) && !"Set-Cookie2".equalsIgnoreCase(field.getKey())) continue;
            for (String value : field.getValue()) {
                List<HttpCookie> all;
                try {
                    all = HttpCookie.parse(value);
                } catch (IllegalArgumentException e) {
                    Logger.getLogger("java.net.CookieManager").logp(Level.SEVERE, "java.net.CookieManager", "put", "Invalid cookie for " + uri + ": " + value);
                    continue;
                }
                for (HttpCookie one : all) if (take(uri, one)) store.add(uri, one);
            }
        }
    }
}
