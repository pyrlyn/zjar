package com.example;

public final class Main {
    static final class Sequence implements CharSequence {
        final int length;

        Sequence(int length) {
            this.length = length;
        }

        public int length() {
            return length;
        }

        public char charAt(int index) {
            if (index == 2) throw new IllegalStateException("no third character");
            return 'c';
        }

        public CharSequence subSequence(int start, int end) {
            return this;
        }
    }

    static final String noText = null;

    static void attempt(int which, StringBuilder b, StringBuilder none, char[] chars, char[] noChars, CharSequence noSequence) {
        switch (which) {
            case 0: new StringBuilder(-1); break;
            case 1: new StringBuilder(noText); break;
            case 2: new StringBuilder(noSequence); break;
            case 3: new StringBuilder(new Sequence(-3)); break;
            case 4: new StringBuilder(new Sequence(5)); break;
            case 5: b.charAt(-1); break;
            case 6: b.charAt(5); break;
            case 7: b.setCharAt(5, 'x'); break;
            case 8: b.setCharAt(-1, 'x'); break;
            case 9: b.deleteCharAt(5); break;
            case 10: b.deleteCharAt(-2); break;
            case 11: b.setLength(-1); break;
            case 12: b.delete(-1, 2); break;
            case 13: b.delete(3, 2); break;
            case 14: b.delete(6, 9); break;
            case 15: b.replace(-1, 2, "x"); break;
            case 16: b.replace(6, 9, "x"); break;
            case 17: b.replace(3, 2, noText); break;
            case 18: b.replace(1, 2, noText); break;
            case 19: b.substring(-1); break;
            case 20: b.substring(6); break;
            case 21: b.substring(2, 1); break;
            case 22: b.substring(2, 6); break;
            case 23: b.subSequence(-1, 6); break;
            case 24: b.getChars(3, 2, chars, 0); break;
            case 25: b.getChars(0, 6, chars, 0); break;
            case 26: b.getChars(0, 3, chars, 1); break;
            case 27: b.getChars(0, 3, chars, -1); break;
            case 28: b.getChars(0, 3, noChars, 0); break;
            case 29: b.indexOf(noText); break;
            case 30: b.lastIndexOf(noText, 2); break;
            case 31: b.compareTo(none); break;
            case 32: b.append(noChars); break;
            case 33: b.append(noChars, 0, 1); break;
            case 34: b.append(chars, 2, 2); break;
            case 35: b.append(chars, -1, 1); break;
            case 36: b.append(chars, 1, -1); break;
            case 37: b.append(chars, 1, Integer.MAX_VALUE); break;
            case 38: b.append("text", 3, 5); break;
            case 39: b.append("text", 3, 2); break;
            case 40: b.append(noSequence, 0, 5); break;
            case 41: b.append(new Sequence(3)); break;
            case 42: b.append(new Sequence(3), 0, 4); break;
            case 43: b.append(new Sequence(-1)); break;
            case 44: b.appendCodePoint(-1); break;
            case 45: b.appendCodePoint(0x110000); break;
            case 46: b.insert(6, "x"); break;
            case 47: b.insert(-1, noText); break;
            case 48: b.insert(6, 1); break;
            case 49: b.insert(6, 'c'); break;
            case 50: b.insert(6, (Object) null); break;
            case 51: b.insert(6, noChars); break;
            case 52: b.insert(1, noChars); break;
            case 53: b.insert(6, noChars, 0, 1); break;
            case 54: b.insert(1, noChars, 0, 1); break;
            case 55: b.insert(1, chars, 2, 2); break;
            case 56: b.insert(1, chars, 1, -1); break;
            case 57: b.insert(6, noSequence); break;
            case 58: b.insert(1, noSequence, 3, 5); break;
            case 59: b.insert(1, new Sequence(2), 1, 3); break;
            case 60: b.insert(9, new Sequence(-4), 7, 7); break;
            case 61: b.insert(1, new StringBuilder("ab"), 1, 3); break;
            case 62: none.append('c'); break;
            case 63: none.length(); break;
            case 64: none.toString(); break;
            case 65: none.reverse(); break;
            case 66: none.setLength(3); break;
            case 67: ((Comparable) b).compareTo("text"); break;
            default: b.append(which); break;
        }
    }

    public static void main(String[] args) {
        for (int i = 0; i < 69; i++) {
            StringBuilder b = new StringBuilder("01234");
            char[] chars = {'a', 'b', 'c'};
            try {
                attempt(i, b, null, chars, null, null);
                System.out.println(i + " done");
            } catch (RuntimeException e) {
                System.out.println(i + " " + e);
            }
            // Nothing is changed.
            System.out.print(b);
            System.out.print(' ');
            System.out.print(b.capacity());
            System.out.print(' ');
            System.out.println(chars);
        }
    }
}
