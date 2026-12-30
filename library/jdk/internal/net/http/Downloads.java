package jdk.internal.net.http;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.http.HttpHeaders;
import java.net.http.HttpResponse;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Locale;

/** What the fields of an answer say about its body: the charset and the name of the file. */
public final class Downloads {
    private Downloads() {}

    public static Charset charset(HttpHeaders headers) {
        String type = headers.firstValue("Content-Type").orElse("");
        for (String part : type.split(";")) {
            String text = part.trim();
            if (!text.regionMatches(true, 0, "charset", 0, 7)) continue;
            String value = text.substring(7).trim();
            if (!value.startsWith("=")) continue;
            value = value.substring(1).trim();
            if (value.length() > 1 && value.startsWith("\"") && value.endsWith("\"")) value = value.substring(1, value.length() - 1);
            try {
                return Charset.forName(value);
            } catch (IllegalArgumentException e) {
                break;
            }
        }
        return StandardCharsets.UTF_8;
    }

    public static List<OpenOption> options(OpenOption... options) {
        List<OpenOption> all = List.of(options);
        if (all.contains(StandardOpenOption.DELETE_ON_CLOSE) || all.contains(StandardOpenOption.READ)) throw new IllegalArgumentException("invalid openOptions: " + all);
        return all;
    }

    public static void check(Path directory) {
        if (Files.notExists(directory)) throw new IllegalArgumentException("non-existent directory: " + directory);
        if (!Files.isDirectory(directory)) throw new IllegalArgumentException("not a directory: " + directory);
        if (!Files.isWritable(directory)) throw new IllegalArgumentException("non-writable directory: " + directory);
    }

    /** In the directory, whatever the server says. */
    public static Path place(Path directory, HttpResponse.ResponseInfo info) {
        try {
            String said = " in response [" + info.statusCode() + ", " + info.headers() + "]";
            String field = info.headers().firstValue("Content-Disposition").orElse(null);
            if (field == null) throw new IOException("No Content-Disposition header" + said);
            if (!field.regionMatches(true, 0, "attachment;", 0, 11)) throw new IOException("Unknown Content-Disposition type" + said);
            String name = name(field);
            if (name == null) throw new IOException("Bad Content-Disposition filename parameter" + said);
            name = name.substring(Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\')) + 1);
            if (List.of("", ".", "..", "~", "|").contains(name)) throw new IOException("Prohibited Content-Disposition filename parameter:" + name + said);
            return directory.resolve(name);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static int skip(String field, int at) {
        while (at < field.length() && (field.charAt(at) == ' ' || field.charAt(at) == '\t')) at++;
        return at;
    }

    /** What is after `filename=`, or null. */
    private static String name(String field) throws IOException {
        int at = field.toLowerCase(Locale.ROOT).indexOf("filename");
        if (at < 0) return null;
        at = skip(field, at + 8);
        if (at == field.length() || field.charAt(at) != '=') return null;
        at = skip(field, at + 1);
        StringBuilder name = new StringBuilder();
        if (at < field.length() && field.charAt(at) == '"') {
            for (at++; at < field.length() && field.charAt(at) != '"'; at++) {
                if (field.charAt(at) == '\\') at++;
                if (at < field.length()) name.append(field.charAt(at));
            }
            if (at >= field.length()) throw new IOException("Invalid quoted string");
            return name.toString();
        }
        for (; at < field.length() && field.charAt(at) != ';'; at++) {
            char c = field.charAt(at);
            if (c == ' ' || c == '\t') {
                at = skip(field, at);
                if (at < field.length() && field.charAt(at) != ';') throw new IOException("whitespace must be followed by a semicolon");
                break;
            }
            if (!HttpRequestBuilderImpl.token(String.valueOf(c))) throw new IOException(c + " is not allowed in a token");
            name.append(c);
        }
        return name.toString();
    }
}
