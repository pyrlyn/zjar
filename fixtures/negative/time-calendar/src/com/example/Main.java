package com.example;

import java.time.chrono.ThaiBuddhistDate;

/** Only the calendar of ISO 8601 is there. */
public class Main {
    public static void main(String[] args) {
        System.out.println(ThaiBuddhistDate.of(2567, 2, 29));
    }
}
