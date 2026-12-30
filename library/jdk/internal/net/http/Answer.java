package jdk.internal.net.http;

import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpResponse;
import javax.net.ssl.SSLSession;

/** What a server says before the body. */
final class Answer implements HttpResponse.ResponseInfo {
    final int status;
    final HttpHeaders headers;
    /** Whether the connection may be used once more. */
    final boolean keeps;
    /** Null for plain HTTP. */
    final SSLSession session;

    Answer(int status, HttpHeaders headers, boolean keeps, SSLSession session) {
        this.status = status;
        this.headers = headers;
        this.keeps = keeps;
        this.session = session;
    }

    public int statusCode() {
        return status;
    }

    public HttpHeaders headers() {
        return headers;
    }

    public HttpClient.Version version() {
        return HttpClient.Version.HTTP_1_1;
    }
}
