package com.example;

// Java makes up a message only for a NullPointerException that it throws itself.
public class Main {
    public static void main(String[] args) {
        System.out.println(1);
        throw new NullPointerException();
    }
}
