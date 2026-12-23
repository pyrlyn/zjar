package com.example;

public final class Main {
    static final String noText = null;
    static final char[] noChars = null;
    static final int[] noCharacters = null;
    static final StringBuilder noBuilder = null;
    static String field;

    static String make(int which, char[] chars, int[] characters, StringBuilder builder) {
        switch (which) {
            case 0: return new String();
            case 1: return new String("text");
            case 2: return new String("");
            case 3: return new String(chars);
            case 4: return new String(new char[0]);
            case 5: return new String(chars, 1, 2);
            case 6: return new String(chars, 4, 0);
            case 7: return new String(characters, 0, 4);
            case 8: return new String(characters, 1, 2);
            case 9: return new String(characters, 5, 0);
            case 10: return new String(builder);
            case 11: return new String(new StringBuilder());
            case 12: return new String(noText);
            case 13: return new String(noChars);
            case 14: return new String(noChars, 0, 1);
            case 15: return new String(chars, 3, 2);
            case 16: return new String(chars, -1, 2);
            case 17: return new String(chars, 1, -1);
            case 18: return new String(chars, 1, Integer.MAX_VALUE);
            case 19: return new String(noCharacters, 0, 1);
            case 20: return new String(characters, 2, 4);
            case 21: return new String(characters, 0, 5);
            case 22: return new String(new int[] {-1}, 0, 1);
            default: return new String(noBuilder);
        }
    }

    static void units(String s) {
        for (int i = 0; i < s.length(); i++) {
            System.out.print((int) s.charAt(i));
            System.out.print(' ');
        }
        System.out.println(s == "");
    }

    static int count;

    static String next() {
        count++;
        if (count == 3) throw new IllegalStateException("third");
        return "n" + count;
    }

    public static void main(String[] args) {
        char[] chars = {'a', '\u20ac', '\uD83D', '\uDE00'};
        int[] characters = {'q', 0x1F600, 0xFFFF, 0xD800, 0x110000};
        StringBuilder builder = new StringBuilder("built");
        for (int i = 0; i < 24; i++) {
            System.out.print(i + " ");
            try {
                units(make(i, chars, characters, builder));
            } catch (RuntimeException e) {
                System.out.println(e);
            }
        }
        // The text is a copy.
        String copied = new String(chars, 0, 2);
        chars[0] = 'z';
        String built = new String(builder);
        builder.append("more");
        System.out.println(copied + " " + built);

        String text = "text";
        String same = new String(text);
        System.out.println((same == text) + " " + same.equals(text) + " " + (same.hashCode() == text.hashCode()));
        System.out.println(new String(text) == new String(text));

        // Nothing uses it, or more than one variable.
        new String(text);
        String a, b;
        a = b = field = new String("shared");
        System.out.println((a == b) + " " + (a == field) + " " + a);
        field = null;

        // The arguments run between `new` and the constructor.
        System.out.println(new String(args.length == 0 ? "none" : "some"));
        System.out.println(new String(new String(next()) + new String(next())));
        try {
            System.out.println(new String(next()));
        } catch (IllegalStateException e) {
            System.out.println(e.getMessage() + " " + a);
        }
        for (int i = 0; i < 3; i++) {
            try {
                text = new String(i == 1 ? noText : text + i);
            } catch (NullPointerException e) {
                System.out.println("null at " + i);
            } finally {
                System.out.println(text);
            }
        }
        System.out.println(new String("trimmed ").trim().length());
    }
}
