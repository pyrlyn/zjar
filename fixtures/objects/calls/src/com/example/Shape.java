package com.example;

/** What the subclasses in both packages inherit, override, or only seem to. */
public abstract class Shape {
    public int id;

    // Runs the version of the subclass before the fields of the subclass are set.
    protected Shape(int id) {
        this.id = id;
        prepare();
    }

    protected void prepare() {
        id += 100;
    }

    public abstract int area(int scale);

    public final int twice(int scale) {
        return area(scale) * 2 + id;
    }

    // A subclass of another package cannot override it.
    int hidden() {
        return 1;
    }

    public final int callHidden() {
        return hidden();
    }

    private int secret() {
        return 7;
    }

    public final int callSecret() {
        return secret();
    }

    public long wide(long a, double b, int c) {
        return a + (long) b + c;
    }

    public boolean flag(byte b, char c) {
        return b > c;
    }

    public Shape next() {
        return this;
    }

    public Shape swap(Shape other, int[] counts) {
        counts[0]++;
        Shape old = this;
        other = other.next();
        return counts[0] > 2 ? old : other;
    }
}
