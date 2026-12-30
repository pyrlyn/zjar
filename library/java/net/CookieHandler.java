package java.net;

import java.io.IOException;
import java.util.List;
import java.util.Map;

public abstract class CookieHandler {
    private static CookieHandler all;

    public CookieHandler() {}

    public static synchronized CookieHandler getDefault() {
        return all;
    }

    public static synchronized void setDefault(CookieHandler cHandler) {
        all = cHandler;
    }

    public abstract Map<String, List<String>> get(URI uri, Map<String, List<String>> requestHeaders) throws IOException;

    public abstract void put(URI uri, Map<String, List<String>> responseHeaders) throws IOException;
}
