package com.example;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InvalidObjectException;
import java.io.NotActiveException;
import java.io.NotSerializableException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.ObjectStreamClass;
import java.io.ObjectStreamConstants;
import java.io.ObjectStreamField;
import java.io.OptionalDataException;
import java.io.OutputStream;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.concurrent.CopyOnWriteArrayList;

/** What the streams themselves can do, and what a program can change about them. */
public class Main {
    static class Point implements Serializable {
        private static final long serialVersionUID = 1;
        int x;
        int y;

        Point(int x, int y) {
            this.x = x;
            this.y = y;
        }

        public String toString() {
            return "Point(" + x + ", " + y + ")";
        }
    }

    static class Secret {
        final String text;

        Secret(String text) {
            this.text = text;
        }
    }

    static class Shown implements Serializable {
        private static final long serialVersionUID = 1;
        final String text;

        Shown(String text) {
            this.text = text;
        }
    }

    static class Replacing extends ObjectOutputStream {
        final StringBuilder log = new StringBuilder();

        Replacing(OutputStream out) throws IOException {
            super(out);
            log.append(enableReplaceObject(true)).append(enableReplaceObject(true));
        }

        protected Object replaceObject(Object of) {
            log.append(' ').append(of.getClass().getSimpleName());
            return of instanceof Secret secret ? new Shown(secret.text) : of;
        }

        protected void annotateClass(Class<?> of) throws IOException {
            writeUTF("class " + of.getSimpleName());
            writeInt(4);
        }

        protected void writeStreamHeader() throws IOException {
            writeShort(1);
            writeUTF("own");
        }

        protected void writeClassDescriptor(ObjectStreamClass of) throws IOException {
            writeUTF(of.getName());
        }
    }

    static class Resolving extends ObjectInputStream {
        final StringBuilder log = new StringBuilder();

        Resolving(InputStream in) throws IOException {
            super(in);
            log.append(enableResolveObject(true));
        }

        protected Object resolveObject(Object of) {
            log.append(' ').append(of.getClass().getSimpleName());
            return of instanceof Shown shown ? new Secret(shown.text) : of;
        }

        protected Class<?> resolveClass(ObjectStreamClass of) throws IOException, ClassNotFoundException {
            log.append(" [").append(readUTF()).append(' ').append(available()).append(']');
            return super.resolveClass(of);
        }

        protected void readStreamHeader() throws IOException {
            // The constructor of the superclass calls this, before there is a log.
            System.out.println(readShort() + readUTF());
        }

        protected ObjectStreamClass readClassDescriptor() throws IOException, ClassNotFoundException {
            // Zjar finds the classes that the program names in a string.
            String name = readUTF();
            for (String known : new String[] {"[Ljava.lang.Object;", "com.example.Main$Point", "com.example.Main$Shown"}) {
                if (known.equals(name)) return ObjectStreamClass.lookup(Class.forName(known));
            }
            throw new ClassNotFoundException(name);
        }
    }

    static class Checked implements Serializable {
        private static final long serialVersionUID = 1;
        int value;
        Checked next;
        transient String seen;

        Checked(int value, Checked next) {
            this.value = value;
            this.next = next;
        }

        private void readObject(ObjectInputStream in) throws IOException, ClassNotFoundException {
            in.registerValidation(() -> {
                System.out.println("checks " + value);
                if (value < 0) throw new InvalidObjectException("negative");
            }, value);
            in.defaultReadObject();
            in.registerValidation(() -> System.out.println("checks " + value + " again"), value);
            seen = "read";
        }
    }

    static class Fields implements Serializable {
        private static final long serialVersionUID = 1;
        private static final ObjectStreamField[] serialPersistentFields = {
            new ObjectStreamField("size", int.class), new ObjectStreamField("names", String[].class), new ObjectStreamField("wide", long.class),
            new ObjectStreamField("on", boolean.class), new ObjectStreamField("part", double.class), new ObjectStreamField("sign", char.class),
        };
        List<String> all = new ArrayList<>();

