package sun.net.www.protocol;

import java.net.URL;

final class MailHandler extends OtherHandler {
    MailHandler() {
        super(-1);
    }

    @SuppressWarnings("deprecation")
    protected void parseURL(URL u, String spec, int start, int limit) {
        String person = start < limit ? spec.substring(start, limit) : "";
        if (person.isBlank()) throw new RuntimeException("No email address");
        setURL(u, u.getProtocol(), "", -1, person, null);
    }
}
