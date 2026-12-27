package com.example;

/** The component is set once, but an element of the array can change later. */
public final class Main {
    record Box(Box[] boxes) {
    }

    private Main() {
    }

    public static void main(String[] args) {
        Box box = new Box(new Box[1]);
        box.boxes()[0] = box;
        System.out.println(box.boxes()[0] == box);
    }
}
