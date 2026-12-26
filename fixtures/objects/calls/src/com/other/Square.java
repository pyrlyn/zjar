package com.other;

import com.example.Shape;

public class Square extends Shape {
    public int side = 3;

    public Square(int side) {
        super(1);
        this.side = side;
    }

    @Override
    protected void prepare() {
        super.prepare();
        id += side;
    }

    @Override
    public int area(int scale) {
        return side * side * scale;
    }

    // Two other methods: this package cannot see the one in Shape.
    public int hidden() {
        return 2;
    }

    public int secret() {
        return 8;
    }

    @Override
    public long wide(long a, double b, int c) {
        return super.wide(a, b, c) * 2;
    }

    // The bridge method returns a Shape.
    @Override
    public Square next() {
        return new Square(side + 1);
    }
}
