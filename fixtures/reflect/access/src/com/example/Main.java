package com.example;

import java.lang.reflect.AccessibleObject;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Comparator;
import java.util.concurrent.Callable;
import other.Open;

/** Who can use which member, in the same package, in a subclass, in a nest and after {@code setAccessible}. */
public final class Main {
    private static class Nested {
        private int secret = 7;

        private Nested() {}

        private String tell() {
            return "secret " + secret;
        }
    }

    static class Below extends Open {
        static void run(Open same, Open below) throws Exception {
            Method guarded = Open.class.getDeclaredMethod("guarded");
            show("below, own", () -> guarded.invoke(below));
            show("below, other", () -> guarded.invoke(same));
            show("below, can", () -> guarded.canAccess(below) + " " + guarded.canAccess(same));
            Field field = Open.class.getDeclaredField("guarded");
            show("below, field", () -> field.get(below));
            show("below, other field", () -> field.get(same));
            show("below, static", () -> Open.class.getDeclaredMethod("shared").invoke(null));
            show("below, static field", () -> Open.class.getDeclaredField("shared").getInt(null));
            show("below, constructor", () -> Open.class.getDeclaredConstructor(int.class).newInstance(1).open());
        }
    }

    static void show(String what, Callable<?> body) {
        try {
            System.out.println(what + ": " + body.call());
        } catch (Throwable e) {
            System.out.println(what + ": " + e + (e.getCause() == null ? "" : " / " + e.getCause()));
        }
    }

    static void use(AccessibleObject member, Object target) {
        String text = member.toString();
        show("  can " + text, () -> member.canAccess(target));
        show("  use " + text, () -> {
            if (member instanceof Method method) {
                Object result = method.invoke(target);
                return result instanceof String ? result : result.getClass().getName();
            }
            if (member instanceof Field field) return field.get(target);
            Constructor<?> constructor = (Constructor<?>) member;
            Class<?>[] types = constructor.getParameterTypes();
            Object made = types.length == 0 ? constructor.newInstance() : constructor.newInstance(types[0] == String.class ? "four" : types[0] == int.class ? (Object) 5 : 6L);
            return made.getClass().getName();
        });
    }

    static void all(Class<?> of, Object target) {
        for (int round = 0; round < 2; round++) {
            boolean open = round == 1;
            System.out.println(of + " " + open);
            AccessibleObject[][] all = {of.getDeclaredFields(), of.getDeclaredMethods(), of.getDeclaredConstructors()};
            for (AccessibleObject[] members : all) {
                Arrays.sort(members, Comparator.comparing(Object::toString));
                for (AccessibleObject one : members) {
                    if (open) one.setAccessible(true);
                    boolean isStatic = one instanceof Constructor || one.toString().contains("static ");
                    use(one, isStatic ? null : target);
                }
            }
        }
    }

    public static void main(String[] args) throws Exception {
        Open same = new Open();
        all(Open.class, same);
        all(Open.hidden().getClass(), Open.hidden());
        all(Open.inner().getClass(), Open.inner());
        all(Nested.class, new Nested());
        Below.run(same, new Below());

        Object shown = Open.shown();
        for (Method method : shown.getClass().getMethods()) if (method.getName().equals("hidden")) use(method, shown);
        show("inherited", () -> shown.getClass().getMethod("hidden").getDeclaringClass());
        show("inherited field", () -> shown.getClass().getField("field").get(shown));
        show("not there", () -> shown.getClass().getDeclaredMethod("hidden"));

        Method guarded = Open.class.getDeclaredMethod("guarded");
        show("copy", () -> {
            guarded.setAccessible(true);
            return guarded.invoke(same) + " " + Open.class.getDeclaredMethod("guarded").isAccessible() + " " + guarded.isAccessible();
        });
        show("closed again", () -> {
            guarded.setAccessible(false);
            return guarded.invoke(same);
        });
        show("array", () -> {
            Field[] fields = Open.class.getDeclaredFields();
            AccessibleObject.setAccessible(fields, true);
            int count = 0;
            for (Field field : fields) if (field.get(same) != null) count++;
            return count;
        });
        show("try", () -> {
            Field own = Open.class.getDeclaredField("own");
            boolean can = own.trySetAccessible();
            own.setInt(same, 40);
            return can + " " + own.getInt(same) + " " + same.getClass();
        });
        Field name = Open.class.getDeclaredField("NAME");
        show("final", () -> {
            name.setAccessible(true);
            name.set(null, "other");
            return name.get(null);
        });
        show("wrong", () -> guarded.canAccess(null));
        show("wrong", () -> guarded.canAccess("text"));
        show("wrong", () -> name.canAccess(same));
        show("wrong", () -> Open.class.getConstructor().canAccess(same));
    }
}
