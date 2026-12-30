package com.example;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/** All matches: what may stand in a look behind, what groups keep from earlier rounds, and the ends of the text. */
public final class Main {
    private static void show(String pattern, String text) {
        StringBuilder result = new StringBuilder(pattern).append("  ").append(text.replace("\n", "\\n").replace("\r", "\\r")).append(" ");
        try {
            Matcher m = Pattern.compile(pattern).matcher(text);
            while (m.find()) {
                result.append(" [").append(m.start()).append('-').append(m.end());
                for (int i = 1; i <= m.groupCount(); i++) result.append(',').append(m.group(i));
                result.append(']');
            }
            result.append(m.hitEnd() ? " hit" : "").append(m.requireEnd() ? " require" : "");
        } catch (PatternSyntaxException e) {
            result.append(' ').append(e.getDescription()).append(" @").append(e.getIndex());
        }
        System.out.println(result);
    }

    public static void main(String[] args) {
        String[] behind = {
            "a*", "a+", "xa*", "xa+", "xa*y*", "a{2,}", "xa{2,}", "xa{0,5}", "(?:ab)*", "(?:ab)+", "(ab)*", "x(?:ab)*",
            "(?:a|b)*", "(?:a*b)*", "(?:a+b){2}", "(?:a?b){2}", "(?:a?b)*", "(?:a{1,2}b)*", "(?:a{2}b)*", "(a{2}b)+",
            "x?", "xa?", "(?:a|xa)?", "(?:xa)?", "a*?", "a+?", "xa*?", "xa*+", "(?:ab)*+", "(?:a|b)*+",
            "(?:a|b){0,3}+", "(?>a*)", "(?>a|b)*", "(?>ab)*", "\\R", "\\R*", "x\\R?", "(?=a*)a", "(?<=a)a", "^a*",
            "\\b\\w+", "(?:x(?:a|b))", "(?:x(?:a|b)){2}", "a{1,3}b{1,3}", "(?:a{1,3}b){2}", "(?:a{3}){2}",
            "a{1000000000}{3}", "(?:a{1000000000}){3}", "a{2147483647}", "xa{2147483646}", "xxa{0,2147483646}",
            "(a)\\1", "(?i)(a)\\1", "[^x]*", "x.*", "\\d*", "(?:ab)*?", "(?:a|b)*?", "(?:ab)??", "()*", "(?:)*",
            "(?:^)*a", "(?:ab|c)(?:d|ef)", "\\p{L}*", "(?:a|b*)", "(?:a*|b)", "(?:xa*|b)", "x{0}", "(?:xa*){0}",
            "(?:a*){1}", "(a*)", "x(a*)", "(?:x(?:a*))b?",
        };
        for (String part : behind) show("(?<=" + part + ")b?", "xaabxabxbbxababxaaab\nx\r\nab");
        String[][] rounds = {
            {"(?:(.)b)*.b", "abcbdb"}, {"(?!(a)b)a|a", "ab"}, {"(?!(a))x|a", "a"}, {"(?>(a)|b)c|(a)", "a"},
            {"(?=(a))ab|a", "ac"}, {"((a)|b)*", "ab"}, {"(?:(a)|b)*", "ab"}, {"(?:(a)|(b))*c|ab", "ab"},
            {"((a)(b)?)*", "aba"}, {"(?:(a)(b)?)*+", "aba"}, {"(?:(a)|b)*?c", "abc"}, {"(?:(.)(.))*..", "abcdef"},
            {"((.)(.))*..", "abcdef"}, {"(?:(.)(.)){1,2}.", "abcd"}, {"(?:(.)(.)){1,2}..", "abcd"}, {"(a*)*", "aa"},
            {"(a*)+", "aa"}, {"(a*?)*b", "aab"}, {"(?:a*)*b", "aac"}, {"(a|b*)*c", "abbc"}, {"(|a)*", "aa"},
            {"(|a)+", "aa"}, {"(a|)*", "aa"}, {"(?:|a){3}", "aa"}, {"(?:a?){3}?", "aa"}, {"(a??)*?b", "aab"},
            {"(a){2,3}", "aaaa"}, {"(a){2,3}?a", "aaaa"}, {"(a)*a", "aaa"}, {"(ab)*abc", "ababc"},
            {"(?:(a)b)*abc", "ababc"}, {"(a\\1?)*", "aaaa"}, {"(a)?\\1b", "ab"}, {"(?:(a)|b\\1)+", "aba"},
            {"(?<x>a)|b", "ba"},
        };
        for (String[] of : rounds) show(of[0], of[1]);
        String[] ends = {
            "a$", "a\\Z", "a\\z", "(?m)a$", "(?m)^", "(?m)$", "(?d)a$", "(?dm)a$", "(?dm)^", "$", "\\Z", "\\z", "\\b",
            "a\\b", "\\B", "\\Ga", "^a", "a*", "a+?", "a|b", "abc", "a{2}", "(?!a)", "\\R", "\\r", "(?=b)", "\\r\\n$",
        };
        for (String pattern : ends) {
            for (String text : new String[] {
                "a", "a\n", "a\r\n", "a\r", "a\n\n", "aa\u2028b", "ab a", "", "\n",
            }) show(pattern, text);
        }
        // Without the check of loops that failed before, this takes years.
        show("(a+)+$", "a".repeat(40) + "b");
        show("(?:a|b)*c|\\w+", "ab".repeat(50));
    }
}
