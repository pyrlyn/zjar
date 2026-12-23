package com.example;

import java.util.function.Function;

public final class Main {
    public static void main(String[] args) {
        Function<String, Integer> decode = Integer::decode;
        System.out.println(decode.apply("0x10"));
    }
}
