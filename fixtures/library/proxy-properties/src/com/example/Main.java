package com.example;

import java.net.ProxySelector;
import java.net.URI;

/** Which proxy the first selector takes from the system properties. */
public final class Main {
    private static void at(String... all) throws Exception {
        for (String one : all) {
            String proxies;
            try {
                proxies = ProxySelector.getDefault().select(new URI(one)).toString();
            } catch (IllegalArgumentException e) {
                proxies = e.toString();
            }
            System.out.println("  " + one + " -> " + proxies);
        }
    }

    private static void set(String name, String value) {
        if (value == null) System.clearProperty(name);
        else System.setProperty(name, value);
        System.out.println(name + "=" + value);
    }

    public static void main(String[] args) throws Exception {
        String[] all = {"http://x.example/", "https://x.example/", "ftp://x.example/", "http://localhost/", "http://127.0.0.1/", "http://127.1.2.3/", "http://[::1]/", "http://0.0.0.0/", "http://a.y.example/", "http://y.example/", "http://10.1.2.3/", "socket://x.example:1", "socket://localhost:1", "serversocket://x:1", "HTTP://x.example/", "gopher://x/", "https://localhost/", "ftp://localhost/"};
        String[][] steps = {{}, {"http.proxyHost", "p"}, {"http.proxyPort", "81"}, {"http.proxyPort", "bad"}, {"http.proxyPort", "70000"}, {"http.proxyPort", "-1"}, {"http.proxyPort", null}, {"http.nonProxyHosts", "*.y.example|10.*|y"}, {"http.nonProxyHosts", ""}, {"http.nonProxyHosts", "X.example"}, {"http.nonProxyHosts", "*"}, {"http.nonProxyHosts", "|"}, {"http.nonProxyHosts", "x.*e|*x.ex*"}, {"http.nonProxyHosts", null}, {"https.proxyHost", "q"}, {"ftp.proxyHost", "f"}, {"ftp.nonProxyHosts", "x*"}, {"ftp.nonProxyHosts", null}, {"http.proxyHost", null}, {"proxyHost", "old"}, {"proxyPort", "82"}, {"http.proxyPort", "83"}, {"http.proxyPort", null}, {"socksProxyHost", "s"}, {"proxyHost", null}, {"socksProxyPort", "1081"}, {"socksNonProxyHosts", "x.example"}, {"http.nonProxyHosts", "x.example"}, {"http.nonProxyHosts", ""}, {"http.proxyHost", ""}};
        for (String[] step : steps) {
            if (step.length > 0) set(step[0], step[1]);
            at(all);
        }
        at("/x", "http:/x", "mailto:a@b", "http://a_b/", "//x");
        try {
            ProxySelector.getDefault().select(null);
        } catch (IllegalArgumentException e) {
            System.out.println(e);
        }
    }
}
