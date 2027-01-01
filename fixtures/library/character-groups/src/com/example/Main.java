package com.example;

import java.util.Objects;
import java.util.function.Supplier;

/** The blocks, scripts and names of the characters: of many, and from texts that are right or not. */
public final class Main {
    private static final int[] PLACES = {
        -1, 0, 0x41, 0x7F, 0x378, 0x0CFF, 0x2FE0, 0x4E00, 0xAC00, 0xD800, 0xDC00, 0xE000, 0xF900, 0xFEFF, 0xFFFF, 0x17000, 0x18800, 0x18B00,
        0xE0200, 0x10FFFF, 0x110000
    };
    private static final String[] GROUPS = {
        null, "", "x", "basic latin", "BasicLatin", "basic_latin", "basic-latin", "Greek", "greek and coptic",
        "GREEK_AND_COPTIC", "SURROGATES_AREA", "phags-pa", "phagspa", "PHAGS_PA", "latin", "LATN", "zinh", "qaai",
        "miao", "ıtalic", "Latin-1 Supplement", "latin-1supplement", "latin1supplement", "latin_1_supplement"
    };
    private static final String[] NAMES = {
        null, "", " ", "latin small letter a", " LATIN SMALL LETTER A ", "LATIN  SMALL LETTER A",
        "HANGUL SYLLABLES AC00", "hangul syllables ac00", "HANGUL SYLLABLES 41", "BASIC LATIN 41", "BASIC LATIN 0041",
        "BASIC_LATIN 41", "HANGUL SYLLABLES", "CJK UNIFIED IDEOGRAPHS 4E00", "CJK UNIFIED IDEOGRAPHS 4E00x",
        "HIGH SURROGATES D800", "NO BLOCK 378", "x 110000", "GREEK 378", "GREEK 377", "greek and coptic 377", "NULL",
        "CJK UNIFIED IDEOGRAPHS 04E00", "CJK UNIFIED IDEOGRAPHS -4E00", "CJK UNIFIED IDEOGRAPHS +4E00",
        "CJKUnifiedIdeographs 4E00", "cjk_unified_ideographs 4e00", "\tNULL\n", "\u2003NULL", "LATIN 41", "BELL",
        "LATIN SMALL LETTER I", "lat\u0131n small letter a"
    };

    private static void show(Supplier<Object> value) {
        try {
            System.out.println(value.get());
        } catch (RuntimeException e) {
            System.out.println(e);
        }
    }

    public static void main(String[] args) {
        for (int c : PLACES) {
            show(() -> Character.UnicodeBlock.of(c));
            show(() -> Character.UnicodeScript.of(c));
            show(() -> Character.getName(c));
        }
        show(() -> Character.UnicodeBlock.of('\ud800'));
        for (String name : GROUPS) {
            show(() -> Character.UnicodeBlock.forName(name));
            show(() -> Character.UnicodeScript.forName(name));
            show(() -> Character.UnicodeScript.valueOf(name));
        }
        for (String name : NAMES) show(() -> Character.codePointOf(name));
        Character.Subset own = new Character.Subset("own") {};
        show(() -> own + " " + own.equals(own) + " " + (own.hashCode() == System.identityHashCode(own)));
        show(() -> new Character.Subset(null) {});
        show(() -> Character.UnicodeBlock.BASIC_LATIN instanceof Character.Subset);
        show(() -> Character.UnicodeScript.values().length + " " + Character.UnicodeScript.LATIN.ordinal());
        show(() -> Character.UnicodeBlock.SURROGATES_AREA);
        manyCharacters();
        everyCode();
    }

    private static void manyCharacters() {
        long hash = 0;
        int names = 0;
        for (int c = 0; c <= Character.MAX_CODE_POINT; c += c < 0x20000 ? 5 : 1021) {
            String name = Character.getName(c);
            if (name != null) names++;
            hash = hash * 31 + Objects.hashCode(name);
            hash = hash * 31 + String.valueOf(Character.UnicodeBlock.of(c)).hashCode();
            hash = hash * 31 + Character.UnicodeScript.of(c).name().hashCode();
            if (name != null && c % 31 == 0 && Character.codePointOf(name) != c) System.out.println("another character: " + name);
            if (c % 64 == 0) System.out.println(Integer.toHexString(c) + " " + hash + " " + names);
        }
    }

    /** Java knows some scripts by a code of four letters. */
    private static void everyCode() {
        for (int i = 0; i < 26 * 26 * 26 * 26; i += 7) {
            String code = "" + (char) ('A' + i / 17576) + (char) ('a' + i / 676 % 26) + (char) ('a' + i / 26 % 26) + (char) ('a' + i % 26);
            try {
                System.out.println(code + " " + Character.UnicodeScript.forName(code));
            } catch (IllegalArgumentException e) {
                // Not the code of a script.
            }
        }
    }
}
