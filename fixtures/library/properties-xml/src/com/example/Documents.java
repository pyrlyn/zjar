package com.example;

import java.io.*;
import java.nio.charset.*;
import java.util.*;

/** Documents of properties, good and bad. */
final class Documents {
    static final String H = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"no\"?>\n<!DOCTYPE properties SYSTEM \"http://java.sun.com/dtd/properties.dtd\">\n";

    static void load(String s) {
        load(s, s.getBytes(StandardCharsets.UTF_8));
    }

    static void load(String s, byte[] b) {
        Properties p = new Properties();
        try {
            p.loadFromXML(new ByteArrayInputStream(b) {
                public void close() throws IOException {
                    System.out.print("closed ");
                }
            });
            System.out.println(esc(s) + " -> " + new TreeMap<>(p));
        } catch (Throwable e) {
            System.out.println(esc(s) + " -> " + esc(e.toString()) + " | " + e.getCause() + " " + new TreeMap<>(p));
        }
    }

    static String esc(String s) {
        return s.replace(H, "#").replace("\r", "\\r").replace("\n", "\\n");
    }

    static void run() throws Exception {
        Properties p = new Properties();
        p.put("a", "b");
        p.put("<&>\"'", "x <&>\"' y\t\n\r\u0001\u0085\u2028\u00e9\u20ac\uD83D\uDE00\uFFFE\uD800z");
        p.put(" k ", " v ");
        p.put("", "");
        for (String c : new String[] {null, "UTF-8", "utf8", "ISO-8859-1", "US-ASCII", "UTF-16", "UTF-16LE", "windows-1252", "Shift_JIS", "nope",
                ""}) for (String comment : new String[] {null, "c -- & < \n d -"}) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            try {
                if (c == null) p.storeToXML(o, comment);
                else p.storeToXML(o, comment, c);
                System.out.println(c + " " + o.size() + " " + HexFormat.of().formatHex(o.toByteArray()).hashCode());
                if (c == null || c.equals("US-ASCII")) System.out.println(o.toString("UTF-8"));
            } catch (Throwable e) {
                System.out.println(c + " " + e + " " + e.getCause());
            }
            load("own " + c, o.toByteArray());
        }
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        try {
            p.put("n", 5);
            p.storeToXML(o, "x");
        } catch (Throwable e) {
            System.out.println(e);
        }
        System.out.println(o.size());
        try {
            new Properties().storeToXML(null, "x");
        } catch (Throwable e) {
            System.out.println(e);
        }
        try {
            new Properties().storeToXML(o, "x", (String) null);
        } catch (Throwable e) {
            System.out.println(e);
        }
        try {
            new Properties().storeToXML(o, "x", (Charset) null);
        } catch (Throwable e) {
            System.out.println(e);
        }
        try {
            new Properties().loadFromXML(null);
        } catch (Throwable e) {
            System.out.println(e);
        }
        for (String s : new String[] {"", "x", "<", "<properties/>", H, H + "<properties/>", H + "<properties></properties>", H + "<properties version=\"1.0\"/>",
                H + "<properties version='2.0'/>", H + "<properties version='1'><entry key='a'>b</entry></properties>", H + "<properties foo='2'/>", H
                        + "<other/>", H + "<properties><entry/></properties>", H + "<properties><entry key='a'/></properties>", H
                                + "<properties><entry key='a'>1</entry><entry key='a'>2</entry></properties>",             H
                                        + "<properties><entry key='a'>1</entry><comment>c</comment></properties>", H
                                                + "<properties><comment>c</comment><comment>c</comment></properties>", H
                                                        + "<properties><comment/><entry key='a'>1</entry></properties>", H + "<properties>text</properties>", H
                                                                + "<properties><entry key='a'><entry key='b'>1</entry></entry></properties>", H
                                                                        + "<properties><entry key='a'><b/></entry></properties>", H
                                                                                + "<properties><entry key='a' x='y'>1</entry></properties>", H
                                                                                        + "<properties><entry key='a' key='b'>1</entry></properties>",
                                                                                                H

        + "<properties><entry key='a'>&lt;&gt;&amp;&quot;&apos;&#65;&#x42;</entry></properties>", H
                + "<properties><entry key='&lt;&#9;\t\n x'>v</entry></properties>", H + "<properties><entry key='a'>&foo;</entry></properties>", H
                        + "<properties><entry key='a'>&#0;</entry></properties>", H + "<properties><entry key='a'>&#xD800;</entry></properties>", H
                                + "<properties><entry key='a'>&#x1F600;</entry></properties>", H
                                        + "<properties><entry key='a'><![CDATA[<x>&amp;]]]]><![CDATA[>]]></entry></properties>", H
                                                + "<properties><entry key='a'>1<!-- c -->2<?pi x?>3</entry></properties>", H
                                                        + "<properties><entry key='a'>\r\n\r\t x</entry></properties>",             H
                                                                + "<properties><entry key='a'>1</entry></properties>x", H
                                                                        + "<properties><entry key='a'>1</entry></properties>\n<!-- c --> ", H
                                                                                + "<properties><entry key='a'>1</entry>", H
                                                                                        + "<properties><entry key='a'>1</properties>", H
                                                                                                + "<properties><entry key=a>1</entry></properties>", H
                                                                                                        + "<properties><entry key='<'>1</entry></properties>", H
                                                                                                        + "<properties><entry key='a'>]]></entry></properties>", H
                                                                                                        + "<properties><entry key='a'>\u0001</entry></properties>",
                                                                                                        " " + H + "<properties/>", "\uFEFF" + H
                                                                                                        + "<properties><entry key='a'>1</entry></properties>",
                                                                                                        "<!DOCTYPE properties SYSTEM \"http://java.sun.com/dtd/properties.dtd\"><properties><entry key='a'>1</entry></properties>", "<!DOCTYPE properties SYSTEM \"x.dtd\"><properties><entry key='a'>1</entry></properties>", "<!DOCTYPE properties><properties><entry key='a'>1</entry></properties>", "<!DOCTYPE properties [<!ENTITY e 'v'>]><properties><entry key='a'>&e;</entry></properties>", "<properties><entry key='a'>1</entry></properties>", "<?xml version='1.0'?><properties><entry key='a'>1</entry></properties>", "<?xml version='1.1'?>" + H.substring(H.indexOf('\n')) + "<properties/>", "<?xml version='1.0' encoding='nope'?>" + H.substring(H.indexOf('\n')) + "<properties/>", "<?xml version='1.0' encoding='ISO-8859-1'?>" + H.substring(H.indexOf('\n')) + "<properties><entry key='a'>\u00e9</entry></properties>",             H + "<Properties/>", H + "<properties ><entry  key = 'a' >1</entry ></properties >", H + "<properties>\n<comment>a<b/></comment></properties>", H + "<properties><entry key='a'>1</entry><foo/></properties>", H + "<properties><entry key=''>1</entry></properties>", H + "<p:properties/>", H + "<properties xmlns='x'/>"}) load(s);
    }
}
