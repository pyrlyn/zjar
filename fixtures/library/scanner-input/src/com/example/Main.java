package com.example;

import java.util.Scanner;

/** Reads the standard input as many programs do. */
public final class Main {
    public static void main(String[] args) {
        Scanner in = new Scanner(System.in);
        int count = in.nextInt();
        long sum = 0;
        for (int i = 0; i < count; i++) sum += in.nextLong();
        System.out.println(count + " numbers, " + sum);
        in.nextLine();
        System.out.println("<" + in.nextLine() + ">");
        double area = in.nextDouble() * in.nextDouble();
        System.out.printf("%.3f%n", area);
        while (!in.hasNextInt()) System.out.println("word " + in.next());
        System.out.println(in.nextInt() + in.nextInt(16));
        in.useDelimiter("[,\\s]+");
        while (in.hasNextBigInteger()) System.out.println(in.nextBigInteger().pow(3));
        in.reset();
        while (in.hasNextLine()) System.out.println("line " + in.nextLine().trim());
        System.out.println(in.hasNext());
    }
}
