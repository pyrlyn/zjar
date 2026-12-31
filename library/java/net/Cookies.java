package java.net;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The cookies of a manager that was given no store. They are lost with the program. */
class Cookies implements CookieStore {
    private final List<HttpCookie> all = new ArrayList<>();
    private final Map<String, List<HttpCookie>> byDomain = new HashMap<>();
    /** By the addresses that they came from. */
    private final Map<URI, List<HttpCookie>> byPlace = new HashMap<>();

    /** An address with nothing but the host. */
    private static URI place(URI uri) {
        try {
            return new URI("http", uri.getHost(), null, null, null);
        } catch (URISyntaxException e) {
            return uri;
        }
    }

    private static <T> void put(Map<T, List<HttpCookie>> map, T key, HttpCookie cookie) {
        List<HttpCookie> its = map.computeIfAbsent(key, k -> new ArrayList<>());
        its.remove(cookie);
        its.add(cookie);
    }

    public synchronized void add(URI uri, HttpCookie cookie) {
        if (cookie == null) throw new NullPointerException("cookie is null");
        all.remove(cookie);
        if (cookie.getMaxAge() == 0) return;
        all.add(cookie);
        if (cookie.getDomain() != null) put(byDomain, cookie.getDomain(), cookie);
        if (uri != null) put(byPlace, place(uri), cookie);
    }

    /** Those of a list that are still there. The others are forgotten. */
    private void take(List<HttpCookie> from, boolean safe, List<HttpCookie> to) {
        from.removeIf(one -> !all.contains(one));
        for (HttpCookie one : List.copyOf(from)) {
            if (one.hasExpired()) {
                from.remove(one);
                all.remove(one);
            } else if ((safe || !one.getSecure()) && !to.contains(one)) {
                to.add(one);
            }
        }
    }

    public synchronized List<HttpCookie> get(URI uri) {
        if (uri == null) throw new NullPointerException("uri is null");
        List<HttpCookie> its = new ArrayList<>();
        boolean safe = "https".equalsIgnoreCase(uri.getScheme());
        String host = uri.getHost();
        for (Map.Entry<String, List<HttpCookie>> one : byDomain.entrySet()) {
            List<HttpCookie> good = new ArrayList<>();
            for (HttpCookie cookie : one.getValue()) if (HttpCookie.matches(one.getKey(), host, cookie.getVersion() == 0)) good.add(cookie);
            take(good, safe, its);
        }
        List<HttpCookie> own = byPlace.get(place(uri));
        if (own != null) take(own, safe, its);
        return Collections.unmodifiableList(its);
    }

    public synchronized List<HttpCookie> getCookies() {
        all.removeIf(HttpCookie::hasExpired);
        return Collections.unmodifiableList(new ArrayList<>(all));
    }

    public synchronized List<URI> getURIs() {
        byPlace.values().removeIf(List::isEmpty);
        return new ArrayList<>(byPlace.keySet());
    }

    public synchronized boolean remove(URI uri, HttpCookie cookie) {
        if (cookie == null) throw new NullPointerException("cookie is null");
        return all.remove(cookie);
    }

    public synchronized boolean removeAll() {
        if (all.isEmpty()) return false;
        all.clear();
        byDomain.clear();
        byPlace.clear();
        return true;
    }
}