        private void writeObject(ObjectOutputStream out) throws IOException {
            ObjectOutputStream.PutField put = out.putFields();
            put.put("size", all.size());
            put.put("names", all.toArray(new String[0]));
            put.put("wide", 1L << 40);
            put.put("on", true);
            put.put("part", 0.5);
            put.put("sign", 'x');
            try {
                put.put("other", 1);
            } catch (IllegalArgumentException e) {
                System.out.println(e.getMessage());
            }
            try {
                put.put("size", 1L);
            } catch (IllegalArgumentException e) {
                System.out.println(e.getMessage());
            }
            out.writeFields();
        }

        private void readObject(ObjectInputStream in) throws IOException, ClassNotFoundException {
            ObjectInputStream.GetField get = in.readFields();
            all = new ArrayList<>(Arrays.asList((String[]) get.get("names", null)));
            System.out.println(get.get("size", -1) + " " + get.get("wide", 0L) + " " + get.get("on", false) + " " + get.get("part", 0.0) + " " + get.get("sign", ' ') + " " + get.defaulted("size"));
            System.out.println(get.getObjectStreamClass());
            try {
                get.get("other", 1);
            } catch (IllegalArgumentException e) {
                System.out.println(e.getMessage());
            }
        }
    }

    static class Left implements Serializable {
        private static final long serialVersionUID = 1;
        String text = "left";

        private void writeObject(ObjectOutputStream out) throws IOException {
            out.defaultWriteObject();
            out.writeInt(1);
            out.writeObject("optional");
            out.writeByte(2);
        }

        private void readObject(ObjectInputStream in) throws IOException, ClassNotFoundException {
            in.defaultReadObject();
            System.out.println(in.available());
            try {
                in.readObject();
            } catch (OptionalDataException e) {
                System.out.println(e + " " + e.length + " " + e.eof);
            }
            System.out.println(in.readInt() + " " + in.available() + " " + in.readObject() + " " + in.read() + " " + in.read() + " " + in.available());
            try {
                in.readObject();
            } catch (OptionalDataException e) {
                System.out.println(e + " " + e.length + " " + e.eof);
            }
            try {
                in.readInt();
            } catch (EOFException e) {
                System.out.println(e);
            }
        }
    }

    interface Action {
        void run() throws Exception;
    }

    static void attempt(String what, Action action) {
        try {
            action.run();
            System.out.println(what + ": done");
        } catch (Exception e) {
            System.out.println(what + ": " + e + (e.getCause() == null ? "" : " from " + e.getCause()));
        }
    }

    static String hex(byte[] all) {
        StringBuilder text = new StringBuilder();
        for (byte one : all) text.append(Character.forDigit(one >> 4 & 15, 16)).append(Character.forDigit(one & 15, 16));
        return text.toString();
    }

