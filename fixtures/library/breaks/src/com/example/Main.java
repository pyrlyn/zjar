package com.example;

import java.text.BreakIterator;
import java.text.CharacterIterator;
import java.text.StringCharacterIterator;
import java.util.Arrays;
import java.util.Locale;
import java.util.Random;
import java.util.function.Supplier;

/** Where characters, words, lines and sentences end. */
public class Main {
    private static final String[] NAMES = {"characters", "words", "lines", "sentences"};
    private static final int[] SOME = {
        'a', 'b', 'A', '1', '2', ' ', ' ', '.', '.', ',', '-', '\'', '"', '(', ')', '!', '?', '$', '%', '\n', '\r', '\t', 0xA0, 0xAD, 0x301, 0x600, 0x903, 0x928, 0x94D,
        0x964, 0xE01, 0x1100, 0x1161, 0x11A8, 0x2018, 0x2029, 0x3002, 0x3005, 0x3042, 0x3099, 0x309B, 0x30AB, 0x4E00, 0xAC00, 0xD83D, 0xDE00, 0xFFFF, 0x10400, 0x1F600, 0x20000,
        0xE0101
    };

    private static BreakIterator iterator(int kind, Locale locale) {
        return switch (kind) {
            case 0 -> BreakIterator.getCharacterInstance(locale);
            case 1 -> BreakIterator.getWordInstance(locale);
            case 2 -> BreakIterator.getLineInstance(locale);
            default -> BreakIterator.getSentenceInstance(locale);
        };
    }

    private static String attempt(Supplier<Object> action) {
        try {
            return String.valueOf(action.get());
        } catch (NullPointerException e) {
            return "NullPointerException";
        } catch (RuntimeException e) {
            return e.toString();
        }
    }

    private static void show(String text) {
        System.out.println(text.replace("\n", "\\n"));
        for (int kind = 0; kind < 4; kind++) {
            BreakIterator breaks = iterator(kind, Locale.ROOT);
            breaks.setText(text);
            StringBuilder parts = new StringBuilder();
            int from = breaks.first();
            for (int to = breaks.next(); to != BreakIterator.DONE; to = breaks.next()) {
                parts.append('[').append(text, from, to).append(']');
                from = to;
            }
            System.out.println("  " + NAMES[kind] + ' ' + parts.toString().replace("\n", "\\n"));
        }
    }

    private static void calls() {
        for (int kind = 0; kind < 4; kind++) {
            BreakIterator breaks = iterator(kind, Locale.JAPAN);
            System.out.println(NAMES[kind] + ' ' + breaks + ' ' + breaks.hashCode() + ' ' + breaks.first() + ' ' + breaks.last() + ' ' + breaks.next() + ' ' + breaks.previous()
                + ' ' + breaks.following(0) + ' ' + breaks.preceding(0) + ' ' + breaks.isBoundary(0) + ' ' + attempt(() -> breaks.isBoundary(1)));
        }
        BreakIterator words = BreakIterator.getWordInstance();
        StringCharacterIterator part = new StringCharacterIterator("ab cd ef gh", 3, 9, 5);
        words.setText(part);
        System.out.println(words.current() + " " + (words.getText() == part) + ' ' + words.first() + ' ' + words.last() + ' ' + part.getIndex());
        for (int i = 2; i <= 10; i++) {
            int at = i;
            System.out.println(at + ": " + attempt(() -> words.following(at)) + ' ' + words.current() + ' ' + attempt(() -> words.preceding(at)) + ' ' + words.current()
                + ' ' + attempt(() -> words.isBoundary(at)) + ' ' + words.current());
        }
        words.first();
        System.out.println(words.next(3) + " " + words.next(-2) + ' ' + words.next(0) + ' ' + words.next(100) + ' ' + words.current() + ' ' + words.next(-100) + ' ' + words.current());
        words.last();
        System.out.println(words.next() + " " + words.current() + ' ' + words.first() + ' ' + words.previous() + ' ' + words.current());

        BreakIterator other = (BreakIterator) words.clone();
        System.out.println(other.equals(words) + " " + (other.getText() == words.getText()) + ' ' + other.next() + ' ' + other.equals(words) + ' ' + words.current());
        words.setText("same");
        other.setText("same");
        System.out.println(words.equals(other) + " " + words.equals(null) + ' ' + words.equals(BreakIterator.getLineInstance()));
        System.out.println(attempt(() -> {
            words.setText((String) null);
            return "";
        }) + ' ' + attempt(() -> {
            words.setText((CharacterIterator) null);
            return "";
        }) + ' ' + attempt(() -> BreakIterator.getWordInstance(null)));
        // The iterator has no place of its own.
        StringCharacterIterator moved = new StringCharacterIterator("ab cd ef");
        words.setText(moved);
        moved.setIndex(4);
        System.out.println(words.current() + " " + words.next() + ' ' + words.previous());

        String[] locales = Arrays.stream(BreakIterator.getAvailableLocales()).map(Locale::toString).sorted().toArray(String[]::new);
        System.out.println(locales.length + " " + String.join(" ", locales));
        System.out.println(BreakIterator.getCharacterInstance(new Locale("th")) + " " + BreakIterator.getSentenceInstance(new Locale("th")));
    }

