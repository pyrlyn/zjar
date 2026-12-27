package com.example;

/** Objects from calls that Gen writes. */
public final class Main {
    private Main() {
    }

    static Integer twice(Integer value) {
        return value == null ? null : value * 2;
    }

    static void show(String name, Wide wide, Object value) {
        try {
            System.out.println(name + " " + value + ": " + wide.run(value));
        } catch (RuntimeException e) {
            System.out.println(name + " " + value + ": " + e);
        }
    }

    public static void main(String[] args) {
        Wide[] all = {Cases.plain(), Cases.bridged(), Cases.marked(), Cases.text(), Cases.bound(Cases.plain()), Cases.lower(Cases.bridged()), Cases.own(new Cases()), Cases.created()};
        String[] names = {"plain", "bridged", "marked", "text", "bound", "lower", "own", "created"};
        for (int i = 0; i < all.length; i++) {
            show(names[i], all[i], 21);
            show(names[i], all[i], "text");
            show(names[i], all[i], null);
            System.out.println(all[i] instanceof Marker);
        }
        show("text", Cases.text(), new Marker() {
            @Override
            public String toString() {
                return "a marker";
            }
        });
        System.out.println(Cases.bridged().run((Integer) 4) + " " + Cases.unbridged().run(5));
        Number number = ((Numbers) Cases.bridged()).run((Integer) 6);
        System.out.println(number);
        show("nothing", Cases.bound(null), "text");
        show("nobody", Cases.own(null), 1);
    }
}

interface Wide {
    Object run(Object value);
}

interface Numbers {
    Number run(Integer value);
}

interface Narrow extends Wide, Numbers {
    Integer run(Integer value);
}

interface Alone {
    Integer run(Integer value);
}

interface Marker {
}
