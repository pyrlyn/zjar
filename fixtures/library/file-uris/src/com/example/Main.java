package com.example;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

public class Main {
    static void print(String title, Object it) {
        StringBuilder out = new StringBuilder(title).append(' ');
        for (char c : String.valueOf(it).toCharArray()) {
            if (c < 32 || c > 126) out.append("\\u").append(Integer.toHexString(c));
            else out.append(c);
        }
        System.out.println(out);
    }

    public static void main(String[] args) throws IOException {
        Path directory = Files.createTempDirectory("uris");
        String start = directory.toUri().toString();
        String[] names = {
            "a", "a b", "a+b", "100%", "a?b", "a#b", "[x]", "\u00e9", "e\u0301", "\u20ac", "\ud83d\ude00", "a;b=c&d", "~!*'()", "\"<>\\^`{|}", ":@$,-_.", "\t\u007f"
        };
        for (String name : names) {
            File file = new File(directory.toFile(), name);
            Path path = file.toPath();
            for (int kind = 0; kind < 3; kind++) {
                if (kind == 1) Files.createFile(path);
                if (kind == 2) Files.createDirectory(path);
                print("path", path.toUri().toString().substring(start.length()));
                print("file", file.toURI().toString().substring(start.length() - 2));
                if (kind != 0) Files.delete(path);
            }
            print("back", Path.of(path.toUri()).equals(path) + " " + new File(file.toURI()).equals(file) + " " + Paths.get(file.toURI()).equals(path));
        }
        Files.delete(directory);
        print("relative", Path.of("x/../y").toUri().toString().endsWith("/x/../y") + " " + new File("x/../y").toURI().toString().endsWith("/x/../y"));
        print("root", Path.of("/").toUri() + " " + new File("/").toURI() + " " + Path.of("/gone/").toUri() + " " + new File("/gone/").toURI());
        String[] uris = {
            "file:/a/b", "file:///a/b", "file:///a//b/", "file://host/a", "file:a", "a", "/a", "http://a/b", "FILE:///x", "FILE:/x", "file:///a?b", "file:///a#b", "file:///a%00b",
            "file:///%41%2f%2fb", "file:/%41%2f%2fb", "file:///\u00e9", "file:/\u00e9", "file:///", "file:/", "file:///e%CC%81", "file:////a", "file:///a%20b", "mailto:a@b", "x:/y", "file:/a?b", "file:/a#b"
        };
        for (String text : uris) {
            URI uri = URI.create(text);
            try {
                print(text, new File(uri));
            } catch (IllegalArgumentException e) {
                print(text, e);
            }
            try {
                print(text, Path.of(uri));
            } catch (RuntimeException e) {
                print(text, e);
            }
        }
        try {
            new File((URI) null);
        } catch (NullPointerException e) {
            print("null", "file");
        }
        try {
            Path.of((URI) null);
        } catch (NullPointerException e) {
            print("null", "path");
        }
    }
}
