package com.example;

import java.util.function.Function;

public final class Main {
    public static void main(String[] args) {
        Function<String, Package> name = Package::getPackage;
        System.out.println(name.apply("com.example"));
    }
}
