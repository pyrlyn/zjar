package com.example;

import java.util.*;

/** What a Locale is made of: constructors, tags of BCP 47, Builder, extensions, ISO codes and the defaults. */
public final class Main {
  interface R { Object run() throws Exception; }
  static void t(String n, R r) { try { System.out.println(n + ": " + r.run()); } catch (Throwable e) { System.out.println(n + "! " + e+ (e instanceof IllformedLocaleException ? " @" + ((IllformedLocaleException) e).getErrorIndex() : "")); } }
  static String d(Locale l) { return l + " [" + l.getLanguage() + "|" + l.getScript() + "|" + l.getCountry() + "|" + l.getVariant() + "] " + l.toLanguageTag() + " " + l.getExtensionKeys() + l.getUnicodeLocaleKeys() + l.getUnicodeLocaleAttributes() + " " + l.hashCode()+ " " + Locale.forLanguageTag(l.toLanguageTag()).equals(l); }

  public static void main(String[] args) {
    for (String[] s : new String[][] {{"EN","us"},{"de"},{"no","NO","NY"},{"ja","JP","JP"},{"th","TH","TH"},{"iw"},{"in"},{"ji"},{"he"},{"xx_y","12"},{"","us"},{"","","WIN"},{"de","DE","POSIX_x"},{"english"},{"de","419"},{"de","DE","1996_abcde"},{"de","","a-b"},{"","","abcde"},{"DE","deu"},{"e"},{"sr","RS","Latn"},{"de","DE","ab_cdefghijk_12345"}, {"toolonglang","XX","v"},{"de","DE","lvariant"}, {"\u0130","\u0131"}})
      t(String.join(",", s), () -> d(s.length == 1 ? new Locale(s[0]) : s.length == 2 ? new Locale(s[0], s[1]) : new Locale(s[0], s[1], s[2])));
    for (String s : new String[] {"en-US","EN-latn-us","de-DE-1996-u-co-phonebk-x-foo-bar","x-private","und","und-US","zh-cmn-Hans-CN","sl-rozaj-biske","i-klingon","i-default","en-GB-oed","art-lojban","zh-min-nan","de-419-DE","a-DE","ar-a-aaa-b-bbb-a-ccc","de-u-attr1-attr2-co-phonebk","ja-JP-u-ca-japanese-x-lvariant-JP","en-US-u-ca-gregory-nu","iw-IL","","de_DE","de-DE-","de--DE","no-NO-x-lvariant-NY","th-TH-u-ca-buddhist-x-lvariant-TH","de-abcdefghi","en-a","en-x","zh-yue-HK","es-419","en-123","en-u-","fr-u-co","en-t-jp-x-1","sgn-BE-FR","und-x-lvariant-a-b","EN-u-CO-PhoneBK-kn-TRUE"})
      t(s, () -> d(Locale.forLanguageTag(s)));
    t("null", () -> new Locale(null)); t("null", () -> new Locale("a", null)); t("null", () -> Locale.forLanguageTag(null));t("null", () -> new Locale("a", "b",null));
    t("same", () -> Locale.forLanguageTag("de-DE") == Locale.GERMANY); t("same", () -> Locale.forLanguageTag("fi-FI") == Locale.forLanguageTag("fi-FI"));t("same", () -> new Locale.Builder().setLanguage("en").build() == Locale.ENGLISH);
    for (String s : new String[] {"de","DEU","d","english1","","e1", null}) t("lang " + s, () -> d(new Locale.Builder().setLanguage(s).build()));
    for (String s : new String[] {"latn","la","","12ab",null}) t("script " + s, () -> d(new Locale.Builder().setLanguage("en").setScript(s).build()));
    for (String s : new String[] {"us","usa","419","","4",null}) t("region " + s, () -> d(new Locale.Builder().setRegion(s).build()));
    for (String s : new String[] {"polyton","POLYTON-1996","abc","1abc","polyton_1996","","a_b_","polyton_polyton",null}) t("variant " + s, () -> d(new Locale.Builder().setLanguage("en").setVariant(s).build()));
    for (String s : new String[] {"a","ab","ab-cd","","ab--cd","abcdefghi",null}) for (char c : "axu1!".toCharArray()) t("ext " + c + s, () -> d(new Locale.Builder().setLanguage("en").setExtension(c, s).build()));
    t("kw", () -> d(new Locale.Builder().setLanguage("en").setUnicodeLocaleKeyword("CO","PhoneBK").setUnicodeLocaleKeyword("ca","").addUnicodeLocaleAttribute("Attr").addUnicodeLocaleAttribute("abc").build()));
    t("kw", () -> d(new Locale.Builder().setUnicodeLocaleKeyword("c","x").build())); t("kw", () -> d(new Locale.Builder().setUnicodeLocaleKeyword("co","x").build())); t("kw", () -> d(new Locale.Builder().addUnicodeLocaleAttribute("ab").build()));t("kw", () -> d(new Locale.Builder().setUnicodeLocaleKeyword(null,"x").build()));t("kw", () -> d(new Locale.Builder().addUnicodeLocaleAttribute("abc").removeUnicodeLocaleAttribute("ABC").build()));
    for (Locale l : new Locale[] {new Locale("ja","JP","JP"), new Locale("no","NO","NY"), new Locale("th","TH","TH"), new Locale("de","DE","Bad!"), new Locale("xx_y"), new Locale("de","XXX")}) t("setLocale " + l, () -> d(new Locale.Builder().setLocale(l).build()));
    for (String s : new String[] {"en-US","","de_DE","de-DE-","x-a","i-klingon","de-u-co-a", "a-DE"}) t("tag " + s, () -> d(new Locale.Builder().setLanguageTag(s).build()));
    t("strip", () -> Locale.forLanguageTag("de-u-co-phonebk-x-a").stripExtensions() + " " + Locale.forLanguageTag("de-u-co-phonebk-x-a").getExtension('u') + Locale.forLanguageTag("de-u-co-phonebk-x-a").getExtension('x')+ Locale.forLanguageTag("de-u-co-phonebk-x-a").getExtension('b')+Locale.forLanguageTag("de-u-co-phonebk-x-a").getUnicodeLocaleType("CO"));
    t("ge", () -> Locale.US.getExtension('!')); t("ge", () -> Locale.US.getUnicodeLocaleType("a")); t("ge", () -> Locale.US.getUnicodeLocaleType(null));
    t("n", () -> Locale.getISOCountries().length + " " + Locale.getISOLanguages().length + " " + Locale.getAvailableLocales().length + " " + Locale.getISOCountries(Locale.IsoCountryCode.PART3).size()+" " + Locale.getISOCountries(Locale.IsoCountryCode.PART1_ALPHA3).size());
    t("iso3", () -> Locale.US.getISO3Country() + Locale.US.getISO3Language() + new Locale("xx","").getISO3Country()); t("iso3", () -> new Locale("xx","YY").getISO3Country());t("iso3", () -> new Locale("xx","YY").getISO3Language());t("iso3", () -> new Locale("abc","123").getISO3Language());
    t("dn", () -> new Locale("de","DE","WIN").getDisplayName() + "|" + Locale.forLanguageTag("sr-Latn-RS-x-a").getDisplayName() + "|" + Locale.ROOT.getDisplayName() + "|" + new Locale("xx","YY").getDisplayName() + "|" + Locale.GERMANY.getDisplayName(Locale.ROOT));
    t("def", () -> { Locale.setDefault(Locale.GERMANY); return Locale.getDefault() + " " + Locale.getDefault(Locale.Category.DISPLAY) + String.format("%.2f", 1.5); });
    t("def", () -> { Locale.setDefault(Locale.Category.FORMAT, Locale.US); return Locale.getDefault() + " " + Locale.getDefault(Locale.Category.FORMAT); });
    t("def", () -> { Locale.setDefault(null); return 1;}); t("def", () -> { Locale.setDefault(null, null); return 1;}); t("def", () -> { return Locale.getDefault(null);});
    t("null", () -> "["+new Locale.Builder().setLanguage("de").setLanguageTag(null).build()+"]");
    t("null", () -> Locale.forLanguageTag(null));
    t("null", () -> new Locale.Builder().setUnicodeLocaleKeyword(null,"x"));
    t("null", () -> Locale.US.getUnicodeLocaleType(null));
    t("null", () -> new Locale.Builder().addUnicodeLocaleAttribute(null));
    t("null", () -> Locale.getISOCountries(null));
    t("null", () -> Locale.US.getDisplayCountry(null));
    t("null", () -> Locale.US.getDisplayScript(null) + Locale.US.getDisplayVariant(null));
    t("null", () -> Locale.US.getDisplayLanguage(null));
    t("null", () -> { Locale.setDefault(null, Locale.US); return 1; });
  }
}
