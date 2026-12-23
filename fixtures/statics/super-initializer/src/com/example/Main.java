package com.example;

// The JVM prints 1 and then 2: initializing Main first initializes Base.
public class Main extends Base {
    public static void main(String[] args) {
        System.out.println(2);
    }
}
