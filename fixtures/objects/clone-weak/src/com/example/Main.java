package com.example;

/** A copy has a weak field of its own, and what it refers to can go before or after the copy. */
public final class Main {
    static class Part implements Cloneable {
        Part owner;
        final int id;

        Part(Part owner, int id) {
            this.owner = owner;
            this.id = id;
        }

        Part copy() throws CloneNotSupportedException {
            return (Part) clone();
        }
    }

    static final class Inner extends Part {
        final Part child = new Part(this, 7);

        Inner(Part owner) {
            super(owner, 5);
        }
    }

    /** The owner is gone when the copies are, which nobody reads. */
    static Part left() throws CloneNotSupportedException {
        Part part = new Part(new Part(null, 1), 2);
        return part.copy();
    }

    public static void main(String[] args) throws CloneNotSupportedException {
        Part owner = new Part(null, 1);
        Part first = new Part(owner, 2);
        Part second = first.copy();
        first = null;
        System.out.println(second.id + " " + second.owner.id + " " + (second.owner == owner));
        Part third = second.copy();
        second.owner = null;
        System.out.println((second.owner == null) + " " + third.owner.id);
        Part none = owner.copy();
        System.out.println(none.owner == null);
        Inner inner = new Inner(owner);
        Inner other = (Inner) inner.copy();
        System.out.println(other.id + " " + other.owner.id + " " + (other.child == inner.child) + " " + (other.child.owner == inner));
        System.out.println(left().id);
        for (int i = 0; i < 1000; i++) third = third.copy();
        System.out.println(third.owner.id);
    }
}
