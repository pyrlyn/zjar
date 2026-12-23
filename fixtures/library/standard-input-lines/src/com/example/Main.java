package com.example;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;

/** Adds the numbers of the standard input, as a small tool does. */
public final class Main {
    public static void main(String[] args) throws IOException {
        long sum = 0;
        int number = 0;
        try (BufferedReader in = new BufferedReader(new InputStreamReader(System.in))) {
            for (String line; (line = in.readLine()) != null; ) {
                number++;
                line = line.strip();
                if (line.isEmpty()) continue;
                try {
                    sum += Long.parseLong(line);
                } catch (NumberFormatException e) {
                    System.out.println("line " + number + ": " + e.getMessage());
                }
            }
        }
        System.out.println(number + " lines, " + sum);
    }
}
