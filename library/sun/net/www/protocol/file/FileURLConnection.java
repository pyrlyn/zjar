package sun.net.www.protocol.file;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.util.Date;
import sun.net.www.URLConnection;
import sun.net.www.protocol.Handlers;

public class FileURLConnection extends URLConnection {
    private final File file;
    private InputStream in;
    private boolean known;
    private long length;
    private long modified;

    protected FileURLConnection(URL u, File file) {
        super(u);
        this.file = file;
    }

    public void connect() throws IOException {
        if (connected) return;
        if (file.isDirectory()) {
            // Java sorts the names as a person would.
            if (file.list() != null) Handlers.stop("the list of the files in a directory");
        }
        in = new BufferedInputStream(new FileInputStream(file.getPath()));
        connected = true;
    }

    @SuppressWarnings("deprecation")
    protected boolean findFields() {
        if (known) return true;
        try {
            connect();
        } catch (IOException e) {
            return false;
        }
        known = true;
        length = file.length();
        modified = file.lastModified();
        String type = guessContentTypeFromName(file.getPath());
        if (type != null) addField("content-type", type);
        addField("content-length", String.valueOf(length));
        // Without the zero in front of the day that a header has.
        String date = new Date(modified).toGMTString();
        String[] days = {"Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"};
        long day = Math.floorDiv(modified, 86_400_000L);
        if (modified != 0) addField("last-modified", days[(int) Math.floorMod(day + 4, 7L)] + ", " + (date.charAt(1) == ' ' ? "0" : "") + date);
        return true;
    }

    public int getContentLength() {
        findFields();
        return length > Integer.MAX_VALUE ? -1 : (int) length;
    }

    public long getContentLengthLong() {
        findFields();
        return length;
    }

    public long getLastModified() {
        findFields();
        return modified;
    }

    public synchronized InputStream getInputStream() throws IOException {
        connect();
        return in;
    }
}
