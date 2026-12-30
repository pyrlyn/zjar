package java.io;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class ObjectStreamClass implements Serializable {
    private static final long serialVersionUID = -6120832682080437368L;

    public static final ObjectStreamField[] NO_FIELDS = {};

    private static final Map<Class<?>, ObjectStreamClass> known = new HashMap<>();

    /** Null in one from a stream if the program does not have the class. */
    private final Class<?> type;
    private final String name;
    private final long version;
    /** As in the stream. */
    final int flags;
    /** In the order of the stream. */
    private final ObjectStreamField[] fields;
    /** Null if the class is not Serializable. */
    final Form form;
    private final ObjectStreamClass above;
    /** For one from a stream, that of the class here. Otherwise null. */
    final ObjectStreamClass here;
    /** What `resolveClass` threw. */
    final ClassNotFoundException missing;
    /** Why no stream can give an object of the class, or null. */
    private final String wrong;
    /** Why no stream can take one, or null. */
    private final String wrongFields;
    /** How many bytes the primitive fields have. */
    final int size;

    private ObjectStreamClass(Class<?> type, String name, long version, int flags, ObjectStreamField[] fields, Form form, ObjectStreamClass above, ObjectStreamClass here, ClassNotFoundException missing, String wrong, String wrongFields) throws InvalidClassException {
        this.type = type;
        this.name = name;
        this.version = version;
        this.flags = flags;
        this.fields = fields;
        this.form = form;
        this.above = above;
        this.here = here;
        this.missing = missing;
        this.wrong = wrong;
        this.wrongFields = wrongFields;
        int size = 0;
        int objects = 0;
        for (ObjectStreamField field : fields) {
            if (field.isPrimitive()) {
                if (objects > 0) throw new InvalidClassException(name, "illegal field order");
                field.setOffset(size);
                size += sizeOf(field.getTypeCode());
            } else {
                field.setOffset(objects++);
            }
        }
        this.size = size;
    }

    static int sizeOf(char type) {
        return switch (type) {
            case 'Z', 'B' -> 1;
            case 'C', 'S' -> 2;
            case 'I', 'F' -> 4;
            default -> 8;
        };
    }

    static String descriptorOf(Class<?> type) {
        if (type.isArray()) return type.getName().replace('.', '/');
        if (!type.isPrimitive()) return "L" + type.getName().replace('.', '/') + ";";
        return switch (type.getName()) {
            case "boolean" -> "Z";
            case "byte" -> "B";
            case "char" -> "C";
            case "short" -> "S";
            case "int" -> "I";
            case "long" -> "J";
            case "float" -> "F";
            case "double" -> "D";
            default -> "V";
        };
    }

    public static ObjectStreamClass lookup(Class<?> cl) {
        return Serializable.class.isAssignableFrom(cl) ? lookupAny(cl) : null;
    }

    public static ObjectStreamClass lookupAny(Class<?> cl) {
        synchronized (known) {
            ObjectStreamClass found = known.get(cl);
            if (found == null) {
                found = describe(cl);
                known.put(cl, found);
            }
            return found;
        }
    }

    private static ObjectStreamClass describe(Class<?> cl) {
        try {
            String name = cl.getName();
            if (!Serializable.class.isAssignableFrom(cl)) return new ObjectStreamClass(cl, name, 0, 0, NO_FIELDS, null, null, null, null, null, null);
            Class<?> superclass = cl.getSuperclass();
            ObjectStreamClass above = superclass == null || cl.isArray() ? null : lookup(superclass);
            // Java has special cases for these.
            if (cl.isArray() || cl == String.class || cl == Class.class || cl == ObjectStreamClass.class)
                return new ObjectStreamClass(cl, name, cl == String.class ? -6849794470754667710L : cl == Class.class ? 3206093459760846163L : cl == ObjectStreamClass.class ? serialVersionUID : versionOf(cl), ObjectStreamConstants.SC_SERIALIZABLE, NO_FIELDS, null, above, null, null, null, null);
            Form form = Forms.form(cl);
            if (form == null) throw Forms.stop("an object of " + name);
            if (form.is(Form.ENUM)) return new ObjectStreamClass(cl, name, 0, ObjectStreamConstants.SC_SERIALIZABLE | ObjectStreamConstants.SC_ENUM, NO_FIELDS, form, above, null, null, null, null);
            int flags = form.is(Form.EXTERNALIZABLE) ? ObjectStreamConstants.SC_EXTERNALIZABLE | ObjectStreamConstants.SC_BLOCK_DATA : form.is(Form.WRITES) ? ObjectStreamConstants.SC_SERIALIZABLE | ObjectStreamConstants.SC_WRITE_METHOD : ObjectStreamConstants.SC_SERIALIZABLE;
            ObjectStreamField[] fields;
            String wrongFields = null;
            try {
                fields = fieldsOf(form);
            } catch (InvalidClassException e) {
                wrongFields = e.classname == null ? e.getMessage() : e.getMessage().substring(e.classname.length() + 2);
                fields = NO_FIELDS;
            }
            String wrong = wrongFields != null ? wrongFields : form.is(Form.CONSTRUCTS) ? null : "no valid constructor";
            return new ObjectStreamClass(cl, name, form.uid(), flags, fields, form, above, null, null, wrong, wrongFields);
        } catch (InvalidClassException e) {
            throw new InternalError(e);
        }
    }

    private static ObjectStreamField[] fieldsOf(Form form) throws InvalidClassException {
        String[] lines = form.fields.isEmpty() ? new String[0] : form.fields.split("\n");
        Class<?>[] types = form.types();
        List<ObjectStreamField> all = new ArrayList<>();
        ObjectStreamField[] persistent = form.is(Form.PERSISTENT) ? form.persistent() : null;
        if (persistent == null) {
            for (int i = 0; i < lines.length; i++) {
                String[] words = lines[i].split(" ");
                if (words[2].equals("kept")) all.add(new ObjectStreamField(words[1], words[0], types[i], false, i, words.length > 3));
            }
            return all.toArray(NO_FIELDS);
        }
        Set<String> names = new HashSet<>();
        for (ObjectStreamField field : persistent) {
            String name = field.getName();
            if (!names.add(name)) throw new InvalidClassException("multiple serializable fields named " + name);
            int index = -1;
            boolean isWeak = false;
            for (int i = 0; i < lines.length; i++) {
                String[] words = lines[i].split(" ");
                if (words[1].equals(name) && words[0].equals(field.signature())) {
                    index = i;
                    isWeak = words.length > 3;
                }
            }
            all.add(new ObjectStreamField(name, field.signature(), field.getType(), field.isUnshared(), index, isWeak));
        }
        ObjectStreamField[] sorted = all.toArray(NO_FIELDS);
        Arrays.sort(sorted, null);
        return sorted;
    }

    /** Of an array: the start of the digest of its name and its modifiers. */
    private static long versionOf(Class<?> array) {
        byte[] name = array.getName().getBytes(StandardCharsets.UTF_8);
        byte[] all = new byte[name.length + 6];
        all[0] = (byte) (name.length >> 8);
        all[1] = (byte) name.length;
        System.arraycopy(name, 0, all, 2, name.length);
        int modifiers = array.getModifiers() & 0x611;
        all[name.length + 4] = (byte) (modifiers >> 8);
        all[name.length + 5] = (byte) modifiers;
        byte[] digest;
        try {
            digest = MessageDigest.getInstance("SHA").digest(all);
        } catch (NoSuchAlgorithmException e) {
            throw new InternalError(e);
        }
        long version = 0;
        for (int i = 7; i >= 0; i--) version = version << 8 | digest[i] & 0xFF;
        return version;
    }

    /** What the stream says, for which `cl` is the class here. */
    ObjectStreamClass bind(Class<?> cl, ClassNotFoundException missing, ObjectStreamClass above) throws InvalidClassException {
        if (cl == null) return new ObjectStreamClass(null, name, version, flags, fields, null, above, null, missing, null, null);
        ObjectStreamClass own = lookupAny(cl);
        if (isEnum() != own.isEnum()) throw new InvalidClassException(isEnum() ? "cannot bind enum descriptor to a non-enum class" : "cannot bind non-enum descriptor to an enum class");
        if (is(ObjectStreamConstants.SC_SERIALIZABLE) == own.is(ObjectStreamConstants.SC_SERIALIZABLE) && !cl.isArray() && !cl.isRecord() && version != own.version)
            throw new InvalidClassException(own.name, "local class incompatible: stream classdesc serialVersionUID = " + version + ", local class serialVersionUID = " + own.version);
        if (!name.substring(name.lastIndexOf('.') + 1).equals(own.name.substring(own.name.lastIndexOf('.') + 1))) throw new InvalidClassException(own.name, "local class name incompatible with stream class name \"" + name + "\"");
        String wrong = own.wrong;
        if (!isEnum()) {
            boolean isSerializable = is(ObjectStreamConstants.SC_SERIALIZABLE);
            boolean isExternalizable = is(ObjectStreamConstants.SC_EXTERNALIZABLE);
            if (isSerializable == own.is(ObjectStreamConstants.SC_SERIALIZABLE) && isExternalizable != own.is(ObjectStreamConstants.SC_EXTERNALIZABLE)) throw new InvalidClassException(own.name, "Serializable incompatible with Externalizable");
            if (isSerializable != own.is(ObjectStreamConstants.SC_SERIALIZABLE) || isExternalizable != own.is(ObjectStreamConstants.SC_EXTERNALIZABLE) || !isSerializable && !isExternalizable) wrong = "class invalid for deserialization";
        }
        ObjectStreamField[] bound = new ObjectStreamField[fields.length];
        for (int i = 0; i < fields.length; i++) {
            ObjectStreamField field = fields[i];
            bound[i] = field;
            for (ObjectStreamField mine : own.fields) {
                if (!mine.getName().equals(field.getName())) continue;
                if ((mine.isPrimitive() || field.isPrimitive()) && mine.getTypeCode() != field.getTypeCode()) throw new InvalidClassException(own.name, "incompatible types for field " + field.getName());
                bound[i] = new ObjectStreamField(field.getName(), field.signature(), field.isPrimitive() ? field.getType() : null, mine.isUnshared(), mine.index, mine.isWeak);
            }
        }
        return new ObjectStreamClass(cl, name, version, flags, bound, own.form, above, own, missing, wrong, own.wrongFields);
    }

    /** What a stream says about a class, before the program has said which one it is. */
    static ObjectStreamClass from(String name, long version, int flags, ObjectStreamField[] fields) throws InvalidClassException {
        return new ObjectStreamClass(null, name, version, flags, fields, null, null, null, null, null, null);
    }

    final boolean is(int flag) {
        return (flags & flag) != 0;
    }

    final boolean isEnum() {
        return is(ObjectStreamConstants.SC_ENUM);
    }

    final ObjectStreamClass above() {
        return above;
    }

    /** Those of this object, and not a copy. */
    final ObjectStreamField[] fields() {
        return fields;
    }

    /** How many fields come before the first one that is an object. */
    final int primitives() {
        int count = 0;
        while (count < fields.length && fields[count].isPrimitive()) count++;
        return count;
    }

    final void checkRead() throws InvalidClassException {
        if (wrong != null) throw new InvalidClassException(name, wrong);
    }

    final void checkWrite() throws InvalidClassException {
        if (wrongFields != null) throw new InvalidClassException(name, wrongFields);
    }

    /**
     * The number of the field with this name. Its type is `type`, or any that is not primitive
     * if that is Object, or any at all if it is null. Below zero if there is none.
     */
    final int find(String name, Class<?> type) {
        for (int i = 0; i < fields.length; i++) {
            ObjectStreamField field = fields[i];
            if (!field.getName().equals(name)) continue;
            if (type == null || type == Object.class && !field.isPrimitive()) return i;
            if (field.isPrimitive() ? type.isPrimitive() && descriptorOf(type).charAt(0) == field.getTypeCode() : type.isAssignableFrom(field.getType())) return i;
        }
        return -1;
    }

    public String getName() {
        return name;
    }

    public long getSerialVersionUID() {
        return version;
    }

    public Class<?> forClass() {
        return type;
    }

    public ObjectStreamField[] getFields() {
        return fields.length == 0 ? fields : fields.clone();
    }

    public ObjectStreamField getField(String name) {
        int at = find(name, null);
        return at < 0 ? null : fields[at];
    }

    public String toString() {
        return name + ": static final long serialVersionUID = " + version + "L;";
    }
}
