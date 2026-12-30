package com.example;

import java.math.BigDecimal;
import java.math.BigInteger;

public final class Main {
    private static void show(String format, Object value) {
        String text;
        try {
            text = "[" + String.format(format, value) + "]";
        } catch (RuntimeException e) {
            text = e.toString();
        }
        System.out.println(format + " " + value + " " + text);
    }

    public static void main(String[] args) {
        String[] flags = {"", "-", "#", "+", " ", "0", ",", "(", "+,", "0(", "0,", "#0", "+#", " (", "#,0(", "-(", "0+,"};
        String[] widths = {"", "1", "9", "30"};
        BigInteger[] whole = {BigInteger.ZERO, BigInteger.ONE, BigInteger.valueOf(-1), new BigInteger("255"), new BigInteger("-256"), new BigInteger("123456789012345678901234567890"), new BigInteger("-98765432109876543210"), BigInteger.TWO.pow(64), BigInteger.TWO.pow(63).negate(), BigInteger.TEN.pow(40), new BigInteger("7777777", 8)};
        for (BigInteger v : whole) for (String flag : flags) for (String width : widths) for (String c : new String[] {"d", "x", "X", "o"}) show("%" + flag + width + c, v);
        for (String c : new String[] {"%c", "%e", "%f", "%a", "%.2d", "%s", "%20s", "%-20s|", "%.3s", "%b", "%h", "%S"}) show(c, whole[5]);
        String[] numbers = {"0", "0.0", "0.00", "0E+3", "0E-9", "1", "-1", "1.5", "2.5", "-2.5", "0.5", "0.05", "0.005", "-0.005", "9.995", "99.95", "999.9", "999.5", "999999.5", "9999999", "0.0001", "0.00009999", "0.00012345", "0.000099995", "123456.789", "-1234567.891", "1E+20", "1.23E+20", "-1.25E+7", "1E-20", "1.23E-7", "123456789012345678901234567890.123456789", "100", "1000000", "1E+6", "1E+5", "12345678901234567890", "1E+100", "9.5E-100", "0.10", "10.0", "1.0E+3"};
        String[] places = {"", ".0", ".1", ".2", ".3", ".10"};
        for (String n : numbers) {
            BigDecimal v = new BigDecimal(n);
            for (String c : new String[] {"f", "e", "g", "E", "G"}) for (String p : places) show("%" + p + c, v);
            for (String flag : flags) for (String c : new String[] {"f", "e", "g"}) {
                show("%" + flag + "22.2" + c, v);
                show("%" + flag + "22.0" + c, v);
                show("%" + flag + "3" + c, v);
            }
        }
        for (String c : new String[] {"%d", "%x", "%a", "%c", "%s", "%10.3s", "%b", "%h", "%tY"}) show(c, new BigDecimal("12.50"));
        System.out.printf("%s %d %.1f%n", "end", BigInteger.TEN, BigDecimal.TEN);
        System.out.println(String.format("%,d %,.2f", BigInteger.TEN.pow(12), new BigDecimal("1234567.895")));
    }
}
