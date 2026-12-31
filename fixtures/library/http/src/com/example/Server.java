package com.example;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

/** Answers each path with what was put there, and keeps what it was asked. */
final class Server implements AutoCloseable {
    private final ServerSocket socket = new ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"));
    private final Map<String, List<String>> answers = new HashMap<>();
    private final List<String> log = new ArrayList<>();
    private int connections;
    final int port = socket.getLocalPort();
    /** Whether the log says which connection something came through. */
    boolean numbers;

    Server() throws IOException {
        Thread thread = new Thread(() -> {
            try {
                while (true) {
                    Socket one = socket.accept();
                    int number = ++connections;
                    Thread its = new Thread(() -> serve(one, number));
                    its.setDaemon(true);
                    its.start();
                }
            } catch (IOException e) {
                // Closed.
            }
        });
        thread.setDaemon(true);
        thread.start();
    }

    String at(String path) {
        return "http://127.0.0.1:" + port + path;
    }

    /** The answers to a path, one after another; the last one stays. One that begins with `!` closes the connection after it. */
    void put(String path, String... all) {
        synchronized (answers) {
            answers.put(path, new ArrayList<>(List.of(all)));
        }
    }

    /** What came since the last time, without what is not the same each time. */
    String log() {
        synchronized (log) {
            String all = String.join("\n", log);
            log.clear();
            return clean(all);
        }
    }

    String clean(String text) {
        return text.replace(":" + port, ":PORT").replaceAll("Java/17[0-9._]*", "Java/17");
    }

    /** The value of a name in a field. */
    private static String value(String field, String name) {
        int from = field.indexOf(" " + name + "=\"") + name.length() + 3;
        return field.substring(from, field.indexOf('"', from));
    }

    private static String sum(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("MD5").digest(text.getBytes(StandardCharsets.ISO_8859_1)));
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
    }

    /** Says whether the sum is right in place of what is another one each time. The password is the realm. */
    private static String checked(String head) {
        int from = head.indexOf("Digest ");
        if (from < 0) return head;
        String field = head.substring(from, head.indexOf('\r', from));
        String realm = value(field, "realm");
        String own = value(field, "cnonce");
        String text = sum(value(field, "username") + ":" + realm + ":" + realm) + ":" + value(field, "nonce") + ":";
        int count = field.indexOf(" nc=");
        if (count >= 0) text += field.substring(count + 4, count + 12) + ":" + own + ":auth:";
        text += sum(head.substring(0, head.indexOf(' ')) + ":" + value(field, "uri"));
        String response = value(field, "response");
        return head.replace(response, response.equals(sum(text)) ? "right" : "wrong").replace(own, own.length() > 15 ? "own" : "short");
    }

    private void serve(Socket one, int number) {
        try (Socket its = one) {
            InputStream in = its.getInputStream();
            while (true) {
                String head = head(in);
                if (head == null) return;
                String path = head.split(" ")[1];
                String body = "";
                String low = head.toLowerCase();
                String answer = answer(path);
                if (answer.startsWith("?")) {
                    // Says whether it wants the body.
                    int end = answer.indexOf('?', 1);
                    its.getOutputStream().write(answer.substring(1, end).getBytes(StandardCharsets.ISO_8859_1));
                    answer = answer.substring(end + 1);
                    if (answer.equals("!")) return;
                }
                if (low.contains("content-length: ")) {
                    int at = low.indexOf("content-length: ") + 16;
                    int count = Integer.parseInt(low.substring(at, low.indexOf('\r', at)));
                    byte[] all = in.readNBytes(count);
                    if (all.length < count) return;
                    body = new String(all, StandardCharsets.ISO_8859_1);
                } else if (low.contains("transfer-encoding: chunked")) {
                    StringBuilder all = new StringBuilder();
                    while (true) {
                        String size = line(in);
                        int count = Integer.parseInt(size, 16);
                        all.append('[').append(size).append(']').append(new String(in.readNBytes(count), StandardCharsets.ISO_8859_1));
                        line(in);
                        if (count == 0) break;
                    }
                    body = all.toString();
                }
                synchronized (log) {
                    log.add("  " + (numbers ? "#" + number + " " : "") + checked(head).trim().replace("\r\n", "\n  | ") + (body.isEmpty() ? "" : "\n  > " + (body.length() > 200 ? body.length() + " bytes" : body)));
                }
                boolean close = answer.startsWith("!");
                if (close) answer = answer.substring(1);
                if (answer.startsWith("~")) {
                    Thread.sleep(300);
                    answer = answer.substring(1);
                }
                its.getOutputStream().write(answer.getBytes(StandardCharsets.ISO_8859_1));
                if (close) return;
            }
        } catch (IOException | InterruptedException e) {
            // The client went away.
        }
    }

    private String answer(String path) {
        synchronized (answers) {
            List<String> all = answers.get(path);
            if (all == null) return "HTTP/1.1 404 Not Found\r\nContent-Length: 7\r\n\r\nnothing";
            return all.size() > 1 ? all.remove(0) : all.get(0);
        }
    }

    private static String line(InputStream in) throws IOException {
        ByteArrayOutputStream line = new ByteArrayOutputStream();
        int b;
        while ((b = in.read()) >= 0 && b != '\n') if (b != '\r') line.write(b);
        return line.toString();
    }

    private static String head(InputStream in) throws IOException {
        ByteArrayOutputStream head = new ByteArrayOutputStream();
        int b;
        while ((b = in.read()) >= 0) {
            head.write(b);
            if (head.size() > 3 && head.toString(StandardCharsets.ISO_8859_1).endsWith("\r\n\r\n")) return head.toString(StandardCharsets.ISO_8859_1);
        }
        return null;
    }

    public void close() throws IOException {
        socket.close();
    }
}