    /** Breaks at each second place, and remembers what is called. */
    private static final class Pairs extends BreakIterator {
        private final StringBuilder calls = new StringBuilder();
        private CharacterIterator text = new StringCharacterIterator("abcdefgh");
        private int at;

        private int call(String name, int to) {
            calls.append(name).append(' ');
            if (to < 0 || to > 8) return DONE;
            at = to;
            return to;
        }

        @Override
        public int first() {
            return call("first", 0);
        }

        @Override
        public int last() {
            return call("last", 8);
        }

        @Override
        public int next(int n) {
            return call("next(n)", at + 2 * n);
        }

        @Override
        public int next() {
            return call("next", at + 2);
        }

        @Override
        public int previous() {
            return call("previous", at - 2);
        }

        @Override
        public int following(int offset) {
            return call("following", (offset / 2 + 1) * 2);
        }

        @Override
        public int current() {
            return at;
        }

        @Override
        public CharacterIterator getText() {
            return text;
        }

        @Override
        public void setText(CharacterIterator newText) {
            calls.append(newText.getClass().getSimpleName()).append(newText.getEndIndex()).append(' ');
            text = newText;
        }

        String calls() {
            String all = calls.toString();
            calls.setLength(0);
            return all;
        }
    }

    private static void own() {
        Pairs own = new Pairs();
        for (int i = 0; i <= 9; i++) {
            int at = i;
            System.out.println(at + ": " + own.preceding(at) + ' ' + own.calls() + attempt(() -> own.isBoundary(at)) + ' ' + own.calls());
        }
        own.setText("xyz");
        Pairs other = (Pairs) own.clone();
        System.out.println(own.calls() + (other != own) + other.equals(own) + (other.getText() == own.getText()));
    }

    private static boolean isWithin(String text, int at) {
        return at > 0 && at < text.length() && Character.isSurrogatePair(text.charAt(at - 1), text.charAt(at));
    }

    /** Going back and jumping, also where Java finds other sentences than when it goes on. */
    private static void random() {
        Random random = new Random(5);
        for (int kind = 0; kind < 4; kind++) {
            BreakIterator breaks = iterator(kind, Locale.ROOT);
            long all = 0;
            for (int i = 0; i < 1500; i++) {
                StringBuilder made = new StringBuilder();
                int[] few = random.ints(1 + random.nextInt(6), 0, SOME.length).toArray();
                for (int n = random.nextInt(i % 50 == 0 ? 200 : 14); n >= 0; n--) made.appendCodePoint(SOME[few[random.nextInt(few.length)]]);
                String text = made.toString();
                breaks.setText(text);
                int found;
                do {
                    found = breaks.next();
                    all = all * 31 + found;
                } while (found != BreakIterator.DONE);
                for (int n = 0; n < 12; n++) {
                    int at = random.nextInt(text.length() + 1);
                    boolean isOpen = !isWithin(text, at) && !isWithin(text, at - 1);
                    all = all * 31 + switch (random.nextInt(8)) {
                        case 0 -> breaks.first();
                        case 1 -> breaks.last();
                        case 2 -> breaks.next();
                        case 3, 4 -> breaks.previous();
                        case 5 -> breaks.preceding(at);
                        case 6 -> isOpen ? breaks.following(at) : 0;
                        default -> isOpen && breaks.isBoundary(at) ? 1 : 0;
                    };
                    all = all * 31 + breaks.current();
                }
            }
            System.out.println(NAMES[kind] + ' ' + all);
        }
    }

    /** Each character of the first planes between others. */
    private static void characters() {
        String[][] around = {{"a", "b"}, {"a.", "a"}, {"1", "2"}, {" ", " "}, {"\u3042", "\u30AB"}, {"\u0928", "\u0928"}};
        for (int kind = 0; kind < 4; kind++) {
            BreakIterator breaks = iterator(kind, Locale.ROOT);
            long all = 0;
            for (int c = 0; c < 0x20000; c += c < 0x3100 ? 1 : 23) {
                String[] each = around[c % around.length];
                breaks.setText(each[0] + Character.toString(c) + each[1]);
                for (int at = breaks.next(); at != BreakIterator.DONE; at = breaks.next()) all = all * 31 + at;
                all = all * 31 + breaks.previous();
            }
            System.out.println(NAMES[kind] + ' ' + all);
        }
    }

    public static void main(String[] args) {
        show("Hello, world! It costs $1,234.50 (or 7%) today.  \"Isn't it?\" he said.\nMr. Smith didn't answer...");
        show("na\u00EFve cafe\u0301 \uD83D\uDE00\uD83D\uDE00 well-known a.b@example.com");
        show("\u65E5\u672C\u8A9E\u306E\u6587\u3067\u3059\u3002\u30AB\u30BF\u30AB\u30CA\u3082\u3042\u308B\u3002");
        show("\u0928\u092E\u0938\u094D\u0924\u0947 \u0926\u0941\u0928\u093F\u092F\u093E\u0964 \uD55C\uAD6D\uC5B4 \u1112\u1161\u11AB");
        show("");
        calls();
        own();
        random();
        characters();
    }
}
