package com.example;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/** Which of all characters are in the classes with a name, in sets, and in those of a script and a block. */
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
        for (String set : ("\\d \\D \\s \\S \\w \\W \\h \\H \\v \\V . [\\w&&\\D] [^\\s\\w] [a-zA-Z] [^a-z] [K-\\u212a] [\\u00c0-\\u0250] "
            + "[\\u0100-\\uffff] [\\u0370-\\u03ff\\u1f00-\\u1fff] [\\ud800-\\udfff] [\\u0130-\\u0131] \\u00b5 \\u00df k [k] s").split(" ")) {
            show(set + "+", 0, Pattern.CASE_INSENSITIVE, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE, Pattern.UNICODE_CHARACTER_CLASS);
        }
        show("\\R", 0);
        for (String script : ("COMMON LATIN GREEK CYRILLIC ARMENIAN HEBREW ARABIC SYRIAC THAANA DEVANAGARI BENGALI GURMUKHI "
            + "GUJARATI ORIYA TAMIL TELUGU KANNADA MALAYALAM SINHALA THAI LAO TIBETAN MYANMAR GEORGIAN HANGUL "
            + "ETHIOPIC CHEROKEE CANADIAN_ABORIGINAL OGHAM RUNIC KHMER MONGOLIAN HIRAGANA KATAKANA BOPOMOFO HAN YI "
            + "OLD_ITALIC GOTHIC DESERET INHERITED TAGALOG HANUNOO BUHID TAGBANWA LIMBU TAI_LE LINEAR_B UGARITIC "
            + "SHAVIAN OSMANYA CYPRIOT BRAILLE BUGINESE COPTIC NEW_TAI_LUE GLAGOLITIC TIFINAGH SYLOTI_NAGRI "
            + "OLD_PERSIAN KHAROSHTHI BALINESE CUNEIFORM PHOENICIAN PHAGS_PA NKO SUNDANESE BATAK LEPCHA OL_CHIKI "
            + "VAI SAURASHTRA KAYAH_LI REJANG LYCIAN CARIAN LYDIAN CHAM TAI_THAM TAI_VIET AVESTAN "
            + "EGYPTIAN_HIEROGLYPHS SAMARITAN MANDAIC LISU BAMUM JAVANESE MEETEI_MAYEK IMPERIAL_ARAMAIC "
            + "OLD_SOUTH_ARABIAN INSCRIPTIONAL_PARTHIAN INSCRIPTIONAL_PAHLAVI OLD_TURKIC BRAHMI KAITHI "
            + "MEROITIC_HIEROGLYPHS MEROITIC_CURSIVE SORA_SOMPENG CHAKMA SHARADA TAKRI MIAO CAUCASIAN_ALBANIAN "
            + "BASSA_VAH DUPLOYAN ELBASAN GRANTHA PAHAWH_HMONG KHOJKI LINEAR_A MAHAJANI MANICHAEAN MENDE_KIKAKUI "
            + "MODI MRO OLD_NORTH_ARABIAN NABATAEAN PALMYRENE PAU_CIN_HAU OLD_PERMIC PSALTER_PAHLAVI SIDDHAM "
            + "KHUDAWADI TIRHUTA WARANG_CITI AHOM ANATOLIAN_HIEROGLYPHS HATRAN MULTANI OLD_HUNGARIAN SIGNWRITING "
            + "ADLAM BHAIKSUKI MARCHEN NEWA OSAGE TANGUT MASARAM_GONDI NUSHU SOYOMBO ZANABAZAR_SQUARE "
            + "HANIFI_ROHINGYA OLD_SOGDIAN SOGDIAN DOGRA GUNJALA_GONDI MAKASAR MEDEFAIDRIN ELYMAIC NANDINAGARI "
            + "NYIAKENG_PUACHUE_HMONG WANCHO YEZIDI CHORASMIAN DIVES_AKURU KHITAN_SMALL_SCRIPT UNKNOWN").split(" ")) {
            show("\\p{Is" + script + "}+", 0);
        }
        for (String block : ("BasicLatin Latin-1Supplement Greek GreekandCoptic greek_extended Cyrillic CyrillicSupplementary Emoticons Specials "
            + "HighSurrogates High_Private_Use_Surrogates LowSurrogates CombiningMarksforSymbols Nowhere").split(" ")) {
            show("\\p{In" + block + "}+", 0);
            show("\\P{block=" + block + "}+", 0);
        }
    }
}
