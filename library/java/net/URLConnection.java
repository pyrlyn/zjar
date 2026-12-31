package java.net;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import sun.net.www.Fields;

public abstract class URLConnection {
    private static boolean defaultInteraction;
    private static volatile boolean defaultCaches = true;
    private static final Map<String, Boolean> cachesOf = new ConcurrentHashMap<>();
    private static FileNameMap names = ContentTypes.MAP;

    protected URL url;
    protected boolean doInput = true;
    protected boolean doOutput;
    protected boolean allowUserInteraction = defaultInteraction;
    protected boolean useCaches;
    protected long ifModifiedSince;
    protected boolean connected;
    private int connectTimeout;
    private int readTimeout;
    private Fields requests;

    protected URLConnection(URL url) {
        this.url = url;
        useCaches = url == null ? defaultCaches : getDefaultUseCaches(url.getProtocol());
    }

    public static synchronized FileNameMap getFileNameMap() {
        return names;
    }

    public static synchronized void setFileNameMap(FileNameMap map) {
        names = map;
    }

    public abstract void connect() throws IOException;

    private void needUnconnected() {
        if (connected) throw new IllegalStateException("Already connected");
    }

    private static int checked(int timeout) {
        if (timeout < 0) throw new IllegalArgumentException("timeout can not be negative");
        return timeout;
    }

    public void setConnectTimeout(int timeout) {
        connectTimeout = checked(timeout);
    }

    public int getConnectTimeout() {
        return connectTimeout;
    }

    public void setReadTimeout(int timeout) {
        readTimeout = checked(timeout);
    }

    public int getReadTimeout() {
        return readTimeout;
    }

    public URL getURL() {
        return url;
    }

    public int getContentLength() {
        long length = getContentLengthLong();
        return length > Integer.MAX_VALUE ? -1 : (int) length;
    }

    public long getContentLengthLong() {
        return getHeaderFieldLong("content-length", -1);
    }

    public String getContentType() {
        return getHeaderField("content-type");
    }

    public String getContentEncoding() {
        return getHeaderField("content-encoding");
    }

    public long getExpiration() {
        return getHeaderFieldDate("expires", 0);
    }

    public long getDate() {
        return getHeaderFieldDate("date", 0);
    }

    public long getLastModified() {
        return getHeaderFieldDate("last-modified", 0);
    }

    public String getHeaderField(String name) {
        return null;
    }

    public Map<String, List<String>> getHeaderFields() {
        return Collections.emptyMap();
    }

    public int getHeaderFieldInt(String name, int defaultValue) {
        try {
            return Integer.parseInt(getHeaderField(name));
        } catch (Exception e) {
            return defaultValue;
        }
    }

    public long getHeaderFieldLong(String name, long defaultValue) {
        try {
            return Long.parseLong(getHeaderField(name));
        } catch (Exception e) {
            return defaultValue;
        }
    }

    @SuppressWarnings("deprecation")
    public long getHeaderFieldDate(String name, long defaultValue) {
        try {
            return Date.parse(getHeaderField(name));
        } catch (Exception e) {
            return defaultValue;
        }
    }

    public String getHeaderFieldKey(int n) {
        return null;
    }

    public String getHeaderField(int n) {
        return null;
    }

    public InputStream getInputStream() throws IOException {
        throw new UnknownServiceException("protocol doesn't support input");
    }

    public OutputStream getOutputStream() throws IOException {
        throw new UnknownServiceException("protocol doesn't support output");
    }

    public String toString() {
        return getClass().getName() + ":" + url;
    }

    public void setDoInput(boolean doinput) {
        needUnconnected();
        doInput = doinput;
    }

    public boolean getDoInput() {
        return doInput;
    }

    public void setDoOutput(boolean dooutput) {
        needUnconnected();
        doOutput = dooutput;
    }

    public boolean getDoOutput() {
        return doOutput;
    }

    public void setAllowUserInteraction(boolean allowuserinteraction) {
        needUnconnected();
        allowUserInteraction = allowuserinteraction;
    }

    public boolean getAllowUserInteraction() {
        return allowUserInteraction;
    }

    public static void setDefaultAllowUserInteraction(boolean defaultallowuserinteraction) {
        defaultInteraction = defaultallowuserinteraction;
    }

    public static boolean getDefaultAllowUserInteraction() {
        return defaultInteraction;
    }

    public void setUseCaches(boolean usecaches) {
        needUnconnected();
        useCaches = usecaches;
    }

    public boolean getUseCaches() {
        return useCaches;
    }

    public void setIfModifiedSince(long ifmodifiedsince) {
        needUnconnected();
        ifModifiedSince = ifmodifiedsince;
    }

    public long getIfModifiedSince() {
        return ifModifiedSince;
    }

    public boolean getDefaultUseCaches() {
        return defaultCaches;
    }

    public void setDefaultUseCaches(boolean defaultusecaches) {
        defaultCaches = defaultusecaches;
    }

    public static void setDefaultUseCaches(String protocol, boolean defaultVal) {
        cachesOf.put(protocol.toLowerCase(Locale.US), defaultVal);
    }

    public static boolean getDefaultUseCaches(String protocol) {
        Boolean its = cachesOf.get(protocol.toLowerCase(Locale.US));
        return its != null ? its : defaultCaches;
    }

    private Fields requests(String key) {
        needUnconnected();
        if (key == null) throw new NullPointerException("key is null");
        if (requests == null) requests = new Fields();
        return requests;
    }

    public void setRequestProperty(String key, String value) {
        requests(key).set(key, value);
    }

    public void addRequestProperty(String key, String value) {
        requests(key).add(key, value);
    }

    public String getRequestProperty(String key) {
        needUnconnected();
        return requests == null || key == null ? null : requests.get(key);
    }

    public Map<String, List<String>> getRequestProperties() {
        needUnconnected();
        return requests == null ? Collections.emptyMap() : requests.all();
    }

    @Deprecated
    public static void setDefaultRequestProperty(String key, String value) {}

    @Deprecated
    public static String getDefaultRequestProperty(String key) {
        return null;
    }

    public static String guessContentTypeFromName(String fname) {
        return getFileNameMap().getContentTypeFor(fname);
    }

    public static String guessContentTypeFromStream(InputStream is) throws IOException {
        return ContentTypes.of(is);
    }
}
