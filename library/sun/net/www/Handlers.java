package sun.net.www;

import java.net.URLStreamHandler;

/** The protocols that Java knows. */
public final class Handlers {
    private Handlers() {}

    public static URLStreamHandler of(String protocol) {
        return switch (protocol) {
            case "file" -> new sun.net.www.protocol.file.Handler();
            case "jar" -> new sun.net.www.protocol.jar.Handler();
            case "http" -> new sun.net.www.protocol.http.Handler();
            case "https" -> new sun.net.www.protocol.https.Handler();
            case "ftp" -> new OtherHandler(21);
            case "jmod", "jrt" -> new OtherHandler(-1);
            case "mailto" -> new MailHandler();
            default -> null;
        };
    }

    public static native void stop(String what);
}
