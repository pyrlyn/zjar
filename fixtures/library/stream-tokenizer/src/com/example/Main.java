package com.example;

import java.io.*;
import java.util.*;

public class Main {
    static String tokens(StreamTokenizer t) throws IOException {
        StringBuilder b = new StringBuilder(t.toString());
        do b.append('|').append(t.nextToken()).append(',').append(t.sval).append(',').append(t.nval).append(',').append(t).toString();
        while (t.ttype != StreamTokenizer.TT_EOF);
        return b.append('|').append(t.nextToken()).toString();
    }

    static StreamTokenizer of(String s) { return new StreamTokenizer(new StringReader(s)); }

    static void set(StreamTokenizer t, Random r) {
        for (int i = r.nextInt(6); i > 0; i--) {
            int c = "ab/*'\"01.-\n\r #".charAt(r.nextInt(14)), d = "ab/*'\"01.-\n\r #".charAt(r.nextInt(14));
            switch (r.nextInt(13)) {
                case 0 -> t.resetSyntax();
                case 1 -> t.wordChars(c, d);
                case 2 -> t.whitespaceChars(c, d);
                case 3 -> t.ordinaryChars(c, d);
                case 4 -> t.ordinaryChar(c);
                case 5 -> t.commentChar(c);
                case 6 -> t.quoteChar(c);
                case 7 -> t.parseNumbers();
                case 8 -> t.eolIsSignificant(r.nextBoolean());
                case 9 -> t.slashStarComments(r.nextInt(4) != 0);
                case 10 -> t.slashSlashComments(r.nextInt(4) != 0);
                case 11 -> t.lowerCaseMode(r.nextBoolean());
                default -> t.pushBack();
            }
        }
    }

    public static void main(String[] args) throws IOException {
        System.out.println(tokens(of("int x = 3.25; // gone\n y=-7 'a b' \"q\\tz\\101\\n\" - .5 -.5 1.2.3 \u20AC\u00E9 x1_y")));
        StreamTokenizer c = of("a /* b\n * c */ d // e\r\nF / g # /");
        c.ordinaryChar('/');
        c.slashSlashComments(true);
        c.slashStarComments(true);
        c.lowerCaseMode(true);
        c.eolIsSignificant(true);
        System.out.println(tokens(c));
        StreamTokenizer p = of("one two");
        p.pushBack();
        System.out.println(p.nextToken() + p.sval + p.lineno());
        p.pushBack();
        System.out.println(p.nextToken() + p.sval + p.nextToken() + p.sval);
        p.wordChars(-5, 2000);
        p.quoteChar(900);
        p.commentChar(-1);
        try {
            new StreamTokenizer((Reader) null);
        } catch (NullPointerException e) {
            System.out.println(e);
        }
        @SuppressWarnings("deprecation")
        StreamTokenizer bytes = new StreamTokenizer(new ByteArrayInputStream("x \u00E9 12".getBytes("ISO-8859-1")));
        System.out.println(tokens(bytes));
        Random r = new Random(12);
        String signs = "ab/*'\"01.-\n\r #\\7n\u20AC";
        int sum = 0;
        for (int i = 0; i < 20000; i++) {
            char[] text = new char[r.nextInt(24)];
            for (int j = 0; j < text.length; j++) text[j] = signs.charAt(r.nextInt(signs.length()));
            StreamTokenizer t = of(new String(text));
            t.eolIsSignificant(r.nextBoolean());
            set(t, r);
            StringBuilder b = new StringBuilder();
            for (int j = 0; j < 12; j++) {
                b.append(t.nextToken()).append(',').append(t.sval).append(',').append(t.nval).append(',').append(t.lineno()).append(' ').append(t).append(' ');
                if (r.nextInt(5) == 0) set(t, r);
            }
            sum = sum * 31 + b.toString().hashCode();
            if (i % 1000 == 0) System.out.println(sum + " " + b.toString().replace('\n', 'N').replace('\r', 'R'));
        }
        System.out.println(sum);
    }
}
