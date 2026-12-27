package com.example;

import java.text.Annotation;
import java.text.AttributedCharacterIterator;
import java.text.AttributedCharacterIterator.Attribute;
import java.text.AttributedString;
import java.text.CharacterIterator;
import java.text.NumberFormat;
import java.text.StringCharacterIterator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;

/** Random attributes of texts, and the iterators over them. */
public class Main {
    static final Attribute[] K = {Attribute.LANGUAGE, Attribute.READING, Attribute.INPUT_METHOD_SEGMENT};
    static String m(Map<Attribute, Object> m) {
        TreeMap<String, Object> t = new TreeMap<>();
        m.forEach((k, v) -> t.put(k.toString().substring(56), v instanceof Annotation ? "@" + ((Annotation) v).getValue() : v));
        return t.toString();
    }

    static void show(AttributedCharacterIterator i) {
        StringBuilder b = new StringBuilder();
        b.append(i.getBeginIndex() + "-" + i.getEndIndex() + " " + i.getIndex() + " " + i.getAllAttributeKeys().size() + ":");
        for (char c = i.first();; c = i.next()) {
            b.append(c == CharacterIterator.DONE ? "DONE" : "" + c).append(i.getRunStart()).append(',').append(i.getRunLimit());
            for (Attribute k : K) b.append(' ').append(i.getRunStart(k)).append(',').append(i.getRunLimit(k)).append(i.getAttribute(k) instanceof Annotation ? "@" : i.getAttribute(k));
            b.append(' ').append(i.getRunStart(Set.of(K[0], K[1]))).append(',').append(i.getRunLimit(Set.of(K[0],
                    K[1]))).append(' ').append(i.getRunStart(Set.of())).append(i.getRunLimit(new HashSet<>()));
            b.append(m(i.getAttributes())).append("; ");
            if (c == CharacterIterator.DONE) break;
        }
        System.out.println(b);
    }

    interface T {
        Object a();
    }

    static void t(String n, T t) {
        Object o;
        try {
            o = t.a();
        } catch (Exception e) {
            o = e.getClass() + " " + e.getMessage();
        }
        System.out.println(n + ": " + (o instanceof AttributedCharacterIterator ? "it" : o));
        if (o instanceof AttributedCharacterIterator) show((AttributedCharacterIterator) o);
    }

    public static void main(String[] args) {
        for (int s = 0; s < 120; s++) {
            Random r = new Random(s);
            String x = "abcdefgh".substring(0, r.nextInt(9));
            System.out.println("== " + s + " " + x);
            AttributedString q;
            if (r.nextInt(4) == 0) {
                Map<Attribute, Object> m = new HashMap<>();
                for (int i = r.nextInt(3); i > 0; i--) m.put(K[r.nextInt(3)], r.nextInt(2));
                try {
                    q = new AttributedString(x, m);
                } catch (Exception e) {
                    System.out.println(e);
                    continue;
                }
            } else q = new AttributedString(x);
            for (int i = r.nextInt(6); i > 0; i--) {
                int f = r.nextInt(9) - (r.nextInt(20) == 0 ? 2 : 0), e = f + r.nextInt(6) - (r.nextInt(20) == 0 ? 2 : 0);
                Attribute k = K[r.nextInt(3)];
                Object v = r.nextInt(6) == 0 ? null : r.nextInt(3) == 0 ? new Annotation(r.nextInt(2)) : (Object) r.nextInt(2);
                try {
                    if (r.nextInt(5) == 0) q.addAttribute(k, v);
                    else if (r.nextInt(5) == 0) {
                        Map<Attribute, Object> m = new HashMap<>();
                        if (r.nextBoolean()) m.put(k, v);
                        q.addAttributes(m, f, e);
                    } else q.addAttribute(k, v, f, e);
                } catch (Exception z) {
                    System.out.println(z);
                }
            }
            show(q.getIterator());
            int f = r.nextInt(9), e = f + r.nextInt(6);
            t("sub", () -> q.getIterator(null, f, e));
            t("rel", () -> q.getIterator(new Attribute[] {K[0]}, f, e));
            t("rel2", () -> q.getIterator(new Attribute[] {K[0]}));
            t("new", () -> new AttributedString(q.getIterator()).getIterator());
            t("new2", () -> new AttributedString(q.getIterator(), f, e).getIterator());
            t("new3", () -> new AttributedString(q.getIterator(), f, e, new Attribute[] {K[1], K[2]}).getIterator());
            t("new4", () -> new AttributedString(q.getIterator(null, f, e)).getIterator());
            AttributedCharacterIterator i = q.getIterator(), j = (AttributedCharacterIterator) i.clone();
            System.out.println(i.equals(j) + " " + i.equals(q.getIterator()) + " " + (i.last() == CharacterIterator.DONE) + i.getIndex() + i.previous() + i.getIndex()
                    + i.next() + i.next() + i.next() + i.getIndex() + i.equals(j));
            t("set", () -> i.setIndex(r.nextInt(12) - 1));
        }
        t("n1", () -> new AttributedString((String) null));
        t("n2", () -> new AttributedString("a", null));
        t("n3", () -> {
            new AttributedString("a").addAttribute(null, 1);
            return 0;
        });
        t("n4", () -> {
            new AttributedString("a").addAttribute(null, 1, 0, 0);
            return 0;
        });
        t("n5", () -> {
            new AttributedString("").addAttribute(K[0], 1, 0, 0);
            return 0;
        });
        t("n6", () -> new AttributedString((AttributedCharacterIterator) null));
        t("n7", () -> {
            new AttributedString("a").addAttributes(null, 0, 1);
            return 0;
        });
        System.out.println(K[0] + " " + new Annotation(5) + " " + NumberFormat.Field.INTEGER);
        StringCharacterIterator c = new StringCharacterIterator("abc", 1, 2, 1);
        System.out.println(c.current() + "" + c.next() + c.previous() + c.previous() + c.last() + c.first() + c.hashCode() + c.equals(c.clone()) + c.getIndex());
        t("c1", () -> new StringCharacterIterator("abc", 2, 1, 1));
        t("c2", () -> new StringCharacterIterator("abc", 0, 1, 2));
        t("c3", () -> new StringCharacterIterator(null));
        t("c4", () -> c.setIndex(0));
        t("c5", () -> new StringCharacterIterator("abc", 0, 4, 1));
        StringCharacterIterator e = new StringCharacterIterator("");
        System.out.println((int) e.first() + " " + (int) e.last() + " " + (int) e.current() + (int) e.previous() + e.getEndIndex());
    }
}
