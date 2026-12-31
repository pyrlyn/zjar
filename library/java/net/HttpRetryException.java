package java.net;

import java.io.IOException;

public class HttpRetryException extends IOException {
    private static final long serialVersionUID = -9186022286469111381L;

    private final int responseCode;
    private String location;

    public HttpRetryException(String detail, int responseCode) {
        super(detail);
        this.responseCode = responseCode;
    }

    public HttpRetryException(String detail, int responseCode, String location) {
        this(detail, responseCode);
        this.location = location;
    }

    public int responseCode() {
        return responseCode;
    }

    public String getReason() {
        return getMessage();
    }

    public String getLocation() {
        return location;
    }
}
