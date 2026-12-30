package com.example;

interface Named {
    String name();
}

class Base {
    String text;

    Base(String text) {
        this.text = text;
    }
}

class Left implements Named {
    @Override
    public String name() {
        return "left";
    }

    @Override
    public String toString() {
        return "a left one";
    }
}

class Right extends Base implements Named {
    Right() {
        super("of right");
    }

    @Override
    public String name() {
        return "right";
    }
}

class Other extends Base implements Named {
    Other() {
        super("of other");
    }

    @Override
    public String name() {
        return "other";
    }
}

/** Java 5: paths meet with classes that have only `Object` in common. */
public class Main {
    public static void main(String[] args) {
        System.out.println(Meet.one(true) + " " + Meet.one(false));
        System.out.println(Meet.three(true, false) + " " + Meet.three(false, true) + " " + Meet.three(false, false));
        System.out.println(Meet.loop(1) + " " + Meet.loop(3));
        String[] texts = {"b", "a"};
        Integer[] numbers = {7, 5, 3};
        System.out.println(Meet.arrays(true, texts, numbers) + " " + Meet.arrays(false, texts, numbers) + " " + texts[0] + numbers[0]);
        System.out.println(((long[]) Meet.object(1)).length + " " + Meet.object(2) + " " + Meet.object(3));
        Object[] some = {"some", null};
        for (int i = 0; i < 3; i++) System.out.println(Meet.caught(some, i));
        System.out.println(Meet.caught(null, 0));
        System.out.println(new Meet(true).text + " " + new Meet(false).text);
    }
}
