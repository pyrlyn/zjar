package com.example;

// `java -jar` runs an inherited main. The main below has another descriptor.
public class Main extends Middle {
    static int main(int x) {
        return x + 1;
    }
}
