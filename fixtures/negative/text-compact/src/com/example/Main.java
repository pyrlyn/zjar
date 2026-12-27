package com.example;

import java.text.NumberFormat;
import java.util.Locale;

/** There is no format for short numbers. */
public class Main {
    public static void main(String[] args) {
        System.out.println(NumberFormat.getCompactNumberInstance(Locale.US, NumberFormat.Style.SHORT).format(12000));
    }
}
