package com.example;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.function.LongSupplier;
import java.util.stream.IntStream;

/**
 * Small programs that each spend their time on one thing. For each it prints
 * the result to stdout, which must be that of Java, and the time of the
 * fastest round in microseconds to stderr. An argument names the only one to
 * run; `none` runs none, which leaves the start of the program.
 */
public class Main {
    static final int ROUNDS = 5;

    static String only;

    static void measure(String name, LongSupplier work) {
        if (only != null && !only.equals(name)) return;
        long best = Long.MAX_VALUE;
        long result = 0;
        for (int i = 0; i < ROUNDS; i++) {
            long start = System.nanoTime();
            result = work.getAsLong();
            best = Math.min(best, System.nanoTime() - start);
        }
        System.out.println(name + " " + result);
        System.err.println(name + " " + best / 1000);
    }

    static long sieve() {
        boolean[] composite = new boolean[5_000_000];
        int primes = 0;
        for (int i = 2; i < composite.length; i++) {
            if (composite[i]) continue;
            primes++;
            for (long j = (long) i * i; j < composite.length; j += i) composite[(int) j] = true;
        }
        return primes;
    }

    static final class Node {
        final Node left;
        final Node right;

        Node(Node left, Node right) {
            this.left = left;
            this.right = right;
        }

        int count() {
            return 1 + (left == null ? 0 : left.count()) + (right == null ? 0 : right.count());
        }
    }

    static Node tree(int depth) {
        return depth == 0 ? new Node(null, null) : new Node(tree(depth - 1), tree(depth - 1));
    }

    static long matrix() {
        int n = 160;
        double[][] a = new double[n][n];
        double[][] b = new double[n][n];
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                a[i][j] = i + j;
                b[i][j] = i - j;
            }
        }
        double all = 0;
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                double sum = 0;
                for (int k = 0; k < n; k++) sum += a[i][k] * b[k][j];
                all += sum;
            }
        }
        return (long) all;
    }

    static long map() {
        Map<Integer, Integer> counts = new HashMap<>();
        for (int i = 0; i < 1_000_000; i++) counts.merge(i * 31 % 50021, 1, Integer::sum);
        long sum = 0;
        for (Map.Entry<Integer, Integer> e : counts.entrySet()) sum += e.getKey() * (long) e.getValue();
        return sum;
    }

    static long words() {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < 200_000; i++) text.append("word").append(i % 977).append(' ');
        Map<String, Integer> counts = new TreeMap<>();
        for (String word : text.toString().split(" ")) counts.put(word, counts.getOrDefault(word, 0) + 1);
        long sum = 0;
        for (String word : counts.keySet()) sum = sum * 31 + word.hashCode() + counts.get(word);
        return sum;
    }

    static long list() {
        List<Integer> list = new ArrayList<>();
        for (int i = 0; i < 1_000_000; i++) list.add(i ^ 0x5555);
        long sum = 0;
        for (int round = 0; round < 5; round++) {
            for (int x : list) sum += x;
        }
        for (int i = 0; i < list.size(); i++) sum ^= list.get(i);
        return sum;
    }

    static long streams() {
        return IntStream.range(0, 1_000_000).filter(i -> i % 3 == 0).mapToObj(i -> i * 2)
                .filter(x -> x % 4 == 0).mapToLong(x -> x).sum();
    }

    static long sort() {
        Random random = new Random(1);
        List<String> list = new ArrayList<>();
        for (int i = 0; i < 100_000; i++) list.add(Integer.toString(random.nextInt(), 36));
        list.sort(Comparator.comparing(String::length).thenComparing(Comparator.naturalOrder()));
        return list.get(500).hashCode();
    }

    interface Shape {
        double area();
    }

    record Square(double side) implements Shape {
        public double area() {
            return side * side;
        }
    }

    record Disc(double radius) implements Shape {
        public double area() {
            return 3 * radius * radius;
        }
    }

    static long shapes() {
        Shape[] shapes = new Shape[1000];
        for (int i = 0; i < shapes.length; i++) shapes[i] = i % 2 == 0 ? new Square(i) : new Disc(i);
        double all = 0;
        for (int round = 0; round < 5000; round++) {
            for (Shape shape : shapes) all += shape.area();
        }
        return (long) (all / 1e6);
    }

    static int fib(int n) {
        return n < 2 ? n : fib(n - 1) + fib(n - 2);
    }

    static long text() {
        String fox = "The quick brown fox jumps over the lazy dog. ";
        long sum = 0;
        for (int i = 0; i < 100_000; i++) {
            String line = fox + i;
            sum += line.toUpperCase().indexOf("LAZY") + line.replace('o', '0').hashCode() + line.substring(4, 9).length();
        }
        return sum;
    }

    public static void main(String[] args) {
        if (args.length != 0) only = args[0];
        measure("sieve", Main::sieve);
        measure("tree", () -> tree(18).count());
        measure("matrix", Main::matrix);
        measure("map", Main::map);
        measure("words", Main::words);
        measure("list", Main::list);
        measure("streams", Main::streams);
        measure("sort", Main::sort);
        measure("shapes", Main::shapes);
        measure("fib", () -> fib(35));
        measure("text", Main::text);
    }
}
