package com.example;

/** A method reference does not know its pattern. */
public final class Main {
    public static void main(String[] args) {
        java.util.function.BinaryOperator<String> last = (text, by) -> text.split(by)[0];
        System.out.println(last.apply("a,b", ","));
    }
}
