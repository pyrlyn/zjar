package java.net;

public abstract class Authenticator {
    public enum RequestorType {
        PROXY,
        SERVER
    }

    private static volatile Authenticator all;

    private String host;
    private InetAddress site;
    private int port = -1;
    private String protocol;
    private String prompt;
    private String scheme;
    private URL url;
    private RequestorType type = RequestorType.SERVER;

    public Authenticator() {}

    public static synchronized void setDefault(Authenticator a) {
        all = a;
    }

    public static Authenticator getDefault() {
        return all;
    }

    public static PasswordAuthentication requestPasswordAuthentication(InetAddress addr, int port, String protocol, String prompt, String scheme) {
        return requestPasswordAuthentication(null, addr, port, protocol, prompt, scheme);
    }

    public static PasswordAuthentication requestPasswordAuthentication(String host, InetAddress addr, int port, String protocol, String prompt, String scheme) {
        return requestPasswordAuthentication(host, addr, port, protocol, prompt, scheme, null, RequestorType.SERVER);
    }

    public static PasswordAuthentication requestPasswordAuthentication(String host, InetAddress addr, int port, String protocol, String prompt, String scheme, URL url, RequestorType reqType) {
        return requestPasswordAuthentication(null, host, addr, port, protocol, prompt, scheme, url, reqType);
    }

    public static PasswordAuthentication requestPasswordAuthentication(Authenticator authenticator, String host, InetAddress addr, int port, String protocol, String prompt, String scheme, URL url, RequestorType reqType) {
        Authenticator one = authenticator == null ? all : authenticator;
        return one == null ? null : one.requestPasswordAuthenticationInstance(host, addr, port, protocol, prompt, scheme, url, reqType);
    }

    public PasswordAuthentication requestPasswordAuthenticationInstance(String host, InetAddress addr, int port, String protocol, String prompt, String scheme, URL url, RequestorType reqType) {
        synchronized (this) {
            this.host = host;
            site = addr;
            this.port = port;
            this.protocol = protocol;
            this.prompt = prompt;
            this.scheme = scheme;
            this.url = url;
            type = reqType;
            return getPasswordAuthentication();
        }
    }

    protected final String getRequestingHost() {
        return host;
    }

    protected final InetAddress getRequestingSite() {
        return site;
    }

    protected final int getRequestingPort() {
        return port;
    }

    protected final String getRequestingProtocol() {
        return protocol;
    }

    protected final String getRequestingPrompt() {
        return prompt;
    }

    protected final String getRequestingScheme() {
        return scheme;
    }

    protected PasswordAuthentication getPasswordAuthentication() {
        return null;
    }

    protected URL getRequestingURL() {
        return url;
    }

    protected RequestorType getRequestorType() {
        return type;
    }
}
