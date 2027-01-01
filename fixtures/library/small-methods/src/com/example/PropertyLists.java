package com.example;

import java.io.*;
import java.util.*;

/** What Properties.store writes. */
final class PropertyLists {
    static void p(String w, String r) {
        StringBuilder b = new StringBuilder();
        for (char c : r.toCharArray()) b.append(c >= 32 && c < 127 ? "" + c : "{" + Integer.toHexString(c) + "}");
        System.out.println(w + " = " + b);
    }

    static String cut(String s) {
        StringBuilder b = new StringBuilder();
        for (String l : s.split("(?<=\n)")) b.append(l.matches("#... ... \\d\\d \\d\\d:\\d\\d:\\d\\d .*\n?") ? "#DATE\n" : l);
        return b.toString();
    }

    interface T {
        void run() throws Throwable;
    }

    static void t(String w, T t) {
        try {
            t.run();
            p(w, "ok");
        } catch (Throwable e) {
            p(w, e.toString());
        }
    }
    @SuppressWarnings("deprecation") static void main(String[] a) throws Exception {
        String[] ks = {
            "a", " a", "a b", "a:b=c", "#x", "!x", "x#!", "\t", "", " ", "\u00e9", "\u4e00", "\ud83d\ude00", "back\\slash", "\n\r\f\u000b", "\u007f\u0000", "~",
                    " lead  two"
        };
        for (String k : ks) {
            Properties q = new Properties();
            q.setProperty(k, k);
            StringWriter w = new StringWriter();
            q.store(w, null);
            p("w", cut(w.toString()));
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            q.store(o, null);
            p("o", cut(o.toString("ISO-8859-1")));
            Properties r = new Properties();
            r.load(new ByteArrayInputStream(o.toByteArray()));
            p("same", "" + r.equals(q));
        }
        for (String c : new String[]{ "", "x", "a\nb", "a\r\nb", "a\rb\n", "a\n#b\n!c\n d", "\u00e9\u4e00\u0100\u00ff", "\n", "\\", "\n\n", "\r#", "\ud83d\ude00" }) {
            Properties q = new Properties();
            q.setProperty("k", "v");
            StringWriter w = new StringWriter();
            q.store(w, c);
            p("cw", cut(w.toString()));
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            q.store(o, c);
            p("co", cut(o.toString("ISO-8859-1")));
        }
        Properties q = new Properties(new Properties());
        for (int i = 0; i < 40; i++) q.setProperty("key" + i * 7, "v" + i);
        StringWriter w = new StringWriter();
        q.store(w, "many");
        p("many", cut(w.toString()));
        t("nullw", () -> q.store((Writer) null, "x"));
        t("nullo", () -> q.store((OutputStream) null, "x"));
        t("nullo2", () -> q.store((OutputStream) null, null));
        Properties i = new Properties();
        i.put("a", 1);
        t("int", () -> i.store(new StringWriter(), null));
        Properties j = new Properties();
        j.put(1, "a");
        t("int2", () -> j.store(new StringWriter(), null));
        t("int3", () -> j.save(new ByteArrayOutputStream(), null));
        OutputStream bad = new OutputStream() {
            public void write(int b) throws IOException {
                throw new IOException("full");
            }
        };
        t("bad", () -> q.store(bad, null));
        t("bad save", () -> q.save(bad, null));
        t("closed", () -> q.store(new Writer() {
            public void write(char[] c, int o, int l) {
                System.out.println("write " + l);
            }
            public void flush() {
                System.out.println("flush");
            }
            public void close() {
                System.out.println("close");
            }
        }, "c"));
        t("bw", () -> q.store(new BufferedWriter(new Writer() {
            public void write(char[] c, int o, int l) {
                System.out.println("write " + l);
            }
            public void flush() {
                System.out.println("flush");
            }
            public void close() {
                System.out.println("close");
            }
        }), "c"));
        Properties over = new Properties() {
            public synchronized Enumeration<Object> keys() {
                System.out.println("keys");
                return super.keys();
            }
            public Set<Map.Entry<Object,Object>> entrySet() {
                System.out.println("entrySet");
                return super.entrySet();
            }
        };
        over.setProperty("b", "1");
        over.setProperty("a", "2");
        StringWriter ow = new StringWriter();
        over.store(ow, null);
        p("over", cut(ow.toString()));
        StringWriter dw = new StringWriter();
        new Properties().store(dw, null);
        String d = dw.toString();
        System.out.println(d.length() + " " + d.charAt(0) + " " + d.substring(1).trim().equals(new Date().toString()));
    }
}
