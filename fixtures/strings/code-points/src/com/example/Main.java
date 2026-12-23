package com.example;

public class Main {
    // Half pairs, whole pairs and units that are in no pair.
    static final String[] TEXTS = {
        "", "a", "\ud83d", "\ude00", "\ud83d\ude00", "\ude00\ud83d", "a\ud83d\ude00b", "\ud83d\ud83d\ude00\ude00", "\u00ffab\u0100",
        "\ud83d\ude00\ud83d\ude01\ud83d\ude02", "x\udbff\udfff\ud800\udc00y",
    };
    static final int[] NUMBERS = {
        0, 'a', 0xff, 0x100, 0xd7ff, 0xd800, 0xdbff, 0xdc00, 0xdfff, 0xe000, 0xffff, 0x10000, 0x103ff, 0x10400, 0x1f600, 0x10ffff,
        0x110000, -1, Integer.MIN_VALUE, Integer.MAX_VALUE,
    };

    /** Counts what the methods of Character ask of it. */
    static final class Units implements CharSequence {
        final String text;
        int asked;

        Units(String text) {
            this.text = text;
        }

        public int length() {
            return text.length();
        }

        public char charAt(int index) {
            asked++;
            return text.charAt(index);
        }

        public CharSequence subSequence(int from, int to) {
            return text.substring(from, to);
        }
    }

    static StringBuilder line = new StringBuilder();

    static void add(int value) {
        line.append(' ').append(value);
    }

    static void add(RuntimeException e) {
        line.append(' ').append(e.toString());
    }

    static void end(String name) {
        System.out.println(name + line);
        line.setLength(0);
    }

    static void at(String text, int i) {
        StringBuilder builder = new StringBuilder(40).append(text);
        char[] units = text.toCharArray();
        Units own = new Units(text);
        for (int way = 0; way < 10; way++) {
            try {
                switch (way) {
                    case 0: add(text.codePointAt(i)); break;
                    case 1: add(builder.codePointAt(i)); break;
                    case 2: add(Character.codePointAt(units, i)); break;
                    case 3: add(Character.codePointAt(text, i)); break;
                    case 4: add(Character.codePointAt(own, i)); break;
                    case 5: add(text.codePointBefore(i)); break;
                    case 6: add(builder.codePointBefore(i)); break;
                    case 7: add(Character.codePointBefore(units, i)); break;
                    case 8: add(Character.codePointBefore(builder, i)); break;
                    default: add(Character.codePointBefore(own, i)); break;
                }
            } catch (RuntimeException e) {
                add(e);
            }
        }
        add(own.asked);
        end("at " + i);
    }

    static void range(String text, int i, int j) {
        StringBuilder builder = new StringBuilder(40).append(text);
        char[] units = text.toCharArray();
        for (int way = 0; way < 12; way++) {
            try {
                switch (way) {
                    case 0: add(text.codePointCount(i, j)); break;
                    case 1: add(builder.codePointCount(i, j)); break;
                    case 2: add(Character.codePointCount(units, i, j)); break;
                    case 3: add(Character.codePointCount(text, i, j)); break;
                    case 4: add(Character.codePointCount(new Units(text), i, j)); break;
                    case 5: add(text.offsetByCodePoints(i, j)); break;
                    case 6: add(builder.offsetByCodePoints(i, j)); break;
                    case 7: add(Character.offsetByCodePoints(units, 0, units.length, i, j)); break;
                    case 8: add(Character.offsetByCodePoints(builder, i, j)); break;
                    case 9: add(Character.offsetByCodePoints(new Units(text), i, j)); break;
                    case 10: add(Character.codePointAt(units, i, j)); break;
                    default: add(Character.codePointBefore(units, i, j)); break;
                }
            } catch (RuntimeException e) {
                String text2 = e.toString();
                line.append(' ').append(text2.equals("java.lang.IndexOutOfBoundsException") ? "-" : text2);
            }
        }
        end("range " + i + " " + j);
    }

    static void parts(char[] units) {
        int right = 0;
        for (int start = -1; start <= units.length + 1; start++) {
            for (int count = -1; count <= units.length + 1; count++) {
                for (int index = start - 1; index <= start + count + 1; index++) {
                    for (int by = -4; by <= 4; by++) {
                        try {
                            add(Character.offsetByCodePoints(units, start, count, index, by));
                            right++;
                        } catch (IndexOutOfBoundsException e) {
                            line.append('.');
                        }
                    }
                }
            }
        }
        end("parts " + right);
    }

