package com.example;

import java.io.*;
import java.nio.charset.*;
import java.util.*;

/** How a document may be written and encoded. */
final class Forms {
    static final String D = "<!DOCTYPE properties SYSTEM \"http://java.sun.com/dtd/properties.dtd\">";

    static String run(byte[] b) {
        Properties p = new Properties();
        int[] closed = {
            0
        };
        String r;
        try {
            p.loadFromXML(new ByteArrayInputStream(b) {
                public void close() {
                    closed[0]++;
                }
            });
            r = "ok";
        } catch (Throwable e) {
            r = e.toString().replace("java.util.InvalidPropertiesFormatException: jdk.internal.org.xml.sax.SAXParseException; ", "IPF ");
        }
        return closed[0] + " " + r + " " + new TreeMap<>(p);
    }

    static void run() throws Exception {
        String E = "<properties><entry key='a'>&e;1</entry></properties>";
        for (String s : new String[] {D.replace(">", " [<!ENTITY e 'v'>]>") + E, D.replace(">", " []>") + E, D.replace(">", "[ ] >") + E, D.replace("SYSTEM",
                "PUBLIC \"x\"") + E, D.replace("SYSTEM", "PUBLIC") + E, D.replace('"', '\'') + E, D.replace("properties SYSTEM", "foo SYSTEM") + E,
                        D.replace("properties SYSTEM", "foo SYSTEM") + "<foo/>", D + D + E, E + D, "<!-- a -->" + D + "<?x y?>" + E, D + "x" + E, "x" + D + E, D
                                + E + E, D + "<!-- a -- b -->" + E, D + "<!-- a --->" + E, D + "<!---->" + E, D + "<!-->" + E, D + "<??>" + E, D
                                        + "<?xml version='1.0'?>" + E, "\n<?xml version='1.0'?>" + D + E,             "<?xml?>" + D + E,
                                                "<?xml version='1.0' standalone='yes'?>" + D + E, "<?xml version='1.0' standalone='x'?>" + D + E,
                                                        "<?xml encoding='UTF-8'?>" + D + E, "<?xml version=\"1.0\" encoding=\"utf-8\" ?>" + D + E,
                                                                "<?xml version='1.0' encoding=''?>" + D + E, "<?xml version='1.2'?>" + D + E,
                                                                        "<?xml version='1.0' foo='x'?>" + D + E, "<?xml encoding='UTF-8' version='1.0'?>" + D + E,
                                                                                "<?xml version='1.0'encoding='UTF-8'?>" + D + E, "<?XML version='1.0'?>" + D + E,
                                                                                        "<?xml version = '1.0' ?>" + D + E, "<!doctype properties SYSTEM 'x'>" + E,
                                                                                                D + "<properties><entry key='a'b='c'>1</entry></properties>", D
                                                                                                        + "<properties><entry key>1</entry></properties>", D
                                                                                                        + "<properties><entry key=>1</entry></properties>", D
                                                                                                        + "<properties><entry key='a>1</entry></properties>", D
                                                                                                        + "<properties>< entry key='a'>1</entry></properties>", D
                                                                                                        + "<properties><entry key='a' / >1</entry></properties>",
                                                                                                        D + "<properties><entry key='a'>1</ entry></properties>",
                                                                                                        D
                                                                                                        + "<properties><entry key='a'>1 & 2</entry></properties>",
                                                                                                        D

        + "<properties><entry key='a'>1 &lt 2</entry></properties>", D + "<properties><entry key='a'>&;</entry></properties>", D
                + "<properties><entry key='a'>&#;</entry></properties>", D + "<properties><entry key='a'>&#x;</entry></properties>", D
                        + "<properties><entry key='a'>&#xg;</entry></properties>", D + "<properties><entry key='a'>&#X41;</entry></properties>", D
                                + "<properties><entry key='a'>&#65536;</entry></properties>", D + "<properties><entry key='a'>&#65535;</entry></properties>", D
                                        + "<properties><entry key='a'>&#99999999999;</entry></properties>", D
                                                + "<properties><entry key='a'>&#4294967361;</entry></properties>", D
                                                        + "<properties><entry key='&foo;'>1</entry></properties>", D
                                                                + "<properties><entry key='a&#10;b\r\nc\rd'>1</entry></properties>", D
                                                                        + "<properties><entry key='  a  b  '>1</entry></properties>", D
                                                                                + "<properties><entry key='&#x41;&#32;&#32;B'>1</entry></properties>",
                                                                                        D + "<properties><comment key='x'>1</comment></properties>", D

        + "<properties><comment><entry key='b'>1</entry></comment></properties>", D + "<properties><comment>a</comment>x<entry key='b'>1</entry>y</properties>", D
                + "<properties><entry key='b'>1<entry key='c'>2</entry>3</entry></properties>", D
                        + "<properties><properties><entry key='c'>2</entry></properties></properties>", D
                                + "<properties><entry key='c'>2<comment>x</comment>y</entry></properties>", D
                                        + "<properties><entry key='c'>2<properties>x</properties>y</entry></properties>", D
                                                + "<properties><entry key='c'><![CDATA[a</entry></properties>", D
                                                        + "<properties><![CDATA[a]]><entry key='c'>1</entry></properties>", D + "<![CDATA[a]]>" + E, D + "&lt;"
                                                                + E, D + "<properties><entry key='c'>1</entry></properties>&lt;", D
                                                                        + "<properties><entry key='c'>\u00851\u2028</entry></properties>", D
                                                                                + "<properties><entry key='c'><!foo></entry></properties>", D
                                                                                        + "<properties><entry key='c'><!ENTITY x 'y'></entry></properties>", D
                                                                                                + "<properties><entry key='c'>1</entry></propertiesx>", D
                                                                                                        + "<properties><entry key='c'>1</entry></prop>", D

        + "<properties><entry xml:lang='c' key='d'>1</entry></properties>", D + "<properties><é/></properties>", D + "<properties><1/></properties>", D
                + "<properties><a:b:c/></properties>", D + "<properties><entry a:key='c'>1</entry></properties>", D + "<properties><:entry/></properties>",
                        "<!DOCTYPE properties SYSTEM\"http://java.sun.com/dtd/properties.dtd\">" + E,
                                "<!DOCTYPE  properties  SYSTEM  \"http://java.sun.com/dtd/properties.dtd\"  >" + E,
                                        "<!DOCTYPEproperties SYSTEM \"http://java.sun.com/dtd/properties.dtd\">" + E,
                                                "<!DOCTYPE properties SYSTEM \"http://java.sun.com/dtd/properties.dtd\" x>" + E,
                                                        "<!DOCTYPE properties SYSTEM \"http://java.sun.com/dtd/properties.dtd\"", D
                                                                + "<properties><entry key='a'>\0</entry></properties>", D

        + "<properties><entry key='a'>\uFFFE\uFFFF</entry></properties>"})             System.out.println(s.replace(D, "#").replace("\r", "\\r").replace("\n",
                "\\n") + " -> " + run(s.getBytes("UTF-8")).replace("\n", "\\n").replace("\r", "\\r"));
        String doc = "<?xml version='1.0' encoding='%s'?>" + D + "<properties><entry key='a'>1\u00e9</entry></properties>";
        for (String[] e : new String[][] {{"UTF-8", "UTF-8"}, {"UTF-16", "UTF-16"}, {"UTF-16", "UTF-16BE"}, {"UTF-16", "UTF-16LE"}, {"UTF-16LE", "UTF-16LE"},
                {"UTF-16BE", "UTF-16LE"}, {"UTF-8", "UTF-16"}, {"UTF-8", "UTF-16LE"}, {"ISO-8859-1", "UTF-16"}, {"UTF-16", "UTF-8"}, {"UTF-32", "UTF-32"},
                        {"UTF-32BE", "UTF-32BE"}, {"Cp1252", "Cp1252"}, {"IBM500", "IBM500"}, {"UTF-8", "ISO-8859-1"}, {"UTF-7", "UTF-8"}, {"a b", "UTF-8"},
                                {"Shift_JIS", "Shift_JIS"}, {"latin1", "latin1"}}) System.out.println(Arrays.toString(e) + " " + run(String.format(doc,
                                        e[0]).getBytes(e[1])));
        for (String e : new String[] {"ISO-8859-1", "UTF-8"}) System.out.println("\uFEFF " + e + " " + run(("\uFEFF" + String.format(doc, e)).getBytes("UTF-8")));
        try {
            new Properties().loadFromXML(new ByteArrayInputStream("x".getBytes()));
        } catch (InvalidPropertiesFormatException e) {
            System.out.println("[" + e.getMessage() + "] [" + e.getCause().getMessage() + "] " + e.getCause().getCause() + " " + e.getCause().getClass().getSuperclass());
        }
        InvalidPropertiesFormatException x = new InvalidPropertiesFormatException((Throwable) null);
        System.out.println(x + " " + x.getCause());
        x = new InvalidPropertiesFormatException("m");
        System.out.println(x + " " + x.getCause());
        try {
            new ObjectOutputStream(new ByteArrayOutputStream()).writeObject(x);
        } catch (Exception e) {
            System.out.println(e);
        }
    }
}
