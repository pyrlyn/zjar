package com.example;

public final class Main {
    public static void main(String[] args) {
        String text = "text";
        for (int i = 0; i < 2; i++) {
            System.out.println(Ops.everywhere(text));
            String local = Ops.local(text);
            System.out.println(local + " " + (local == text));
            System.out.println(Ops.lost(text));
            System.out.println(Ops.abandoned(text));
            System.out.println(Ops.branch(i, text, "other"));
            System.out.println(Ops.caught(text) + " " + Ops.caught(null));
            text = text + i;
        }
    }
}
