package java.net;

import java.io.IOException;

public class HttpRetryException extends IOException {
    private static final long serialVersionUID = -9186022286469111381L;

    private final int code;
    private String to;

    public HttpRetryException(String detail, int code) {
        super(detail);
        this.code = code;
    }

    public HttpRetryException(String detail, int code, String location) {
        this(detail, code);
        to = location;
    }

    public int responseCode() {
        return code;
    }

    public String getReason() {
        return getMessage();
    }

    public String getLocation() {
        return to;
    }
}
