package com.example;

import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/** Which patterns are right, what is wrong with the others, and the flags that they end with. */
public final class Main {
    private static void show(String pattern, int flags) {
        String text = pattern.replace("\n", "\\n") + "  " + flags;
        try {
            System.out.println(text + " -> " + Pattern.compile(pattern, flags).flags());
        } catch (PatternSyntaxException e) {
            System.out.println(text + " | " + e.getDescription() + " @" + e.getIndex());
        } catch (IllegalArgumentException e) {
            System.out.println(text + " | " + e);
        }
    }

    public static void main(String[] args) {
        if (args.length != 0) {
            // Those that Java takes and zjar does not.
            for (String pattern : args) {
                try {
                    System.out.println(Pattern.compile(pattern));
                } catch (UnsupportedOperationException e) {
                    System.out.println(e.getMessage());
                }
            }
            return;
        }
        String[] patterns = {
            "*a", "+", "?", "a**", "a*+", "a*?", "a???", "a+?+", "(", "(a", ")", "a)", "(?", "(?a)", "(?i", "(?i)a",
            "(?i:a", "(?i-s:a)", "(?-)", "(?z)", "(?=a", "(?!a", "(?<a", "(?<a>", "(?<a>b)", "(?<a>b)(?<a>c)",
            "(?<1a>b)", "(?<>b)", "(?<a_b>c)", "(?<=a*)b", "(?<=a{1,3})b", "(?<!a+)b", "(?<=(a))b", "(?<=a|bc)d",
            "(?<=\\1)(a)", "(a)(?<=\\1)", "(?<z", "(?<?", "(?@a)", "(?>a", "\\", "a\\", "\\x", "\\x4", "\\x4g", "\\x{",
            "\\x{41", "\\x{110000}", "\\x{41}", "\\x{}", "\\u", "\\u12", "\\u1234", "\\uD83D\\uDE00", "\\0", "\\08",
            "\\07", "\\0377", "\\0400", "\\c", "\\ca", "\\q", "\\y", "\\i", "\\j", "\\l", "\\m", "\\o", "\\g", "\\C",
            "\\E", "\\F", "\\I", "\\J", "\\K", "\\L", "\\M", "\\O", "\\T", "\\U", "\\Y", "\\N", "\\N{", "\\R", "\\k",
            "\\k<", "\\k<a", "\\k<a>", "(?<a>b)\\k<a>", "\\k<a>(?<a>b)", "\\1", "(a)\\2", "\\1(a)", "(a)\\11", "\\8",
            "\\Q", "\\Qa", "\\Qa\\E", "\\Qa\\Eb*", "\\Qab\\E*", "a\\Q*\\E+", "\\E", "\\p", "\\p{", "\\p{L", "\\p{}",
            "\\pL", "\\pZ", "\\pX", "\\p{L}", "\\p{Lu}", "\\p{Foo}", "\\p{IsL}", "\\p{IsFoo}", "\\p{IsLatin}",
            "\\p{InFoo}", "\\p{InGreek}", "\\p{InBasicLatin}", "\\p{In Basic Latin}", "\\p{script=Latin}",
            "\\p{sc=foo}", "\\p{blk=foo}", "\\p{block=Greek}", "\\p{gc=Lu}", "\\p{general_category=Foo}",
            "\\p{gc=foo}", "\\p{x=y}", "\\p{=}", "\\p{javaLowerCase}", "\\p{javaFoo}", "\\p{Alpha}",
            "\\p{IsAlphabetic}", "\\p{isalphabetic}", "\\p{IsAlpha}", "\\p{alpha}", "\\p{L1}", "\\p{all}", "\\p{LC}",
            "\\p{LD}", "\\p{ASCII}", "\\p{IsWhite_Space}", "\\p{IsWord}", "\\P{L}", "\\p{^L}", "[", "[]", "[]a]",
            "[^]", "[^]a]", "[a", "[a-", "[a-]", "[-a]", "[a-z", "[z-a]", "[a-\\d]", "[\\d-a]", "[a-\\w-z]", "[a&&b]",
            "[a&&]", "[&&a]", "[&&]", "[a&&", "[a&&&b]", "[a&b]", "[&]", "[a&&&&b]", "[a[b]]", "[a[b]", "[^a[b]]",
            "[a[^b]]", "[[a]b]", "[a&&[b]c]", "[a-c&&b-d]", "[a-c&&[^b]]", "[^a-c&&b]", "[a&&^b]", "[a^b]",
            "[\\Qa\\E]", "[\\Q]\\E]", "[\\Qa", "[\\b]", "[\\B]", "[\\A]", "[\\1]", "[\\R]", "[\\X]", "[\\k]",
            "[\\h\\v\\s]", "[\\p{L}]", "[\\e\\a\\f]", "[a-\\x41]", "[A-\\x{5A}]", "[a b]", "[-]", "[--a]", "[a--b]",
            "[a-b-c]", "[a-[b]]", "[[]", "[]]", "[[]]", "{", "}", "a{", "a{1", "a{1,", "a{1,2", "a{1,2}", "a{2,1}",
            "a{,2}", "a{a}", "a{1a}", "a{99999999999}", "a{2147483647}", "a{2147483648}", "a{1}{2}", "a{1}+", "{1}",
            "a|*", "|", "a||b", "(|a)", "(*a)", "^*", "$*", "^+a", "\\b*", "\\b+", "(?=a)*", "(?i)*", "(?i)+a",
            "(?:)*", "()*", "(?:a)*", "\\b{x}", "\\b{", "\\b{g", "\\B{g}", "a b", "a #c\nb", "(?x)a b #c",
            "(?x) [a b] ", "(?x)a * b", "(?x)a { 2 }", "(?x)a\\ b", "(?x)(? i)a", "(?x)( ?:a)", "(?xi)a", "(?U)\\w",
            "(?u)a", "(?d)a", "(?m)a", "(?s)a", "(?imsdux-imsdux)a", "(?i-)a", "(?--i)", "(?i-i-i)a", "(?iq)", "(?-i",
            "(?i:a)b", "((?i)a)b", "a(?i)b|c", "(?<=a(?=b))", "(?<=(?>a))", "(?<=^)", "(?<=\\R)a", "(?<=\\b)a",
            "(?<=.{0,2}x?)a", "(?<=(?:a|b){2})c", "(?<=a{2,})b", "(?<=)a", "\\a\\e\\f\\n\\r\\t",
            "\\h\\H\\v\\V\\s\\S\\w\\W\\d\\D", "\\z\\Z\\A\\G\\b\\B", "\\_", "\\-", "\\/", "\\<", "\\ ", "\\é", "\\\n",
            "]", "a]", "-", "\\c{", "\\x{1F600}", "\uD83D\uDE00*", "[\uD83D\uDE00-\uD83D\uDE02]", "\\uD83D",
            "[\\uD83D\\uDE00]", "", "(((", "(a)(b)(c)(d)(e)(f)(g)(h)(i)(j)\\10\\11", "\\00", "\\0000", "\\01234",
        };
        for (String pattern : patterns) show(pattern, 0);
        for (int flags : new int[] {1, 2, 4, 8, 16, 32, 64, 256, 383, 512, 1024, -1, 258}) show("a", flags);
        String[] comments = {"(*","a**","[","\\E\\Q"};
        for (String pattern : comments) show(pattern, Pattern.COMMENTS);
        for (String pattern : new String[] {"(*", "a**", "[", "\\E\\Q"}) show(pattern, Pattern.LITERAL);
        for (String pattern : new String[] {
            "(?i)a", "(?U)a", "(?-i)a", "(?x)a", "(?i:a)", "b(?i)a",
        }) show(pattern, Pattern.CASE_INSENSITIVE);
    }
}
