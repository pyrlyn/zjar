package com.example;

import java.io.*; import java.nio.charset.*; import java.nio.file.*; import java.util.*;
/** Encoders. */
public class Main {
    interface C { Object get() throws Exception; }
    static void t(String n, C c) { try { Object o = c.get(); System.out.println(n + ": " + (o instanceof byte[] ? Arrays.toString((byte[]) o) : o)); } catch (Throwable e) { System.out.println(n + " ! " + e); } }
    public static void main(String[] a) throws Exception {
        Charset[] all = {StandardCharsets.UTF_8, StandardCharsets.UTF_16, StandardCharsets.UTF_16BE, StandardCharsets.UTF_16LE, StandardCharsets.US_ASCII, StandardCharsets.ISO_8859_1};
        CodingErrorAction[] acts = {CodingErrorAction.REPLACE, CodingErrorAction.REPORT, CodingErrorAction.IGNORE};
        String[] texts = {"", "a", "\u00e9", "\u20ac", "\ud83d\ude00", "\ud83d", "\ude00", "a\ud83db", "\ud83d\ud83d\ude00", "ab\u20acd", "x\ud83d\ude00y", "\ude00\ud83d", "\uffff", "\ufeff", "z\ud800"};
        Path f = Files.createTempFile("zjar", "");
        for (Charset c : all) {
            CharsetEncoder d = c.newEncoder();
            System.out.println(c + " " + d.charset() + d.averageBytesPerChar() + " " + d.maxBytesPerChar() + d.malformedInputAction() + d.unmappableCharacterAction());
            for (String s : texts) { t("can", () -> d.canEncode(s)); if (s.length() == 1) t("canc", () -> d.canEncode(s.charAt(0))); }
            t("nullc", () -> d.canEncode(null)); t("nulla", () -> d.onMalformedInput(null)); t("nullu", () -> d.onUnmappableCharacter(null)); t("same", () -> d.onMalformedInput(CodingErrorAction.REPORT) == d);
            for (String s : texts) {
                t("ws", () -> { Files.deleteIfExists(f); Files.writeString(f, s, c); return Files.readAllBytes(f); }); t("left", () -> Files.exists(f));
                t("wl", () -> { Files.deleteIfExists(f); Files.write(f, List.of(s, "ok"), c); return 1; }); t("left", () -> Files.readAllBytes(f));
                t("rs", () -> Files.readString(f, c).length()); t("bw", () -> { try (BufferedWriter w = Files.newBufferedWriter(f, c)) { w.write(s); } return 1; }); t("left", () -> Files.readAllBytes(f));
                for (CodingErrorAction m : acts) for (CodingErrorAction u : acts) {
                    ByteArrayOutputStream o = new ByteArrayOutputStream(); OutputStreamWriter w = new OutputStreamWriter(o, c.newEncoder().onMalformedInput(m).onUnmappableCharacter(u));
                    for (int i = 0; i < s.length(); i++) { int k = i; t(s + m + u + " c" + i, () -> { w.write(s.charAt(k)); return 1; }); }
                    t("flush", () -> { w.flush(); return o.toByteArray(); }); t("more", () -> { w.write("q" + s + "r"); w.flush(); return o.toByteArray(); }); t("close", () -> { w.close(); return o.toByteArray(); }); t("close2", () -> { w.close(); return o.toByteArray(); }); t("enc", w::getEncoding);
                }
            }
        }
        Random r = new Random(4); char[] some = {'a', '\u00e9', '\u20ac', '\ud83d', '\ude00', '\u007f', '\uffff'};
        for (int i = 0; i < 1000; i++) { Charset c = all[r.nextInt(6)]; CodingErrorAction m = acts[r.nextInt(3)], u = acts[r.nextInt(3)]; char[] x = new char[r.nextInt(12)]; for (int j = 0; j < x.length; j++) x[j] = some[r.nextInt(7)];
            ByteArrayOutputStream o = new ByteArrayOutputStream(); OutputStreamWriter w = new OutputStreamWriter(o, c.newEncoder().onMalformedInput(m).onUnmappableCharacter(u)); int at = r.nextInt(x.length + 1);
            t("w" + i, () -> { w.write(x, 0, at); w.write(x, at, x.length - at); return 1; }); t("x", () -> { w.close(); return o.toByteArray(); }); }
        for (int n : new int[] {8190, 8191, 8192, 8193, 20000}) for (char x : new char[] {'\ud83d', '\u20ac'}) { char[] b = new char[n + 5]; Arrays.fill(b, 'a'); b[n] = x; String s = new String(b); for (Charset c : all) { ByteArrayOutputStream o = new ByteArrayOutputStream(); OutputStreamWriter w = new OutputStreamWriter(o, c.newEncoder()); t("big" + n, () -> { w.write(s); return 1; }); System.out.println(o.size()); t("bigc", () -> { w.close(); return 1; }); System.out.println(o.size()); t("bwb", () -> { try (BufferedWriter q = Files.newBufferedWriter(f, c)) { q.write(s); } return 1; }); t("s", () -> Files.size(f)); } }
        t("n", () -> new OutputStreamWriter(System.out, (CharsetEncoder) null)); t("n2", () -> new OutputStreamWriter(null, StandardCharsets.UTF_8.newEncoder()));
        Files.deleteIfExists(f);
    }
}
