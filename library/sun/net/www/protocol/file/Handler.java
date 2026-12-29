package sun.net.www.protocol.file;

import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLStreamHandler;
import sun.net.www.protocol.Handlers;
import sun.net.www.protocol.PathBytes;

public class Handler extends URLStreamHandler {
    private static boolean isHere(String host) {
        return host == null || host.isEmpty() || host.equalsIgnoreCase("localhost");
    }

    public URLConnection openConnection(URL u) throws IOException {
        // Java asks another computer with FTP.
        if (!isHere(u.getHost()) && !u.getHost().equals("~")) Handlers.stop("a connection with ftp");
        return new FileURLConnection(u, new File(PathBytes.decode(u.getPath())));
    }

    protected boolean hostsEqual(URL u1, URL u2) {
        if (isHere(u1.getHost()) && isHere(u2.getHost())) return true;
        return super.hostsEqual(u1, u2);
    }
}
