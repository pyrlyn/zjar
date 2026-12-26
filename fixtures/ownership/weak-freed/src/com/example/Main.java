package com.example;

/** A wrong declaration: only the weak field still holds `owner` when it is read. */
public final class Main {
    static final class Part {
        Part owner;
        final int id;

        Part(Part owner, int id) {
            this.owner = owner;
            this.id = id;
        }
    }

    static Part make() {
        return new Part(new Part(null, 1), 2);
    }

    public static void main(String[] args) {
        Part part = make();
        System.out.println(part.id);
        System.out.println(part.owner.id);
    }
}
