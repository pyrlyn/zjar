package com.example;

public final class Main {
    // Logs how it is read.
    static final class Digits implements CharSequence {
        final int length;
        final StringBuffer log;

        Digits(int length, StringBuffer log) {
            this.length = length;
            this.log = log;
        }

        public int length() {
            log.append('L');
            return length;
        }

        public char charAt(int index) {
            log.append(index);
            return (char) ('0' + index % 10);
        }

        public CharSequence subSequence(int start, int end) {
            log.append("sub");
            return this;
        }

        public String toString() {
            log.append("text");
            return "digits";
        }
    }

    static final class Named {
        final String name;

        Named(String name) {
            this.name = name;
        }

        public String toString() {
            return name;
        }
    }

    static void show(StringBuffer b) {
        System.out.print(b.length());
        System.out.print('/');
        System.out.print(b.capacity());
        System.out.print(' ');
        System.out.println(b);
    }

    static void units(CharSequence s) {
        for (int i = 0; i < s.length(); i++) {
            System.out.print((int) s.charAt(i));
            System.out.print(' ');
        }
        System.out.println();
    }

    static void constructors() {
        show(new StringBuffer());
        show(new StringBuffer(0));
        show(new StringBuffer(5));
        show(new StringBuffer("text"));
        show(new StringBuffer(""));
        show(new StringBuffer((CharSequence) "sequence"));
        show(new StringBuffer(new StringBuffer("builder")));
        StringBuffer log = new StringBuffer();
        show(new StringBuffer(new Digits(12, log)));
        show(log);
    }

    static void append() {
        StringBuffer b = new StringBuffer(0);
        Object none = null;
        String noText = null;
        CharSequence noSequence = null;
        char[] chars = {'a', 'b', 'c', '\u00e9', '\u20ac'};
        show(b.append(true).append(false));
        show(b.append('x').append('\u20ac'));
        show(b.append(0).append(-17).append(Integer.MIN_VALUE));
        show(b.append(Long.MIN_VALUE).append(5L));
        show(b.append(1.5f).append(-0.0f).append(1e10f));
        show(b.append(0.1).append(1e-5).append(0.0 / 0.0));
        b.setLength(0);
        show(b.append(none).append(noText).append(noSequence));
        show(b.append(new Named("name")).append(new Named(null)));
        show(b.append((Object) "object"));
        show(b.append(chars).append(chars, 1, 3).append(chars, 5, 0));
        b.setLength(0);
        show(b.append("sequence", 2, 5).append(noSequence, 1, 3).append((CharSequence) "whole"));
        show(b.append(new StringBuffer("other")).append(new StringBuilder("another"), 1, 4).append(new StringBuilder("builder")).append((StringBuffer) null));
        show(b.append(b).append(b, 1, 3).append((Object) new StringBuffer("last")));
        b.setLength(0);
        show(b.appendCodePoint('q').appendCodePoint(0x1F600).appendCodePoint(0xFFFF).appendCodePoint(0xD800));
        units(b);
        StringBuffer log = new StringBuffer("-");
        show(b.append(new Digits(3, log)).append(new Digits(20, log), 8, 11));
        show(log);
    }

    static void insert() {
        StringBuffer b = new StringBuffer("0123");
        Object none = null;
        String noText = null;
        CharSequence noSequence = null;
        char[] chars = {'a', 'b', 'c', '\u20ac'};
        show(b.insert(0, "start"));
        show(b.insert(b.length(), "end"));
        show(b.insert(5, true).insert(6, 'c').insert(7, 12));
        show(b.insert(1, -1L).insert(2, 2.5f).insert(3, 1e100));
        b.setLength(4);
        show(b.insert(1, none).insert(2, noText).insert(3, noSequence).insert(0, noSequence, 1, 2));
        b.setLength(4);
        show(b.insert(2, chars).insert(3, chars, 1, 2).insert(0, chars, 4, 0));
        show(b.insert(4, new Named("name")));
        b.setLength(4);
        show(b.insert(1, (CharSequence) "sequence").insert(2, "sequence", 3, 5));
        show(b.insert(2, new StringBuilder("other")).insert(0, new StringBuffer("another"), 5, 7));
        StringBuffer log = new StringBuffer();
        show(b.insert(2, new Digits(5, log)).insert(1, new Digits(5, log), 2, 4));
        show(log);
    }

    static void insertItself(int at, int start, int end) {
        StringBuffer b = new StringBuffer("abcdefgh");
        show(b.insert(at, b, start, end));
    }

    static void change() {
        StringBuffer b = new StringBuffer("0123456789");
        show(b.delete(2, 4));
        show(b.delete(6, 100));
        show(b.delete(3, 3).delete(6, 6).delete(6, 9));
        show(b.deleteCharAt(0).deleteCharAt(4));
        show(b.replace(1, 2, "long text"));
        show(b.replace(0, 100, "short"));
        show(b.replace(2, 2, "").replace(5, 5, "er").replace(1, 3, "\u20ac"));
        b.setCharAt(0, 'S');
        b.setCharAt(1, '\u00e9');
        show(b);
        b.setLength(8);
        units(b);
        b.setLength(3);
        b.setLength(5);
        units(b);
        b.setLength(0);
        show(b);
        show(b.delete(0, 0).replace(0, 5, "again"));
    }

    static void reverse(String text) {
        units(new StringBuffer(text).reverse());
    }

