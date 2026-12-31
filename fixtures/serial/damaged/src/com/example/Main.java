package com.example;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.Externalizable;
import java.io.IOException;
import java.io.InputStream;
import java.io.ObjectInput;
import java.io.ObjectInputStream;
import java.io.ObjectOutput;
import java.io.ObjectOutputStream;
import java.io.ObjectStreamClass;
import java.io.Serializable;
import java.util.Arrays;

/** Streams that end too early and streams with one wrong byte: each gives what it gives in Java. */
public class Main {
    static class Base implements Serializable {
        private static final long serialVersionUID = 1;
        int x = 5;
        String s = "sss";
    }

    static class Low extends Base {
        private static final long serialVersionUID = 2;
        long far = 9;
        Object any = Color.RED;
        boolean flag = true;
    }

    static class Own implements Serializable {
        private static final long serialVersionUID = 3;
        int kept = 5;

        private void writeObject(ObjectOutputStream out) throws IOException {
            out.defaultWriteObject();
            out.writeInt(77);
            out.writeObject("in");
            out.writeInt(3);
        }

        private void readObject(ObjectInputStream in) throws IOException, ClassNotFoundException {
            in.defaultReadObject();
            kept += in.readInt();
            in.readObject();
        }
    }

    enum Color {
        RED, GREEN {
        }
    }

    record Pair(int first, String second) implements Serializable {
    }

    public static class Outside implements Externalizable {
        int a = 6;

        public Outside() {
        }

        public void writeExternal(ObjectOutput out) throws IOException {
            out.writeInt(a);
            out.writeObject("b");
        }

        public void readExternal(ObjectInput in) throws IOException, ClassNotFoundException {
            a = in.readInt();
            in.readObject();
        }
    }

    abstract static class Resolved implements Serializable {
        private static final long serialVersionUID = 3;

        Object readResolve() {
            return "resolved";
        }
    }

    static class Below extends Resolved {
        private static final long serialVersionUID = 4;
    }

    /** Zjar cannot tell for each name whether Java has such a class. */
    static class Known extends ObjectInputStream {
        Known(InputStream in) throws IOException {
            super(in);
        }

        protected Class<?> resolveClass(ObjectStreamClass of) throws IOException, ClassNotFoundException {
            String name = of.getName();
            if (name.startsWith("java") && !name.matches("java\\.io\\.IOException|java\\.lang\\.(Enum|Number|Integer|Exception|Throwable|StackTraceElement)|java\\.util\\.Collections\\$EmptyList")) throw new ClassNotFoundException("not known: " + name);
            return super.resolveClass(of);
        }
    }

    static byte[] write(Object... all) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
            for (Object one : all) out.writeObject(one);
        }
        return bytes.toByteArray();
    }

    static String show(Object of) {
        if (of == null) return "null";
        String name = of.getClass().getName();
        if (of instanceof Low low) return name + low.x + low.s + low.far + show(low.any) + low.flag;
        if (of instanceof Base base) return name + base.x + base.s;
        if (of instanceof Own own) return name + own.kept;
        if (of instanceof Outside outside) return name + outside.a;
        if (of instanceof Resolved) return name;
        if (of instanceof Object[] all) {
            StringBuilder text = new StringBuilder(name);
            for (Object one : all) text.append(',').append(show(one));
            return text.toString();
        }
        return of.getClass().isArray() ? name : name + of;
    }

    static String read(byte[] bytes) {
        StringBuilder out = new StringBuilder();
        try (ObjectInputStream in = new Known(new ByteArrayInputStream(bytes))) {
            for (int i = 0; i < 3; i++) out.append(show(in.readObject())).append(' ');
            out.append(in.available());
        } catch (Throwable e) {
            for (Throwable cause = e; cause != null; cause = cause.getCause()) out.append(" <- ").append(cause);
        }
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < out.length(); i++) {
            char c = out.charAt(i);
            if (c < ' ' || c > '~') text.append('\\').append((int) c);
            else text.append(c);
        }
        return text.toString();
    }

    public static void main(String[] args) throws Exception {
        Object[][] samples = {
            {new Low()}, {new Own(), "end"}, {Color.GREEN, Color.RED}, {new Pair(1, "two")}, {new Outside(), Own.class}, {new Below()},
            // With a wrong length Java would need too much memory for these.
            {new Object[] {"a", 1, "a"}, new long[] {4}}, {new IOException("m")},
        };
        for (int s = 0; s < samples.length; s++) {
            byte[] made = write(samples[s]);
            for (int i = 0; i < made.length; i++) {
                System.out.println(s + " " + i + " end " + read(Arrays.copyOf(made, i)));
                if (s >= 6) continue;
                for (int value : new int[] {0, 1, 3, 12, 'p', 'q', 's', 'u', 'v', 'w', 'x', 'y', '[', made[i] ^ 1, made[i] ^ 2}) {
                    byte[] other = made.clone();
                    other[i] = (byte) value;
                    System.out.println(s + " " + i + " " + (value & 0xFF) + " " + read(other));
                }
            }
        }
    }
}
