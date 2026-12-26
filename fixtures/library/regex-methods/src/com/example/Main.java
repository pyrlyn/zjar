package com.example;

import java.util.Arrays;
import java.util.function.Function;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/** What the methods give and throw, before and after a match and with wrong arguments. */
public final class Main {
    private interface Value {
        Object get();
    }

    private static void show(String name, Value value) {
        try {
            System.out.println(name + " = " + value.get());
        } catch (RuntimeException e) {
            System.out.println(name + " ! " + e);
        }
    }

    public static void main(String[] a) {
        Matcher m = Pattern.compile("(?<x>a)(b)?").matcher("zab a");
        show("start", () -> m.start());
        show("start0", () -> m.start(0));
        show("startx", () -> m.start("x"));
        show("end", () -> m.end());
        show("end1", () -> m.end(1));
        show("group", () -> m.group());
        show("group1", () -> m.group(1));
        show("groupx", () -> m.group("x"));
        show("ts", () -> m.toString());
        show("find", () -> m.find());
        show("s9", () -> m.start(9));
        show("s-1", () -> m.start(-1));
        show("e9", () -> m.end(9));
        show("g9", () -> m.group(9));
        show("gy", () -> m.group("y"));
        show("sy", () -> m.start("y"));
        show("gnull", () -> m.group((String) null));
        show("ts", () -> m.toString());
        show("find9", () -> m.find(9));
        show("find-1", () -> m.find(-1));
        show("region", () -> m.region(3, 2));
        show("region", () -> m.region(-1, 2));
        show("region", () -> m.region(0, 9));
        show("usenull", () -> m.usePattern(null));
        for (String r : new String[] {
            "$", "$x", "${", "${x", "${x}", "${y}", "${1}", "${}", "$9", "$1", "$12", "$2", "\\", "\\$", "a\\\\b",
            "${x_y}", "$ 1", "${-",
        })
            show("replace " + r, () -> Pattern.compile("(?<x>a)(b)?").matcher("zab a").replaceAll(r));
        show("replnull", () -> Pattern.compile("a").matcher("a").replaceAll((String) null));
        show("replnull2", () -> Pattern.compile("a").matcher("b").replaceAll((String) null));
        show("replfirstnull", () -> Pattern.compile("a").matcher("b").replaceFirst((String) null));
        show("replfnull", () -> Pattern.compile("a").matcher("b").replaceAll((Function<MatchResult, String>) null));
        show("replfnull", () -> Pattern.compile("a").matcher("a").replaceAll(x -> null));
        show("replfirstf", () -> Pattern.compile("a").matcher("ba").replaceFirst(x -> "$" ));
        show("compilenull", () -> Pattern.compile(null));
        show("compilenull", () -> Pattern.compile(null, 2));
        show("matchernull", () -> Pattern.compile("a").matcher(null));
        show("matches", () -> Pattern.matches("a", null));
        show("resetnull", () -> Pattern.compile("a").matcher("a").reset(null));
        show("splitnull", () -> Pattern.compile("a").split(null));
        show("quotenull", () -> Pattern.quote(null));
        show("quote", () -> Pattern.quote("a\\Eb\\E"));
        show("quote", () -> Pattern.quote(""));
        show("qr", () -> Matcher.quoteReplacement("a$\\b"));
        show("qr", () -> Matcher.quoteReplacement(null));
        MatchResult r0 = Pattern.compile("(a)").matcher("a").toMatchResult();
        show("mr start", () -> r0.start());
        show("mr group", () -> r0.group());
        show("mr start1", () -> r0.start(1));
        show("mr count", () -> r0.groupCount());
        show("mr g1", () -> r0.group(1));
        Matcher m2 = Pattern.compile("(a)").matcher("ba");
        m2.find();
        MatchResult r1 = m2.toMatchResult();
        show("mr", () -> r1.start(2));
        show("mr", () -> r1.end(-1));
        show("mr", () -> r1.group(7));
        show("mr", () -> r1.group(1) + r1.start(1) + r1.end());
        show("app", () -> Pattern.compile("a").matcher("a").appendReplacement(new StringBuilder(), "x"));
        show("cme", () -> { Matcher q = Pattern.compile("a").matcher("aa"); return q.replaceAll(x -> { q.reset(); return ""; }); });
        show("cme2", () -> { Matcher q = Pattern.compile("a").matcher("aa"); return q.replaceFirst(x -> { q.find(); return ""; }); });
        show("cme3", () -> { Matcher q = Pattern.compile("a").matcher("aa"); return q.results().peek(x -> q.reset()).count(); });
        show("cme4", () -> { Matcher q = Pattern.compile("a").matcher("aa"); q.results().forEach(x -> q.find()); return 0; });
        show("sas", () -> Arrays.toString(Pattern.compile(",").splitAsStream(",a,,b,,").toArray()));
        show("sas", () -> Arrays.toString(Pattern.compile(",").splitAsStream("").toArray()));
        show("sas", () -> Arrays.toString(Pattern.compile("").splitAsStream("abc").toArray()));
        show("sas", () -> Pattern.compile("").splitAsStream("abc").spliterator().characteristics());
        show("sas", () -> Pattern.compile("").matcher("abc").results().spliterator().characteristics());
        for (int l : new int[] {0,1,2,3,-1,9})
            for (String s : new String[] {"",",",",a,,b,,","abc"})
            for (String p : new String[] {",","","x*"})
            show("split " + l + s + "|" + p, () -> Arrays.toString(Pattern.compile(p).split(s, l)));
        show("flag", () -> Pattern.compile("a", 0x400));
        show("ap", () -> Pattern.compile("a").asPredicate().test("ba"));
        show("amp", () -> Pattern.compile("a").asMatchPredicate().test("ba"));
        show("eq", () -> Pattern.compile("a").equals(Pattern.compile("a")));
        show("ex", () -> Pattern.compile("a\n(b"));
        show("ex", () -> new PatternSyntaxException("d", "abc", 1).getMessage());
        show("ex", () -> new PatternSyntaxException("d", "abc", 3).getMessage());
        show("ex", () -> new PatternSyntaxException("d", "abc", -1).getMessage());
        show("ex", () -> new PatternSyntaxException("d", null, 1).getMessage());
        show("ex", () -> new PatternSyntaxException(null, "\ta", 1).getMessage());
        for (String n : new String[] {
            "ALPHA", "alpha", "Alpha", "aLpHa", "IsAlpha", "ISALPHA", "Lower", "LOWER", "ASCII", "ascii", "Cntrl",
            "XDigit", "Punct", "Space", "Blank", "Graph", "Print", "Alnum", "Digit", "Upper", "Word", "WORD", "L", "l",
            "Lu", "javaLetter",
        })
            show("(?U) " + n, () -> { Pattern p = Pattern.compile("(?U)\\p{" + n + "}"); int c = 0; for (int i = 0; i < 0x30000; i++) if (p.matcher(new String(Character.toChars(i))).matches()) c++; return c; });
        show("string split", () -> Arrays.toString("a,b".split(null)));
        show("string repl", () -> "a,b".replaceAll(",", null));
        show("string repl", () -> "a,b".replaceAll(null, ""));
        show("string m", () -> "a,b".matches(null));
    }
}
