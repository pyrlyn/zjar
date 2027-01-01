package com.example;

import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/** What a reader sees as one character (UAX 29), and characters by their names. */
public final class Main {
    /** A character of each kind that a grapheme knows, and some others. */
    private static final int[] KINDS = {
        'a', 0x1F600, 0x300, 0x200D, 0x1F1E6, 0x600, 0x1100, 0x1161, 0x11A8, 0xAC00, 0xAC01, 0xAD, '\r', '\n', 0xD83D
    };
    private static final String[] GRAPHEMES = {
        "\\X", "\\X+", "\\X{2}", "\\X*?a", "(\\X)\\1", "(?<=\\X)a", "(?<!\\X{1,2})a", "\\X++a", "(?i)\\X",
        "(?:\\X|a)+$", "^\\X", ".\\X", "[\\X]", "\\X\\X", "(?=\\X).", "\\X?", "\\B{g}", "\\b{x}", "\\b{", "\\b{g",
        "(?<=\\X{3})a", "\\p{Lo}\\X", "(?<=a\\X)X"
    };
    private static final String[] NAMES = {
        "\\N{LATIN SMALL LETTER A}", "\\N{latin small letter a}+",
        "[\\N{LATIN SMALL LETTER A}-\\N{LATIN SMALL LETTER C}]+", "\\N", "\\N{", "\\N{}", "\\N{x}", "\\N{x",
        "\\N{ NULL }", "\\NLATIN", "[\\N]", "[\\N{]", "[\\N{x}]", "a\\N{WHITE SMILING FACE}",
        "\\N{GOTHIC LETTER AHSA}{2}", "[^\\N{DIGIT ONE}]+", "\\N{HANGUL SYLLABLES AC00}", "\\N {NULL}", "\\N{NULL}*?",
        "(?x)\\N {NULL}", "(?x)\\N{NU LL}", "(?i)\\N{LATIN SMALL LETTER A}", "[\\N{DIGIT ONE}&&\\d]", "\\N{DIGIT ONE",
        "\\N}", "[a-\\N{LATIN SMALL LETTER C}]", "[\\N{LATIN SMALL LETTER C}-a]", "\\X+?a", "\\N{DIGIT ONE}\\X"
    };
    private static final String[] TEXTS = {
        "a", "abcd", "A", "1", "a\u263A", "\uD800\uDF30\uD800\uDF30", "\uAC00", "\0\0", "a\u263A\uFE0F"
    };

    private static String text(int... characters) {
        return new String(characters, 0, characters.length);
    }

    private static String matches(Matcher matcher) {
        StringBuilder all = new StringBuilder();
        while (matcher.find()) {
            all.append(' ').append(matcher.start()).append('-').append(matcher.end());
            if (matcher.hitEnd()) all.append('h');
            if (matcher.requireEnd()) all.append('r');
        }
        return all.append(matcher.hitEnd() ? " h" : "").toString();
    }

    public static void main(String[] args) {
        Random random = new Random(3);
        for (String regex : GRAPHEMES) {
            Pattern pattern = compile(regex);
            for (int i = 0; pattern != null && i < 60; i++) {
                StringBuilder builder = new StringBuilder(), kinds = new StringBuilder();
                for (int k = random.nextInt(8); k > 0; k--) {
                    int kind = random.nextInt(5) == 0 ? 0 : random.nextInt(KINDS.length);
                    builder.appendCodePoint(KINDS[kind]);
                    kinds.append(' ').append(Integer.toHexString(KINDS[kind]));
                }
                int length = builder.length();
                int from = i % 3 == 0 ? 0 : random.nextInt(length + 1), to = i % 3 == 0 ? length : from + random.nextInt(length - from + 1);
                boolean anchoring = random.nextBoolean(), transparent = random.nextBoolean();
                Matcher matcher = pattern.matcher(builder).region(from, to).useAnchoringBounds(anchoring).useTransparentBounds(transparent);
                System.out.print(regex + kinds + " " + from + ":" + to + " " + anchoring + " " + transparent + matches(matcher));
                matcher.reset().region(from, to);
                System.out.println(" " + matcher.matches() + " " + matcher.lookingAt() + " " + matcher.hitEnd());
            }
        }
        for (String regex : NAMES) {
            Pattern pattern = compile(regex);
            if (pattern == null) continue;
            System.out.print(regex + ":");
            for (String text : TEXTS) System.out.print(matches(pattern.matcher(text)) + ",");
            System.out.println();
        }
        manyCharacters();
    }

    private static Pattern compile(String regex) {
        try {
            return Pattern.compile(regex);
        } catch (PatternSyntaxException e) {
            System.out.println(e);
            return null;
        }
    }

    /** Many characters after and before those that tell the kinds apart. */
    private static void manyCharacters() {
        Pattern grapheme = Pattern.compile("\\X");
        int[] others = {'a', 0x1F600, 0x300, 0x1F1E6, 0x600, 0x1100, 0x1161, 0x11A8};
        long hash = 0;
        for (int c = 0; c <= Character.MAX_CODE_POINT; c += c < 0x20000 ? 7 : 1021) {
            for (int other : others) {
                Matcher matcher = grapheme.matcher(text(other, c, 0x200D, other));
                while (matcher.find()) hash = hash * 31 + matcher.end();
            }
            if (c % 64 == 0) System.out.println(Integer.toHexString(c) + " " + hash);
        }
    }
}