    static ObjectInputStream reader(ByteArrayOutputStream bytes) throws IOException {
        return new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()));
    }

    static void primitives() throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ObjectOutputStream out = new ObjectOutputStream(bytes);
        out.write(1);
        out.write(new byte[] {2, 3, 4, 5}, 1, 2);
        out.write(new byte[] {6});
        out.writeBoolean(true);
        out.writeByte(-1);
        out.writeShort(-2);
        out.writeChar('é');
        out.writeInt(-3);
        out.writeLong(-4);
        out.writeFloat(1.5f);
        out.writeDouble(-2.5);
        out.writeBytes("line one\nline two\r\n");
        out.writeChars("ab");
        out.writeUTF("Ж\0€\ud83d\ude00");
        out.writeUTF("x".repeat(3000));
        out.writeObject("y".repeat(70000));
        byte[] many = new byte[3000];
        for (int i = 0; i < many.length; i++) many[i] = (byte) i;
        out.write(many);
        out.flush();
        System.out.println(bytes.size() + " " + Arrays.hashCode(bytes.toByteArray()));
        out.close();
        ObjectInputStream in = reader(bytes);
        System.out.println(in.available() + " " + in.read() + " " + in.read(new byte[2], 0, 2) + " " + in.skipBytes(1) + " " + in.readBoolean() + " " + in.readUnsignedByte() + " " + in.readUnsignedShort());
        System.out.println(in.readChar() + " " + in.readInt() + " " + in.readLong() + " " + in.readFloat() + " " + in.readDouble());
        System.out.println(in.readLine() + "|" + in.readLine() + "|" + in.readChar() + in.readChar());
        System.out.println(in.readUTF().equals("Ж\0€\ud83d\ude00") + " " + in.readUTF().length());
        System.out.println(in.read() + " " + in.available() + " " + ((String) in.readObject()).length());
        byte[] back = new byte[3000];
        in.readFully(back, 0, 10);
        System.out.println(in.skip(5) + " " + in.skipBytes(20) + " " + in.readByte());
        in.readFully(back, 0, 2000);
        System.out.println(back[0] + " " + back[1999] + " " + in.available());
        attempt("too much", () -> in.readFully(back));
        System.out.println(in.read() + " " + in.read(back) + " " + in.skipBytes(4) + " " + in.available());
        attempt("no more", in::readInt);
        in.close();
        attempt("after close", in::readObject);
        attempt("null", () -> in.readFully(null));
        attempt("range", () -> in.read(new byte[2], 1, 2));
    }

    static void sharing() throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ObjectOutputStream out = new ObjectOutputStream(bytes);
        Point point = new Point(1, 2);
        out.writeObject(point);
        point.x = 3;
        out.writeObject(point);
        out.writeUnshared(point);
        out.writeObject(point);
        out.reset();
        out.writeObject(point);
        out.writeUnshared("text");
        out.writeUnshared(null);
        out.writeUnshared(new int[] {1});
        out.writeInt(5);
        out.reset();
        out.writeObject(Point.class);
        out.writeObject(ObjectStreamClass.lookup(Point.class));
        attempt("version late", () -> out.useProtocolVersion(ObjectStreamConstants.PROTOCOL_VERSION_1));
        attempt("version wrong", () -> out.useProtocolVersion(3));
        out.close();
        System.out.println(hex(bytes.toByteArray()));
        try (ObjectInputStream in = reader(bytes)) {
            Object first = in.readObject();
            Object second = in.readObject();
            Object alone = in.readUnshared();
            System.out.println(first + " " + (first == second) + " " + alone + " " + (alone == first) + " " + (in.readObject() == first));
            System.out.println(in.readObject() + " " + in.readUnshared() + " " + in.readUnshared() + " " + ((int[]) in.readUnshared()).length + " " + in.readInt());
            System.out.println(in.readObject() + " " + in.readObject());
        }
        try (ObjectInputStream in = reader(bytes)) {
            in.readUnshared();
            attempt("known before", in::readObject);
        }
        try (ObjectInputStream in = reader(bytes)) {
            in.readObject();
            attempt("shared before", in::readUnshared);
        }
    }

    static void changed() throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        Replacing out = new Replacing(bytes);
        out.writeObject(new Object[] {new Secret("s"), new Point(1, 1), "text", null, new Point(2, 2)});
        out.writeObject(Point.class);
        out.close();
        System.out.println(out.log);
        System.out.println(hex(bytes.toByteArray()));
        Resolving in = new Resolving(new ByteArrayInputStream(bytes.toByteArray()));
        Object[] all = (Object[]) in.readObject();
        System.out.println(((Secret) all[0]).text + all[1] + all[2] + all[3] + all[4] + in.readObject());
        System.out.println(in.log);
    }

    static void versions() throws Exception {
        for (int version = 1; version <= 2; version++) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            ObjectOutputStream out = new ObjectOutputStream(bytes);
            out.useProtocolVersion(version);
            out.writeObject(new Left());
            out.close();
            System.out.println(hex(bytes.toByteArray()));
            try (ObjectInputStream in = reader(bytes)) {
                System.out.println(((Left) in.readObject()).text);
            }
        }
    }

    static void checks() throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
            out.writeObject(new Checked(2, new Checked(7, new Checked(4, null))));
            out.writeObject(new Checked(3, new Checked(-1, null)));
            Fields fields = new Fields();
            fields.all.add("one");
            fields.all.add("two");
            out.writeObject(fields);
        }
        try (ObjectInputStream in = reader(bytes)) {
            System.out.println(((Checked) in.readObject()).next.seen);
            attempt("invalid", in::readObject);
            System.out.println(((Fields) in.readObject()).all);
            attempt("not active", in::defaultReadObject);
            attempt("not active", in::readFields);
            attempt("not active", () -> in.registerValidation(() -> { }, 1));
        }
        ObjectOutputStream out = new ObjectOutputStream(new ByteArrayOutputStream());
        attempt("not active", out::defaultWriteObject);
        attempt("not active", out::putFields);
        attempt("not active", out::writeFields);
    }

    static void failures() throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ObjectOutputStream out = new ObjectOutputStream(bytes);
        attempt("not serializable", () -> out.writeObject(new Object[] {"a", new Secret("b")}));
        attempt("next", () -> out.writeObject("after"));
        ConcurrentSkipListMap<String, String> sorted = new ConcurrentSkipListMap<>();
        sorted.put("a", "b");
        attempt("map keys", () -> out.writeObject(new HashMap<>(sorted).keySet()));
        attempt("iterator", () -> out.writeObject(new ArrayList<>().iterator()));
        attempt("thread", () -> out.writeObject(new Thread("t")));
        attempt("object", () -> out.writeObject(new Object()));
        out.close();
        try (ObjectInputStream in = reader(bytes)) {
            attempt("written", () -> System.out.println(in.readObject()));
            attempt("written", () -> System.out.println(in.readObject()));
        }
        OutputStream full = new FilterOutputStream(new ByteArrayOutputStream()) {
            int left = 200;

            public void write(int b) throws IOException {
                if (left-- == 0) throw new IOException("full");
            }
        };
        attempt("full", () -> {
            try (ObjectOutputStream to = new ObjectOutputStream(full)) {
                for (int i = 0; i < 2000; i++) to.writeObject(new Point(i, i));
            }
        });
        attempt("empty", () -> new ObjectInputStream(new ByteArrayInputStream(new byte[0])));
        attempt("no header", () -> new ObjectInputStream(new ByteArrayInputStream(new byte[] {1, 2, 3, 4})));
        attempt("null", () -> new ObjectInputStream(null));
        attempt("null", () -> new ObjectOutputStream(null));
        ByteArrayOutputStream missing = new ByteArrayOutputStream();
        DataOutputStream data = new DataOutputStream(missing);
        data.writeInt(0xACED0005);
        data.writeByte(ObjectStreamConstants.TC_OBJECT);
        data.writeByte(ObjectStreamConstants.TC_CLASSDESC);
        data.writeUTF("com.example.Missing");
        data.writeLong(1);
        data.writeByte(ObjectStreamConstants.SC_SERIALIZABLE);
        data.writeShort(1);
        data.writeByte('I');
        data.writeUTF("x");
        data.writeByte(ObjectStreamConstants.TC_ENDBLOCKDATA);
        data.writeByte(ObjectStreamConstants.TC_NULL);
        data.writeInt(9);
        data.writeByte(ObjectStreamConstants.TC_STRING);
        data.writeUTF("next");
        ObjectInputStream in = reader(missing);
        attempt("missing", in::readObject);
        attempt("after missing", () -> System.out.println(in.readObject()));
    }

    public static void main(String[] args) throws Exception {
        primitives();
        sharing();
        changed();
        versions();
        checks();
        failures();
        ObjectStreamClass of = ObjectStreamClass.lookup(Fields.class);
        System.out.println(of + " " + of.getName() + " " + of.getSerialVersionUID() + " " + of.forClass() + " " + Arrays.toString(of.getFields()));
        System.out.println(of.getField("size") + " " + of.getField("none") + " " + of.getField("names").getTypeString() + " " + of.getField("wide").isPrimitive() + " " + of.getField("on").getTypeCode());
        System.out.println(ObjectStreamClass.lookup(Secret.class) + " " + ObjectStreamClass.lookupAny(Secret.class) + " " + ObjectStreamClass.lookup(int[].class));
    }
}
