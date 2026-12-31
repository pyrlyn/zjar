package jdk.internal.net.http;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Optional;
import javax.net.ssl.SSLSession;

final class HttpResponseImpl<T> implements HttpResponse<T> {
    private final HttpRequest request;
    private final Answer answer;
    private final HttpResponse<T> previous;
    private final T body;

    HttpResponseImpl(HttpRequest request, Answer answer, HttpResponse<T> previous, T body) {
        this.request = request;
        this.answer = answer;
        this.previous = previous;
        this.body = body;
    }

    public int statusCode() {
        return answer.status;
    }

    public HttpRequest request() {
        return request;
    }

    public Optional<HttpResponse<T>> previousResponse() {
        return Optional.ofNullable(previous);
    }

    public HttpHeaders headers() {
        return answer.headers;
    }

    public T body() {
        return body;
    }

    public Optional<SSLSession> sslSession() {
        return Optional.ofNullable(answer.session);
    }

    public URI uri() {
        return request.uri();
    }

    public HttpClient.Version version() {
        return HttpClient.Version.HTTP_1_1;
    }

    @Override
    public String toString() {
        return "(" + request.method() + " " + request.uri() + ") " + answer.status;
    }
}
