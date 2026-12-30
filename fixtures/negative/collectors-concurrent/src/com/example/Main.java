package com.example;

import java.util.stream.Collectors;
import java.util.stream.Stream;

public class Main {
    public static void main(String[] args) {
        System.out.println(Stream.of("a", "bb").collect(Collectors.groupingByConcurrent(String::length)));
    }
}
