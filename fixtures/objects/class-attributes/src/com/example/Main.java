package com.example;

/** What `Class` says when the attributes of a class are unusual. */
public final class Main {
    private Main() {
    }

    public static void main(String[] args) {
        for (Class<?> c : Ops.all()) {
            System.out.println(c + " | " + c.getSimpleName() + " | " + c.getCanonicalName() + ":"
                    + (c.isEnum() ? " enum" : "") + (c.isSynthetic() ? " synthetic" : "")
                    + (c.isMemberClass() ? " member" : "") + (c.isLocalClass() ? " local" : "")
                    + (c.isAnonymousClass() ? " anonymous" : "")
                    + (c.getEnumConstants() == null ? "" : " constants"));
        }
    }
}
