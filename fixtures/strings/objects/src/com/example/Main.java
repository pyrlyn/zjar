package com.example;

/** The text of an object, `null` and arrays of characters: `println`, `print`, `valueOf` and `+`. */
public final class Main {
    static final class Name {
        final String name;

        Name(String name) {
            this.name = name;
        }

        @Override
        public String toString() {
            if (name != null && name.isEmpty()) throw new IllegalStateException("empty");
            return name;
        }
    }

    static void show(Object object) {
        try {
            System.out.println(object);
        } catch (RuntimeException e) {
            System.out.println("println: " + e);
        }
        try {
            System.out.print(object);
            System.out.println();
        } catch (RuntimeException e) {
            System.out.println("print: " + e);
        }
        try {
            System.out.println("<" + object + ">");
        } catch (RuntimeException e) {
            System.out.println("+: " + e);
        }
        try {
            String text = String.valueOf(object);
            System.out.println(text == null ? "no text" : text + text.length());
        } catch (RuntimeException e) {
            System.out.println("valueOf: " + e);
        }
    }

    static void show(char[] chars) {
        try {
            System.out.println(chars);
        } catch (NullPointerException e) {
            System.out.println(e.getMessage());
        }
        try {
            System.out.print(chars);
            System.out.println();
        } catch (NullPointerException e) {
            System.out.println(e.getMessage());
        }
        try {
            String text = String.valueOf(chars);
            if (chars.length != 0) chars[0] = '!';
            System.out.println(text + text.length());
        } catch (NullPointerException e) {
            System.out.println(e.getMessage());
        }
    }

    public static void main(String[] args) {
        show(new Name("a name"));
        show(new Name(null));
        show(new Name(""));
        show((Object) null);
        show("a string");
        show(new ArithmeticException());
        show(new Exception("outer", new Error("inner")));
        show(new char[] {'a', '\u00e9', '\u20ac', '\ud83d', '\ude00'});
        show(new char[0]);
        show((char[]) null);
        // Half a character waits for the other one.
        System.out.print(new char[] {'\ud83d'});
        System.out.println(new char[] {'\ude00'});
        System.err.println(new Name("error"));
        System.err.print(new Name("error\n"));

        Name[] names = {new Name("x"), null, new Name("y"), new Name(null)};
        String all = "";
        for (Name name : names) all += name;
        System.out.println(all);
        System.out.println(names[0] + "" + names[2] + 1 + 'c' + 2.0 + true + null);
        Name name = null;
        System.out.println(name + "!");
    }
}
