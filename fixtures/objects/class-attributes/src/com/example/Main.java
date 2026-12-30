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
            System.out.println("  " + c.getModifiers() + " " + c.getDeclaringClass() + " " + c.getEnclosingClass());
        }
        Class<?> orphan = Ops.orphan();
        System.out.println(orphan.getName() + " " + orphan.getModifiers() + " " + orphan.isAssignableFrom(Main.class));
        for (int i = 0; i < 2; i++) {
            try {
                System.out.println(i == 0 ? orphan.getDeclaringClass() : orphan.getEnclosingClass());
            } catch (NoClassDefFoundError e) {
                System.out.println(e + " | " + e.getCause());
            }
        }
    }
}
