package com.example;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/** Which of all characters are in sets, and in the classes of a block. */
public final class Main {
    private static String text;

    private static void show(String pattern, int... flags) {
        for (int flag : flags) {
            String result;
            try {
                Matcher m = Pattern.compile(pattern, flag).matcher(text);
                int count = 0;
                long places = 0;
                while (m.find()) {
                    count += m.end() - m.start();
                    places = places * 31 + m.start();
                }
                result = count + " " + Long.toHexString(places);
            } catch (PatternSyntaxException e) {
                result = e.getDescription() + " @" + e.getIndex();
            }
            System.out.println(pattern + " " + flag + " " + result);
        }
    }

    public static void main(String[] args) {
        StringBuilder all = new StringBuilder();
        // Up to the last letter of the planes 0 and 1, and some of the others.
        for (int c = 0; c < 0x1F000; c++) if (c < 0x4E10 || c > 0x9F00 && c < 0xAC10 || c > 0xD790 && c < 0x17000 || c > 0x18000) all.appendCodePoint(c);
        for (int c = 0x2FFF0; c < 0x30010; c++) all.appendCodePoint(c);
        text = all.appendCodePoint(0xE0001).appendCodePoint(0xF0000).appendCodePoint(0x10FFFF).toString();
        for (String set : ("\\d \\D \\s \\S \\w \\W \\h \\H \\v \\V . [\\w&&\\D] [^\\s\\w] [a-zA-Z] [^a-z] [K-\\u212a] [\\u00c0-\\u0250] "
            + "[\\u0100-\\uffff] [\\u0370-\\u03ff\\u1f00-\\u1fff] [\\ud800-\\udfff] [\\u0130-\\u0131] \\u00b5 \\u00df k [k] s").split(" ")) {
            show(set + "+", 0, Pattern.CASE_INSENSITIVE, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE, Pattern.UNICODE_CHARACTER_CLASS);
        }
        show("\\R", 0);
        for (String block : ("BasicLatin Latin-1Supplement Greek GreekandCoptic greek_extended Cyrillic CyrillicSupplementary Emoticons Specials "
            + "HighSurrogates High_Private_Use_Surrogates LowSurrogates CombiningMarksforSymbols Nowhere").split(" ")) {
            show("\\p{In" + block + "}+", 0);
            show("\\P{block=" + block + "}+", 0);
        }
    }
}
