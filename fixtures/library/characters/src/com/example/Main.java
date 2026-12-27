package com.example;

import java.util.Locale;

/** What Character says about every character, and about numbers that are none. */
public class Main {
    static int hash;

    static void add(boolean value) {
        hash = hash * 31 + (value ? 1 : 2);
    }

    static void add(int value) {
        hash = hash * 31 + value;
    }

    static void classes(int c) {
        add(Character.isLetter(c));
        add(Character.isLetterOrDigit(c));
        add(Character.isDigit(c));
        add(Character.isAlphabetic(c));
        add(Character.isIdeographic(c));
        add(Character.isUpperCase(c));
        add(Character.isLowerCase(c));
        add(Character.isTitleCase(c));
        add(Character.isDefined(c));
        add(Character.isSpaceChar(c));
        add(Character.isWhitespace(c));
        add(Character.isISOControl(c));
        add(Character.isMirrored(c));
    }

    static void names(int c) {
        add(Character.isIdentifierIgnorable(c));
        add(Character.isJavaIdentifierStart(c));
        add(Character.isJavaIdentifierPart(c));
        add(Character.isUnicodeIdentifierStart(c));
        add(Character.isUnicodeIdentifierPart(c));
    }

    static void numbers(int c) {
        add(Character.getType(c));
        add(Character.getDirectionality(c));
        add(Character.getNumericValue(c));
        add(Character.digit(c, 36));
    }

    static void cases(int c) {
        add(Character.toUpperCase(c));
        add(Character.toLowerCase(c));
        add(Character.toTitleCase(c));
    }

    @SuppressWarnings("deprecation")
    static void units(char c) {
        add(Character.isLetter(c));
        add(Character.isLetterOrDigit(c));
        add(Character.isUpperCase(c));
        add(Character.isLowerCase(c));
        add(Character.isTitleCase(c));
        add(Character.isDefined(c));
        add(Character.isSpaceChar(c));
        add(Character.isISOControl(c));
        add(Character.isMirrored(c));
        add(Character.isIdentifierIgnorable(c));
        add(Character.isJavaIdentifierStart(c));
        add(Character.isJavaIdentifierPart(c));
        add(Character.isJavaLetter(c));
        add(Character.isJavaLetterOrDigit(c));
        add(Character.isUnicodeIdentifierStart(c));
        add(Character.isUnicodeIdentifierPart(c));
        add(Character.getType(c));
        add(Character.getDirectionality(c));
        add(Character.getNumericValue(c));
        add(Character.toUpperCase(c));
        add(Character.toLowerCase(c));
        add(Character.toTitleCase(c));
    }

    /** One line for each of the four, for characters from {@code from} to before {@code to}. */
    static void line(String name, int from, int to) {
        hash = 7;
        for (int c = from; c < to; c++) classes(c);
        System.out.print(name + " " + hash);
        hash = 7;
        for (int c = from; c < to; c++) names(c);
        System.out.print(" " + hash);
        hash = 7;
        for (int c = from; c < to; c++) numbers(c);
        System.out.print(" " + hash);
        hash = 7;
        for (int c = from; c < to; c++) cases(c);
        System.out.println(" " + hash);
    }

    static void show(int c) {
        System.out.println(c + " " + Character.getType(c) + " " + Character.getDirectionality(c) + " " + Character.getNumericValue(c)
            + " " + Character.isLetter(c) + " " + Character.isDefined(c) + " " + Character.isISOControl(c)
            + " " + Character.isJavaIdentifierPart(c) + " " + Character.toUpperCase(c) + " " + Character.toLowerCase(c));
    }

    public static void main(String[] args) {
        line("first", 0, 0x80);
        line("latin", 0x80, 0x100);
        for (int block = 0; block < 0x110; block++) line("block " + block, block << 12, (block + 1) << 12);
        hash = 7;
        for (int c = 0; c <= Character.MAX_VALUE; c++) units((char) c);
        System.out.println("units " + hash);
        // The rest is not a character of Unicode.
        for (int c : new int[] {-1, 0x10FFFF, 0x110000, Integer.MIN_VALUE, Integer.MAX_VALUE}) show(c);
        for (char c : new char[] {'a', 'Z', '7', '_', '$', '\u00e9', '\u01c5', '\u2167', '\u4e00', '\ud83d'}) show(c);
        for (Locale locale : new Locale[] {Locale.ROOT, Locale.ENGLISH, Locale.US, Locale.UK}) {
            System.out.println("[" + locale + "] " + locale.getLanguage() + " " + locale.getCountry() + " " + locale.hashCode() + " " + (locale == Locale.US));
        }
    }
}
