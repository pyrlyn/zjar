package com.example;

import java.util.Collections;
import java.util.Comparator;
import java.util.Objects;
import java.util.function.ToIntFunction;

/** `Comparator` and the comparators that the library makes. */
public final class Main {
    record Person(String name, int age, long id, double score, String city) {
    }

    /** Its `reversed` is its own. */
    static final class Special implements Comparator<String> {
        @Override
        public int compare(String a, String b) {
            return a.length() - b.length();
        }

        @Override
        public Comparator<String> reversed() {
            System.out.println("own reversed");
            return this;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Special;
        }

        @Override
        public int hashCode() {
            return 77;
        }
    }

    private Main() {
    }

    static <T> void sort(T[] values, Comparator<? super T> comparator) {
        for (int i = 1; i < values.length; i++) {
            T value = values[i];
            int j = i;
            while (j > 0 && comparator.compare(values[j - 1], value) > 0) {
                values[j] = values[j - 1];
                j--;
            }
            values[j] = value;
        }
    }

    static void show(String name, Comparator<Person> comparator) {
        Person[] people = {
            new Person("Dan", 30, 5L, 1.5, "Oslo"),
            new Person("Amy", 25, 1L << 40, 2.5, null),
            new Person("Bob", 30, 3L, -0.0, "Rome"),
            new Person("Cat", 25, 4L, 0.0, null),
            new Person("Eve", 41, -2L, Double.NaN, "Bern"),
        };
        sort(people, comparator);
        StringBuilder text = new StringBuilder(name).append(':');
        for (Person person : people) {
            text.append(' ').append(person.name());
        }
        System.out.println(text);
    }

    static void attempt(String name, Runnable runnable) {
        try {
            runnable.run();
            System.out.println(name + " returned");
        } catch (RuntimeException e) {
            System.out.println(name + ": " + e);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void main(String[] args) {
        show("name", Comparator.comparing(Person::name));
        show("name reversed", Comparator.comparing(Person::name).reversed());
        show("name reverse order", Comparator.comparing(Person::name, Comparator.reverseOrder()));
        show("age", Comparator.comparingInt(Person::age));
        show("age, name", Comparator.comparingInt(Person::age).thenComparing(Person::name));
        show("age, name down", Comparator.comparingInt(Person::age).thenComparing(Person::name, Collections.reverseOrder()));
        show("id", Comparator.comparingLong(Person::id));
        show("score", Comparator.comparingDouble(Person::score));
        show("age, id", Comparator.comparingInt(Person::age).thenComparingLong(Person::id));
        show("age, score", Comparator.comparingInt(Person::age).thenComparingDouble(Person::score));
        show("score, age", Comparator.comparingDouble((Person person) -> person.age() / 10).thenComparingInt(Person::age));
        show("then other", Comparator.comparingInt(Person::age).reversed().thenComparing(Comparator.comparingLong(Person::id)));
        show("city, nulls first", Comparator.comparing(Person::city, Comparator.nullsFirst(Comparator.naturalOrder())));
        show("city, nulls last", Comparator.comparing(Person::city, Comparator.nullsLast(Comparator.reverseOrder())));
        show("city, nulls first, name", Comparator.comparing(Person::city, Comparator.<String>nullsFirst(null)).thenComparing(Person::name));

        Comparator<String> natural = Comparator.naturalOrder();
        Comparator<String> reverse = Comparator.reverseOrder();
        System.out.println(natural.compare("a", "b") + " " + reverse.compare("a", "b") + " " + natural);
        System.out.println((natural.reversed() == reverse) + " " + (reverse.reversed() == natural) + " " + (Collections.reverseOrder(natural) == reverse)
            + " " + (Collections.reverseOrder(reverse) == natural) + " " + (Collections.<String>reverseOrder(null) == reverse));
        Comparator<String> special = new Special();
        Comparator<String> turned = Collections.reverseOrder(special);
        System.out.println(turned.compare("a", "bb") + " " + turned.equals(Collections.reverseOrder(new Special())) + " " + turned.equals(special) + " " + turned.equals(turned) + " " + turned.hashCode());
        System.out.println(turned.reversed() == special);
        System.out.println(Collections.reverseOrder(turned) == special);
        System.out.println(special.reversed() == special);

        String[] words = {"pear", null, "fig", "banana", null, "kiwi"};
        Comparator<String> first = Comparator.nullsFirst(Comparator.comparing(String::length));
        for (Comparator<String> comparator : new Comparator[] {first, first.reversed(), Comparator.nullsLast(special), first.thenComparing(natural), Comparator.<String>nullsLast(null).thenComparing(reverse), Comparator.<String>nullsLast(null).reversed()}) {
            sort(words, comparator);
            StringBuilder text = new StringBuilder();
            for (String word : words) {
                text.append(word).append(' ');
            }
            System.out.println(text);
        }
        Comparator<String> firstNull = Comparator.nullsFirst(null);
        System.out.println(firstNull.compare(null, null) + " " + firstNull.compare(null, "a") + " " + firstNull.compare("a", null) + " " + firstNull.compare("a", "b")
            + " " + firstNull.reversed().compare(null, "a") + " " + firstNull.reversed().compare("a", null));

        System.out.println(Objects.compare("a", "b", natural) + " " + Objects.compare("a", "b", reverse) + " " + Objects.compare(null, null, null) + " " + Objects.compare("same", "same", null));

        attempt("Objects.compare", () -> Objects.compare("a", "b", null));
        attempt("comparing null", () -> Comparator.comparing(null));
        attempt("comparing, null", () -> Comparator.comparing(String::length, null));
        attempt("comparingInt null", () -> Comparator.comparingInt(null));
        attempt("thenComparing null", () -> natural.thenComparing((Comparator<String>) null));
        attempt("thenComparingInt null", () -> natural.thenComparingInt((ToIntFunction<String>) null));
        attempt("nullsFirst.thenComparing null", () -> firstNull.thenComparing((Comparator<String>) null));
        attempt("natural null", () -> natural.compare(null, "a"));
        attempt("natural, null", () -> natural.compare("a", null));
        attempt("reverse null", () -> reverse.compare(null, "a"));
        attempt("reverse, null", () -> reverse.compare("a", null));
        attempt("no comparable", () -> ((Comparator) natural).compare("a", new Special()));
        attempt("first no comparable", () -> ((Comparator) reverse).compare(new Special(), 1));
        attempt("different", () -> ((Comparator) natural).compare("a", 1));
        attempt("null key", () -> Comparator.comparing(Person::city).compare(new Person("a", 1, 1, 1, null), new Person("b", 1, 1, 1, "x")));
        attempt("null other key", () -> Comparator.comparing(Person::city).compare(new Person("a", 1, 1, 1, "x"), new Person("b", 1, 1, 1, null)));
        attempt("null person", () -> Comparator.comparingInt(Person::age).compare(null, null));
    }
}
