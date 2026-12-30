package com.example;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/** Which of all characters are in the classes of the first scripts. The others are in regex-more-scripts. */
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
        for (String script : ("COMMON LATIN GREEK CYRILLIC ARMENIAN HEBREW ARABIC SYRIAC THAANA DEVANAGARI BENGALI GURMUKHI "
            + "GUJARATI ORIYA TAMIL TELUGU KANNADA MALAYALAM SINHALA THAI LAO TIBETAN MYANMAR GEORGIAN HANGUL "
            + "ETHIOPIC CHEROKEE CANADIAN_ABORIGINAL OGHAM RUNIC KHMER MONGOLIAN HIRAGANA KATAKANA BOPOMOFO HAN YI "
            + "OLD_ITALIC GOTHIC DESERET INHERITED TAGALOG HANUNOO BUHID TAGBANWA LIMBU TAI_LE LINEAR_B UGARITIC "
            + "SHAVIAN OSMANYA CYPRIOT BRAILLE BUGINESE COPTIC NEW_TAI_LUE GLAGOLITIC TIFINAGH SYLOTI_NAGRI "
            + "OLD_PERSIAN KHAROSHTHI BALINESE CUNEIFORM PHOENICIAN PHAGS_PA NKO SUNDANESE BATAK LEPCHA OL_CHIKI "
            + "VAI SAURASHTRA KAYAH_LI REJANG LYCIAN CARIAN LYDIAN CHAM TAI_THAM TAI_VIET AVESTAN "
            + "EGYPTIAN_HIEROGLYPHS SAMARITAN MANDAIC LISU BAMUM JAVANESE MEETEI_MAYEK IMPERIAL_ARAMAIC "
            + "OLD_SOUTH_ARABIAN INSCRIPTIONAL_PARTHIAN INSCRIPTIONAL_PAHLAVI OLD_TURKIC BRAHMI KAITHI").split(" ")) {
            show("\\p{Is" + script + "}+", 0);
        }
    }
}
