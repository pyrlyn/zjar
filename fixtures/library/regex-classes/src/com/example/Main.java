package com.example;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/** Which of all characters are in the classes with a name. */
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
        for (String name : ("Cn Lu Ll Lt Lm Lo Mn Me Mc Nd Nl No Zs Zl Zp Cc Cf Co Cs Pd Ps Pe Pc Po Sm Sc Sk So Pi Pf L M N Z C P S LC LD L1 "
            + "all javaLowerCase javaUpperCase javaAlphabetic javaIdeographic javaTitleCase javaDigit javaDefined javaLetter "
            + "javaLetterOrDigit javaJavaIdentifierStart javaJavaIdentifierPart javaUnicodeIdentifierStart "
            + "javaUnicodeIdentifierPart javaIdentifierIgnorable javaSpaceChar javaWhitespace javaISOControl javaMirrored").split(" ")) {
            show("\\p{" + name + "}+", 0);
        }
        for (String name : "ASCII Alnum Alpha Blank Cntrl Digit Graph Lower Print Punct Space Upper XDigit".split(" ")) {
            show("\\p{" + name + "}+", 0, Pattern.UNICODE_CHARACTER_CLASS);
        }
        for (String name : ("Alphabetic Letter Ideographic Lowercase Uppercase Titlecase White_Space WhiteSpace Control Punctuation Hex_Digit "
            + "Assigned Noncharacter_Code_Point Digit Alnum Blank Graph Print Word Join_Control Emoji Lower Punct").split(" ")) {
            show("\\p{Is" + name + "}+", 0);
        }
        for (String name : "Lu Lt Lower javaUpperCase javaTitleCase IsLowercase IsUppercase IsTitlecase".split(" ")) {
            show("\\p{" + name + "}+", Pattern.CASE_INSENSITIVE);
        }
    }
}
