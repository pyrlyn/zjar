package com.example;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.FileNameMap;
import java.net.URLConnection;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** What Java says about the type of contents, by the name and by the first bytes. */
public class Main {
    private static final String LETTERS = "abcdefghijklmnopqrstuvwxyz0123456789+";
    private static final String[] BEGINS = {
        "GIF8", "GIF9", "#def", "! XPM2", "<!", "<html", "<HTML", "<Html", "<head", "<HEAD", "<body", "<BODY", "<?xml ", "<?xml", "\u00EF\u00BB\u00BF<?xml", "\u00FE\u00FF\0<\0?\0x", "\u00FF\u00FE<\0?\0x\0",
        "\0\0\u00FE\u00FF\0\0\0<\0\0\0?\0\0\0x", "\u00FF\u00FE\0\0<\0\0\0?\0\0\0x\0\0\0", "\u0089PNG\r\n\u001A\n", "\u0089PNG\r\n", "\u00FF\u00D8\u00FF\u00E0", "\u00FF\u00D8\u00FF\u00EE", "\u00FF\u00D8\u00FF\u00E1\0\0Exif\0", "\u00FF\u00D8\u00FF\u00E1\0\0Exig\0",
        "\u00FF\u00D8\u00FF", "\u00CA\u00FE\u00BA\u00BE", "\u00AC\u00ED", "II*\0", "MM\0*", "RIFF", ".snd", "dns.", "PK\3\4", "%PDF", "", " ", "\0", "FPX",
    };

    private static void endings(FileNameMap map, String end, int depth) {
        String type = map.getContentTypeFor("x." + end);
        if (type != null) System.out.println(end + " " + type);
        if (depth == 0) return;
        for (int i = 0; i < LETTERS.length(); i++) endings(map, end + LETTERS.charAt(i), depth - 1);
    }

    private static void bytes(byte[] bytes) throws IOException {
        InputStream in = new ByteArrayInputStream(bytes);
        String type = URLConnection.guessContentTypeFromStream(in);
        System.out.println(Arrays.toString(bytes) + " " + type + " " + in.available());
    }

    public static void main(String[] args) throws IOException {
        FileNameMap map = URLConnection.getFileNameMap();
        endings(map, "", 3);
        for (String end : new String[] {"html", "xhtml", "jpeg", "jfif", "jfif-tbnl", "tiff", "texi", "texinfo", "latex", "shar", "gtar", "ustar", "bcpio", "cpio", "sv4cpio", "sv4crc", "wsrc", "roff", "text", "java", "json", "webp", "webm", "docx", "xlsx", "pptx", "class", "mpeg", "movie", "aiff", "aifc", "flac", "opus", "adoc", "asciidoc", "markdown", "mime", "fpix", "svgz", "dump", "saveme", "properties", "yaml"})
            System.out.println(end + " " + map.getContentTypeFor("x." + end));
        for (String name : new String[] {"a", "a.TXT", "a.txt#b.gif", "#x.txt", ".txt", "", "a.txt/", "x.txt?y", "txt", "a.b/c", "a.txt#", "a.b.png", "/x/y.zip"}) System.out.println(name + " " + URLConnection.guessContentTypeFromName(name));
        try {
            URLConnection.guessContentTypeFromName(null);
        } catch (NullPointerException e) {
            System.out.println(e.getMessage());
        }
        for (String begin : BEGINS) {
            byte[] bytes = begin.getBytes(StandardCharsets.ISO_8859_1);
            bytes(bytes);
            bytes(Arrays.copyOf(bytes, bytes.length + 20));
            for (int i = 0; i < bytes.length; i++) {
                byte[] wrong = bytes.clone();
                wrong[i] ^= 32;
                bytes(wrong);
            }
        }
        InputStream marked = new BufferedInputStream(new ByteArrayInputStream("x<html>".getBytes()));
        System.out.println(marked.read() + " " + URLConnection.guessContentTypeFromStream(marked) + " " + new String(marked.readAllBytes()));
        System.out.println(URLConnection.guessContentTypeFromStream(new InputStream() {
            public int read() {
                return '<';
            }
        }));
        URLConnection.setFileNameMap(name -> "mine/" + name);
        System.out.println(URLConnection.guessContentTypeFromName("x.txt"));
    }
}
