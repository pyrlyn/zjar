package com.example;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.OptionalLong;

/** Optional and its primitive forms. */
public class Main {
    private static void message(Runnable what) {
        try {
            what.run();
            System.out.println("nothing");
        } catch (RuntimeException e) {
            System.out.println(e);
        }
    }

    private static Optional<String> longest(List<String> words) {
        String longest = null;
        for (String word : words) if (longest == null || word.length() > longest.length()) longest = word;
        return Optional.ofNullable(longest);
    }

    private static final class Missing extends Exception {
        Missing(String what) {
            super(what);
        }
    }

    public static void main(String[] args) {
        Optional<String> some = longest(List.of("a", "three", "to"));
        Optional<String> none = longest(List.of());
        System.out.println(some + " " + none + " " + some.isPresent() + none.isPresent() + some.isEmpty() + none.isEmpty() + " " + some.get());
        System.out.println(some.map(String::length) + " " + none.map(String::length) + " " + some.map(word -> null) + " " + some.filter(word -> word.isEmpty()) + " " + some.filter(word -> word.startsWith("t")));
        System.out.println(some.flatMap(word -> Optional.of(word + "!")) + " " + none.flatMap(word -> Optional.of(1)) + " " + none.or(() -> Optional.of("other")) + " " + some.or(() -> Optional.of("other")));
        System.out.println(none.orElse("else") + " " + none.orElseGet(() -> "got") + " " + some.orElse("else") + " " + some.orElseGet(() -> "got") + " " + none.orElse(null));
        some.ifPresent(System.out::println);
        none.ifPresent(System.out::println);
        some.ifPresentOrElse(word -> System.out.println("has " + word), () -> System.out.println("has none"));
        none.ifPresentOrElse(word -> System.out.println("has " + word), () -> System.out.println("has none"));
        System.out.println(some.equals(Optional.of("three")) + " " + some.equals(none) + " " + none.equals(Optional.empty()) + " " + some.equals("three") + " " + some.hashCode() + " " + none.hashCode() + " " + (Optional.empty() == Optional.ofNullable(null)));
        try {
            some.orElseThrow(() -> new Missing("not here"));
            none.orElseThrow(() -> new Missing("word"));
        } catch (Missing e) {
            System.out.println(e.getMessage());
        }
        message(() -> none.get());
        message(() -> none.orElseThrow());
        message(() -> none.orElseThrow(NoSuchElementException::new));
        message(() -> Optional.of(null));
        message(() -> some.ifPresent(null));
        message(() -> none.ifPresent(null));
        message(() -> none.ifPresentOrElse(null, null));
        message(() -> none.map(null));
        message(() -> none.filter(null));
        message(() -> some.flatMap(word -> null));
        message(() -> some.or(null));
        message(() -> none.or(() -> null));
        message(() -> none.orElseGet(null));
        OptionalInt number = OptionalInt.of(-7);
        System.out.println(number + " " + OptionalInt.empty() + " " + number.getAsInt() + " " + number.hashCode() + " " + number.equals(OptionalInt.of(-7)) + " " + OptionalInt.empty().equals(OptionalInt.of(0)) + " " + OptionalInt.empty().orElse(3) + " " + OptionalInt.empty().orElseGet(() -> 4) + " " + number.isEmpty());
        OptionalLong big = OptionalLong.of(1L << 40);
        System.out.println(big + " " + OptionalLong.empty() + " " + big.getAsLong() + " " + big.hashCode() + " " + OptionalLong.empty().isPresent() + " " + OptionalLong.empty().orElse(5));
        OptionalDouble real = OptionalDouble.of(Double.NaN);
        System.out.println(real + " " + OptionalDouble.empty() + " " + real.equals(OptionalDouble.of(Double.NaN)) + " " + OptionalDouble.of(0.0).equals(OptionalDouble.of(-0.0)) + " " + real.hashCode() + " " + OptionalDouble.empty().orElseGet(() -> 0.5));
        number.ifPresent(value -> System.out.println(value + 1));
        OptionalDouble.empty().ifPresentOrElse(value -> System.out.println(value), () -> System.out.println("no number"));
        message(() -> OptionalInt.empty().getAsInt());
        message(() -> OptionalLong.empty().orElseThrow());
        message(() -> OptionalDouble.empty().orElseThrow(() -> new IllegalStateException("no number")));
    }
}
