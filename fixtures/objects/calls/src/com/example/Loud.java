package com.example;

/** Makes the method visible to subclasses in other packages. */
public class Loud extends Shape {
    public Loud() {
        super(4);
    }

    @Override
    public int area(int scale) {
        return -scale;
    }

    @Override
    public int hidden() {
        return 20;
    }
}
