package com.example;

import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.PrimitiveIterator;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

/** Sources that the program writes itself. */
public class Main {
    /** The numbers of Fibonacci up to a limit, without a known size. */
    static final class Numbers implements Spliterator<Long> {
        private long a;
        private long b = 1;
        private final long limit;

        Numbers(long limit) {
            this.limit = limit;
        }

        @Override
        public boolean tryAdvance(Consumer<? super Long> action) {
            if (a > limit) return false;
            action.accept(a);
            long next = a + b;
            a = b;
            b = next;
            return true;
        }

        @Override
        public Spliterator<Long> trySplit() {
            return null;
        }

        @Override
        public long estimateSize() {
            return Long.MAX_VALUE;
        }

        @Override
        public int characteristics() {
            return ORDERED | NONNULL | SORTED;
        }

        @Override
        public Comparator<? super Long> getComparator() {
            return null;
        }
    }

    record Range(int from, int to) implements Iterable<Integer> {
        @Override
        public Iterator<Integer> iterator() {
            return new Iterator<>() {
                private int next = from;

                @Override
                public boolean hasNext() {
                    return next < to;
                }

                @Override
                public Integer next() {
                    if (!hasNext()) throw new NoSuchElementException();
                    return next++;
                }
            };
        }
    }

    /** With the methods of the interfaces and of AbstractList. */
    static final class Letters extends AbstractList<String> {
        @Override
        public String get(int index) {
            return String.valueOf((char) ('a' + index));
        }

        @Override
        public int size() {
            return 5;
        }
    }

    static <T> void known(Spliterator<T> s) {
        System.out.println(Integer.toHexString(s.characteristics()) + " " + s.estimateSize() + " " + s.hasCharacteristics(Spliterator.SIZED));
    }

    static List<Integer> primes(int limit) {
        return IntStream.rangeClosed(2, limit).filter(n -> IntStream.rangeClosed(2, (int) Math.sqrt(n)).noneMatch(d -> n % d == 0)).boxed().collect(Collectors.toList());
    }

    /** A tree, gone through with streams in streams. */
    record Node(String name, List<Node> children) {
        Stream<Node> all() {
            return Stream.concat(Stream.of(this), children.stream().flatMap(Node::all));
        }

        int depth() {
            return 1 + children.stream().mapToInt(Node::depth).max().orElse(0);
        }
    }

    public static void main(String[] args) {
        System.out.println(StreamSupport.stream(new Numbers(100), false).filter(n -> n % 2 == 1).toList());
        System.out.println(StreamSupport.stream(new Numbers(1000), true).sorted().skip(10).findFirst() + " " + StreamSupport.stream(() -> new Numbers(10), Spliterator.ORDERED, false).count());
        Range range = new Range(3, 8);
        known(range.spliterator());
        System.out.println(StreamSupport.stream(range.spliterator(), false).map(n -> n * n).toList());
        range.forEach(n -> System.out.print(n + " "));
        System.out.println();
        List<String> letters = new Letters();
        known(letters.spliterator());
        System.out.println(letters.stream().collect(Collectors.joining()) + " " + letters.stream().sorted(Comparator.reverseOrder()).limit(2).toList() + " " + letters.subList(1, 3).stream().toList());
        Collection<String> list = new ArrayList<>(letters);
        System.out.println(list.removeIf(s -> s.compareTo("c") > 0) + " " + list);

        known(Spliterators.spliteratorUnknownSize(range.iterator(), Spliterator.ORDERED));
        known(Spliterators.spliterator(range.iterator(), 5, Spliterator.ORDERED));
        known(Spliterators.spliterator(new Object[] {1, 2}, Spliterator.DISTINCT));
        known(Spliterators.emptySpliterator());
        Iterator<Integer> it = Spliterators.iterator(range.spliterator());
        System.out.println(it.hasNext() + " " + it.next() + " " + it.next());
        PrimitiveIterator.OfInt numbers = IntStream.range(0, 4).iterator();
        numbers.nextInt();
        numbers.forEachRemaining((IntConsumer) n -> System.out.print(n + ";"));
        System.out.println();
        Spliterator<Integer> batches = Spliterators.spliteratorUnknownSize(range.iterator(), 0);
        Spliterator<Integer> batch = batches.trySplit();
        batch.forEachRemaining(n -> System.out.print(n + " "));
        System.out.println(batch.estimateSize() + " " + batches.tryAdvance(System.out::println));
        class Counter extends Spliterators.AbstractSpliterator<Integer> {
            int next;

            Counter() {
                super(3, SIZED | ORDERED);
            }

            @Override
            public boolean tryAdvance(Consumer<? super Integer> action) {
                if (next == 3) return false;
                action.accept(next++);
                return true;
            }
        }
        known(new Counter());
        System.out.println(StreamSupport.stream(new Counter(), false).map(n -> n + 1).toList() + " " + StreamSupport.stream(new Counter(), false).count());

        System.out.println(primes(50));
        Node tree = new Node("root", List.of(new Node("a", List.of(new Node("a1", List.of()), new Node("a2", List.of()))), new Node("b", List.of())));
        System.out.println(tree.all().map(Node::name).collect(Collectors.joining(" ")) + " " + tree.depth());
        System.out.println(Stream.iterate(new long[] {0, 1}, f -> new long[] {f[1], f[0] + f[1]}).mapToLong(f -> f[0]).limit(12).boxed().toList());
    }
}
