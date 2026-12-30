package com.example;

import java.util.ServiceLoader;

public final class Main {
    interface Service {}

    public static void main(String[] args) {
        System.out.println(ServiceLoader.load(Service.class).findFirst());
    }
}
