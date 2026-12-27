package com.example;

import java.time.format.DateTimeFormatter;

/** There is no java.text.Format. */
public class Main {
    public static void main(String[] args) {
        System.out.println(DateTimeFormatter.ISO_DATE.toFormat());
    }
}
