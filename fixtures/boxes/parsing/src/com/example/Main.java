package com.example;

public final class Main {
    static final String[] TEXTS = {
        null, "", " ", "0", "-0", "+7", "12", "-12", " 12", "12 ", "+", "-", "--1", "+-1", "a", "z", "Z9", "0x10", "1_000", "1.5", "127", "128", "-128", "-129", "32767", "32768", "-32769",
        "2147483647", "2147483648", "-2147483648", "-2147483649", "9223372036854775807", "9223372036854775808", "-9223372036854775808", "-9223372036854775809", "99999999999999999999999",
        "000000000000000000000000000042", "\u0661\u0662", "\uFF11\uFF12", "\uD835\uDFCE", "1\u0000", "true", "TRUE", "tRuE", "truer", "false",
        "1e3", "1E-3", "1e+3", "1e", "1e+", ".5", "5.", ".", "1.2.3", "1.2x.3", "\t1.5\n", "1.5f", "1.5D", "1.5g", "1.5ff", "NaN", "-NaN", "nan", "Infinity", "-Infinity", "+Infinity", "Infinit", "inf",
        "1e400", "-1e400", "1e-400", "4.9e-324", "2.4e-324", "1.7976931348623157e308", "1.7976931348623159e308", "3.4028235e38", "3.4028236e38", "1.4e-45", "16777217", "9007199254740993", "0.1", "1e99999999999", "0e99999999999", "1e-99999999999",
        "1.00000017881393432617187499", "0x1.0000010000001p0", "0x1p3", "0x1.8p1", "0X.8P-2f", "0x1", "0x.p1", "0x1.p1", "-0x1p-1074", "0x1p-1075", "0x1.fffffffffffff8p1023", "0x1.0.p1", "0xgp1", "0x1p", "\u0661.5",
    };

    static void all(String s, int radix) {
        for (int i = 0; i < 12; i++) {
            try {
                Object value;
                switch (i) {
                    case 0: value = Integer.parseInt(s); break;
                    case 1: value = Integer.parseInt(s, radix); break;
                    case 2: value = Long.parseLong(s); break;
                    case 3: value = Long.valueOf(s, radix); break;
                    case 4: value = Short.parseShort(s); break;
                    case 5: value = Short.valueOf(s, radix); break;
                    case 6: value = Byte.valueOf(s); break;
                    case 7: value = Byte.parseByte(s, radix); break;
                    case 8: value = Double.parseDouble(s); break;
                    case 9: value = Float.valueOf(s); break;
                    case 10: value = Boolean.parseBoolean(s); break;
                    default: value = Boolean.valueOf(s) == Boolean.TRUE; break;
                }
                System.out.print(value + "; ");
            } catch (RuntimeException e) {
                System.out.print(e + "; ");
            }
        }
        System.out.println();
    }

    public static void main(String[] args) {
        int radix = 1;
        for (String text : TEXTS) {
            all(text, radix);
            radix = radix == 37 ? 1 : radix + 1;
        }
        System.out.println(Integer.valueOf("77", 8) + Integer.parseInt("-zz", 36) + Long.parseLong("1y2p0ij32e8e7", 36));
        System.out.println(Integer.valueOf("100") == Integer.valueOf(100));
    }
}
