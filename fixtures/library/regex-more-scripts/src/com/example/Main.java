package com.example;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/** Which of all characters are in the classes of the other scripts, after those of regex-scripts. */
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
        for (String script : ("MEROITIC_HIEROGLYPHS MEROITIC_CURSIVE SORA_SOMPENG CHAKMA SHARADA TAKRI MIAO CAUCASIAN_ALBANIAN "
            + "BASSA_VAH DUPLOYAN ELBASAN GRANTHA PAHAWH_HMONG KHOJKI LINEAR_A MAHAJANI MANICHAEAN MENDE_KIKAKUI "
            + "MODI MRO OLD_NORTH_ARABIAN NABATAEAN PALMYRENE PAU_CIN_HAU OLD_PERMIC PSALTER_PAHLAVI SIDDHAM "
            + "KHUDAWADI TIRHUTA WARANG_CITI AHOM ANATOLIAN_HIEROGLYPHS HATRAN MULTANI OLD_HUNGARIAN SIGNWRITING "
            + "ADLAM BHAIKSUKI MARCHEN NEWA OSAGE TANGUT MASARAM_GONDI NUSHU SOYOMBO ZANABAZAR_SQUARE "
            + "HANIFI_ROHINGYA OLD_SOGDIAN SOGDIAN DOGRA GUNJALA_GONDI MAKASAR MEDEFAIDRIN ELYMAIC NANDINAGARI "
            + "NYIAKENG_PUACHUE_HMONG WANCHO YEZIDI CHORASMIAN DIVES_AKURU KHITAN_SMALL_SCRIPT UNKNOWN").split(" ")) {
            show("\\p{Is" + script + "}+", 0);
        }
    }
}