    static void read() {
        StringBuffer b = new StringBuffer("one two one two");
        System.out.println(b.substring(4));
        System.out.println(b.substring(15).isEmpty());
        System.out.println(b.substring(4, 7));
        CharSequence part = b.subSequence(8, 11);
        System.out.println(part);
        System.out.println(part instanceof String);
        System.out.println(b.indexOf("two") + " " + b.indexOf("two", 5) + " " + b.indexOf("two", 13) + " " + b.indexOf("", 99) + " " + b.indexOf("one", -5));
        System.out.println(b.lastIndexOf("one") + " " + b.lastIndexOf("one", 7) + " " + b.lastIndexOf("one", -1) + " " + b.lastIndexOf("") + " " + b.lastIndexOf("two "));
        char[] chars = {'.', '.', '.', '.', '.'};
        b.getChars(4, 7, chars, 1);
        b.getChars(5, 5, chars, 5);
        System.out.println(chars);
        System.out.println(b.charAt(0));
        System.out.println(b.isEmpty() + " " + new StringBuffer(9).isEmpty());
        System.out.println(b.toString() == b.toString());
        System.out.println(new StringBuffer().toString() == "");
        System.out.println(b.toString().equals("one two one two"));
        System.out.println(b.equals(b) + " " + b.equals(new StringBuffer("one two one two")));
        // What is behind it has room for more than its text.
        StringBuffer longer = new StringBuffer("one two");
        System.out.println(longer.indexOf("\0") + " " + longer.lastIndexOf("\0"));
        longer.setLength(3);
        System.out.println(longer.indexOf("two") + " " + longer.lastIndexOf(" two"));
        System.out.println("" + longer + '!');
    }

    // Those that are not methods of the buffer.
    static void users(StringBuffer b) {
        String copy = new String(b);
        System.out.println(copy + ' ' + copy.contentEquals(b) + ' ' + copy.contentEquals(b.append('.')) + ' ' + new StringBuilder("in ").append(b).append((StringBuffer) null).insert(1, b));
        System.out.println(copy.contentEquals(new Digits(copy.length(), new StringBuffer())) + " " + "".contentEquals("") + ' ' + "01\u0416".contentEquals("01\u0416") + ' ' + "01x".contentEquals("01y"));
        StringBuffer log = new StringBuffer();
        System.out.println("012".contentEquals(new Digits(3, log)) + " " + "0x2".contentEquals(new Digits(3, log)) + ' ' + "01".contentEquals(new Digits(3, log)) + ' ' + log);
        Object object = b;
        System.out.println(object.getClass() + " " + (object instanceof CharSequence) + ' ' + (object instanceof Comparable) + ' ' + (object instanceof java.io.Serializable) + ' ' + StringBuffer.class.getSuperclass().getName());
        try {
            copy.contentEquals((StringBuffer) null);
        } catch (NullPointerException e) {
            System.out.println(e.getMessage());
        }
        try {
            copy.contentEquals((CharSequence) null);
        } catch (NullPointerException e) {
            System.out.println(e.getMessage());
        }
        try {
            System.out.println(new String((StringBuffer) null));
        } catch (NullPointerException e) {
            System.out.println(e.getMessage());
        }
    }

    static void compare(String a, String b) {
        StringBuffer x = new StringBuffer(a);
        Comparable<StringBuffer> y = x;
        System.out.println(x.compareTo(new StringBuffer(b)) + " " + y.compareTo(x));
    }

    static void capacity() {
        StringBuffer b = new StringBuffer();
        for (int i = 0; i < 80; i++) {
            int before = b.capacity();
            b.append((char) ('a' + i % 26));
            if (b.capacity() != before) show(b);
        }
        b.trimToSize();
        show(b);
        b.trimToSize();
        b.ensureCapacity(-5);
        b.ensureCapacity(80);
        show(b);
        b.ensureCapacity(81);
        show(b);
        b.ensureCapacity(1000);
        show(b);
        b.setLength(1);
        b.trimToSize();
        b.ensureCapacity(4);
        show(b);
        b.setLength(0);
        b.trimToSize();
        show(b);
        show(b.append(""));
        show(b.append('c'));
        StringBuffer jump = new StringBuffer(3);
        show(jump.append("a longer text"));
        jump.setLength(20);
        System.out.println(jump.capacity());
        jump.setLength(100);
        System.out.println(jump.capacity());
    }

    static StringBuffer result(StringBuffer b) {
        return b.append('.');
    }

    public static void main(String[] args) {
        constructors();
        append();
        insert();
        insertItself(0, 0, 8);
        insertItself(8, 2, 5);
        insertItself(4, 2, 7);
        insertItself(4, 5, 8);
        change();
        reverse("");
        reverse("a");
        reverse("abc");
        reverse("a\uD83D\uDE00b");
        reverse("\uDE00\uD83D");
        reverse("\uD83D\uDE00\uDE00\uD83D\uD83D\uDE00");
        read();
        users(new StringBuffer("012"));
        compare("abc", "abd");
        compare("ab", "abc");
        compare("\u20ac", "a");
        compare("", "");
        capacity();
        // A result that nothing uses, and one that is the only reference.
        StringBuffer b = new StringBuffer("used");
        result(b);
        result(result(b)).append(1);
        System.out.println(result(new StringBuffer("new")).append(b).toString());
        long sum = 0;
        for (int i = 0; i < 1000; i++) sum += new StringBuffer().append(i).append(',').append(-i).length();
        System.out.println(sum);
    }
}