    static void numbers() {
        for (int number : NUMBERS) {
            line.append(' ').append(Character.isValidCodePoint(number)).append(' ').append(Character.isBmpCodePoint(number));
            line.append(' ').append(Character.isSupplementaryCodePoint(number));
            add(Character.charCount(number));
            add(Character.highSurrogate(number));
            add(Character.lowSurrogate(number));
            char unit = (char) number;
            line.append(' ').append(Character.isSurrogate(unit)).append(Character.isHighSurrogate(unit)).append(Character.isLowSurrogate(unit));
            for (int other : NUMBERS) {
                add(Character.toCodePoint(unit, (char) other));
                line.append(Character.isSurrogatePair(unit, (char) other) ? "+" : "");
            }
            try {
                String text = Character.toString(number);
                char[] units = Character.toChars(number);
                add(text.length());
                add(units.length);
                line.append(' ').append(text.equals(new String(units))).append(' ').append(text.codePointAt(0) == number);
                line.append(' ').append(new StringBuilder("<").appendCodePoint(number).append('>').codePointAt(1) == number);
            } catch (IllegalArgumentException e) {
                add(e);
            }
            try {
                Character.toChars(number);
            } catch (IllegalArgumentException e) {
                add(e);
            }
            end("number " + number);
            for (int place = -2; place <= 3; place++) {
                char[] units = {'1', '2', '3'};
                try {
                    add(Character.toChars(number, units, place));
                } catch (RuntimeException e) {
                    add(e);
                }
                for (char c : units) add(c);
            }
            end("store");
        }
    }

    static void nothing(int way) {
        char[] a = null;
        CharSequence seq = null;
        try {
            switch (way) {
                case 0: Character.codePointAt(a, 0); break;
                case 1: Character.codePointAt(a, 0, 1); break;
                case 2: Character.codePointAt(a, 1, 1); break;
                case 3: Character.codePointAt(a, -2, -1); break;
                case 4: Character.codePointBefore(a, 1); break;
                case 5: Character.codePointBefore(a, 1, 0); break;
                case 6: Character.codePointBefore(a, 0, 0); break;
                case 7: Character.codePointBefore(a, 0, -1); break;
                case 8: Character.codePointCount(a, -1, -1); break;
                case 9: Character.offsetByCodePoints(a, -1, -1, 0, 0); break;
                case 10: Character.toChars('a', a, 0); break;
                case 11: Character.toChars(0x10000, a, 0); break;
                case 12: Character.toChars(-1, a, 0); break;
                case 13: Character.codePointAt(seq, 0); break;
                case 14: Character.codePointBefore(seq, 0); break;
                case 15: Character.codePointCount(seq, 1, 0); break;
                default: Character.offsetByCodePoints(seq, -1, 0); break;
            }
        } catch (RuntimeException e) {
            add(e);
        }
        end("nothing " + way);
    }

    public static void main(String[] args) {
        for (String text : TEXTS) {
            for (int i = -1; i <= text.length() + 1; i++) {
                at(text, i);
                for (int j = -3; j <= text.length() + 1; j++) range(text, i, j);
            }
        }
        range("abc", 1, Integer.MAX_VALUE);
        range("abc", Integer.MAX_VALUE, Integer.MAX_VALUE);
        range("abc", 1, Integer.MIN_VALUE);
        parts("a\ud83d\ude00\ud83d".toCharArray());
        numbers();
        for (int way = 0; way < 17; way++) nothing(way);

        // The end of a builder is not the end of its room.
        StringBuilder builder = new StringBuilder("a\ud83d\ude00");
        builder.setLength(2);
        System.out.println(builder.codePointAt(1) + " " + builder.codePointCount(0, 2) + " " + builder.offsetByCodePoints(0, 2));
        String loop = "z\ud83d\ude00\u00e9";
        for (int i = 0; i < loop.length(); i += Character.charCount(loop.codePointAt(i))) System.out.println(Character.toString(loop.codePointAt(i)));
    }
}
