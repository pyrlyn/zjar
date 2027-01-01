import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Writes a class with `invokedynamic` and `ldc` instructions that javac does not make. */
public final class Gen {
    record Type(String name) { }
    record MethodType(String descriptor) { }
    record Handle(int kind, String of, String name, String descriptor, boolean isInterface) { }
    record Dynamic(Handle bootstrap, String name, String descriptor, Object... arguments) { }

    interface Body {
        void write(DataOutputStream out) throws IOException;
    }

    final String name;
    final ByteArrayOutputStream pool = new ByteArrayOutputStream();
    final DataOutputStream constants = new DataOutputStream(pool);
    final Map<String, Integer> known = new HashMap<>();
    final List<byte[]> bootstraps = new ArrayList<>();
    final List<byte[]> methods = new ArrayList<>();
    int count = 1;

    Gen(String name) {
        this.name = name;
    }

    int add(int tag, int slots, String key, Body body) throws IOException {
        Integer found = known.get(tag + key);
        if (found != null) return found;
        constants.writeByte(tag);
        body.write(constants);
        known.put(tag + key, count);
        count += slots;
        return count - slots;
    }

    int utf8(String text) throws IOException {
        return add(1, 1, text, out -> out.writeUTF(text));
    }

    int named(int tag, String text) throws IOException {
        int at = utf8(text);
        return add(tag, 1, text, out -> out.writeShort(at));
    }

    int pair(int tag, int a, int b) throws IOException {
        return add(tag, 1, a + "," + b, out -> {
            out.writeShort(a);
            out.writeShort(b);
        });
    }

    int constant(Object o) throws IOException {
        if (o instanceof Integer i) return add(3, 1, "" + i, out -> out.writeInt(i));
        if (o instanceof Float f) return add(4, 1, "" + f, out -> out.writeFloat(f));
        if (o instanceof Long l) return add(5, 2, "" + l, out -> out.writeLong(l));
        if (o instanceof Double d) return add(6, 2, "" + d, out -> out.writeDouble(d));
        if (o instanceof String s) return named(8, s);
        if (o instanceof Type t) return named(7, t.name);
        if (o instanceof MethodType t) return named(16, t.descriptor);
        if (o instanceof Handle h) {
            int ref = pair(h.kind < 5 ? 9 : h.isInterface ? 11 : 10, named(7, h.of), pair(12, utf8(h.name), utf8(h.descriptor)));
            return add(15, 1, h.kind + "," + ref, out -> {
                out.writeByte(h.kind);
                out.writeShort(ref);
            });
        }
        return dynamic(17, (Dynamic) o);
    }

    int dynamic(int tag, Dynamic d) throws IOException {
        int signature = pair(12, utf8(d.name), utf8(d.descriptor));
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeShort(constant(d.bootstrap));
        out.writeShort(d.arguments.length);
        for (Object one : d.arguments) out.writeShort(constant(one));
        bootstraps.add(bytes.toByteArray());
        return pair(tag, bootstraps.size() - 1, signature);
    }

    static int kind(char c) {
        return "ZBCSI".indexOf(c) >= 0 ? 0 : c == 'J' ? 1 : c == 'F' ? 2 : c == 'D' ? 3 : 4;
    }

    void method(String name, String descriptor, Body body) throws IOException {
        ByteArrayOutputStream code = new ByteArrayOutputStream();
        body.write(new DataOutputStream(code));
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeShort(9);
        out.writeShort(utf8(name));
        out.writeShort(utf8(descriptor));
        out.writeShort(1);
        out.writeShort(utf8("Code"));
        out.writeInt(12 + code.size());
        out.writeShort(20);
        out.writeShort(20);
        out.writeInt(code.size());
        out.write(code.toByteArray());
        out.writeShort(0);
        out.writeShort(0);
        methods.add(bytes.toByteArray());
    }

    /** A method with this descriptor that makes the call so many times, and gives what the last one does. */
    void call(String name, String descriptor, int times, Dynamic site) throws IOException {
        int at = dynamic(18, site);
        char result = descriptor.charAt(descriptor.indexOf(')') + 1);
        method(name, descriptor, out -> {
            for (int n = 0; n < times; n++) {
                if (n > 0 && result != 'V') out.writeByte(kind(result) % 2 == 1 ? 0x58 : 0x57);
                int slot = 0;
                for (int i = 1; descriptor.charAt(i) != ')'; i++) {
                    char c = descriptor.charAt(i);
                    while (descriptor.charAt(i) == '[') i++;
                    if (descriptor.charAt(i) == 'L') i = descriptor.indexOf(';', i);
                    out.writeByte(0x15 + kind(c));
                    out.writeByte(slot);
                    slot += kind(c) % 2 + 1;
                }
                out.writeByte(0xba);
                out.writeShort(at);
                out.writeShort(0);
            }
            out.writeByte(result == 'V' ? 0xb1 : 0xac + kind(result));
        });
    }

    void call(String name, Dynamic site) throws IOException {
        call(name, site.descriptor, 1, site);
    }

    void load(String name, String result, Object o) throws IOException {
        int at = constant(o);
        int kind = kind(result.charAt(0));
        method(name, "()" + result, out -> {
            out.writeByte(kind % 2 == 1 ? 0x14 : 0x13);
            out.writeShort(at);
            out.writeByte(0xac + kind);
        });
    }

    void write(Path classes) throws IOException {
        int own = named(7, name);
        int above = named(7, "java/lang/Object");
        int attribute = utf8("BootstrapMethods");
        Path file = classes.resolve(name + ".class");
        Files.createDirectories(file.getParent());
        try (DataOutputStream out = new DataOutputStream(Files.newOutputStream(file))) {
            out.writeInt(0xCAFEBABE);
            out.writeInt(61);
            out.writeShort(count);
            out.write(pool.toByteArray());
            out.writeShort(0x21);
            out.writeShort(own);
            out.writeShort(above);
            out.writeInt(0);
            out.writeShort(methods.size());
            for (byte[] one : methods) out.write(one);
            out.writeShort(1);
            out.writeShort(attribute);
            out.writeInt(2 + bootstraps.stream().mapToInt(one -> one.length).sum());
            out.writeShort(bootstraps.size());
            for (byte[] one : bootstraps) out.write(one);
        }
    }

    static final String LOOKUP = "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;";
    static final String SITE = "Ljava/lang/invoke/CallSite;";
    static final String MT = "Ljava/lang/invoke/MethodType;";
    static final String CB = "java/lang/invoke/ConstantBootstraps";
    static String MAIN = "com/example/Main";

    static Handle bsm(String name, String more) {
        return new Handle(6, MAIN, name, LOOKUP + MT + more + ")" + SITE, false);
    }

    static Handle cb(String name, String more) {
        return new Handle(6, CB, name, LOOKUP + "Ljava/lang/Class;" + more, false);
    }

    public static void main(String[] args) throws IOException {
        Gen g = new Gen("com/example/Sites");
        g.call("plain", new Dynamic(bsm("find", ""), "add", "(II)I"));
        g.call("twice", "(II)I", 2, new Dynamic(bsm("find", ""), "add", "(II)I"));
        g.call("wide", new Dynamic(bsm("find", ""), "wide", "(JDLjava/lang/String;F)D"));
        g.call("nothing", new Dynamic(bsm("find", ""), "nothing", "(Ljava/lang/Object;)V"));
        g.call("arrays", new Dynamic(bsm("find", ""), "arrays", "([I[[Ljava/lang/String;)[I"));
        g.call("small", new Dynamic(bsm("find", ""), "small", "(BSCZ)C"));
        Dynamic seven = new Dynamic(new Handle(6, MAIN, "seven", LOOKUP + "Ljava/lang/Class;)I", false), "seven", "I");
        g.call("many", new Dynamic(bsm("many", "[Ljava/lang/Object;"), "x", "()Ljava/lang/String;", 1, 2L, 3f, 4d, "five", new Type("java/lang/String"), new Type("[I"), new MethodType("(I)J"), new Handle(6, MAIN, "add", "(II)I", false), seven));
        g.call("none", new Dynamic(bsm("many", "[Ljava/lang/Object;"), "x", "()Ljava/lang/String;"));
        g.call("typed", new Dynamic(bsm("typed", "IJLjava/lang/Object;[I"), "x", "()Ljava/lang/String;", 1, 2L, 3, 4, 5));
        g.call("widened", new Dynamic(bsm("typed", "IJLjava/lang/Object;[I"), "x", "()Ljava/lang/String;", 1, 2, "o"));
        g.call("badType", new Dynamic(bsm("typed", "IJLjava/lang/Object;[I"), "x", "()Ljava/lang/String;", "s", 2, "o"));
        g.call("badCount", new Dynamic(bsm("typed", "IJLjava/lang/Object;[I"), "x", "()Ljava/lang/String;", 1));
        g.call("fixedCount", new Dynamic(bsm("find", ""), "add", "(II)I", 1));
        for (String how : new String[] {"checked", "unchecked", "error", "nul", "wrong", "linkage", "bme"}) g.call(how, new Dynamic(bsm("bad", "Ljava/lang/String;"), "x", "()I", how));
        g.call("object", new Dynamic(new Handle(6, MAIN, "object", "([Ljava/lang/Object;)Ljava/lang/Object;", false), "x", "()I"));
        g.call("objectSite", new Dynamic(new Handle(6, MAIN, "objectSite", "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", false), "x", "()I"));
        g.call("made", new Dynamic(new Handle(8, "com/example/Main$Made", "<init>", LOOKUP + MT + ")V", false), "x", "()I"));
        g.call("changing", new Dynamic(bsm("changing", ""), "x", "()I"));
        g.call("throwing", new Dynamic(bsm("find", ""), "throwing", "(I)V"));
        g.call("missing", new Dynamic(bsm("many", "[Ljava/lang/Object;"), "x", "()Ljava/lang/String;", new Handle(6, MAIN, "noSuch", "(II)I", false)));
        g.call("hidden", new Dynamic(bsm("many", "[Ljava/lang/Object;"), "x", "()Ljava/lang/String;", new Handle(6, MAIN, "hid", "()I", false)));
        g.call("notStatic", new Dynamic(bsm("many", "[Ljava/lang/Object;"), "x", "()Ljava/lang/String;", new Handle(5, MAIN, "add", "(II)I", false)));
        g.call("hiddenBsm", new Dynamic(bsm("hidden", ""), "x", "()I"));
        g.call("noBsm", new Dynamic(bsm("noBsm", ""), "x", "()I"));
        g.call("inArray", new Dynamic(new Handle(6, MAIN, "inArray", "([Ljava/lang/Object;)" + SITE, false), "x", "()Ljava/lang/String;", 1, "b"));

        Handle join = new Handle(6, "java/lang/invoke/StringConcatFactory", "makeConcatWithConstants", LOOKUP + MT + "Ljava/lang/String;[Ljava/lang/Object;)" + SITE, false);
        g.call("join", new Dynamic(join, "x", "(I)Ljava/lang/String;", "\1-\2-\2-\2-\2", 1, 2L, new Type("java/lang/String"), seven));
        g.call("joinCount", new Dynamic(join, "x", "(I)Ljava/lang/String;", "\1\1"));
        g.call("joinResult", new Dynamic(join, "x", "(I)I", "\1"));
        g.call("joinAll", new Dynamic(new Handle(6, "java/lang/invoke/StringConcatFactory", "makeConcat", LOOKUP + MT + ")" + SITE, false), "x", "(IJLjava/lang/String;)Ljava/lang/String;"));
        g.load("c0", "I", seven);
        g.load("c1", "I", seven);
        g.load("c2", "I", new Dynamic(new Handle(6, MAIN, "seven", LOOKUP + "Ljava/lang/Class;)I", false), "seven2", "I"));
        g.load("cLong", "J", new Dynamic(new Handle(6, MAIN, "big", LOOKUP + "Ljava/lang/Class;)J", false), "l", "J"));
        g.load("cDouble", "D", new Dynamic(new Handle(6, MAIN, "big", LOOKUP + "Ljava/lang/Class;)J", false), "d", "D"));
        g.load("cByte", "B", new Dynamic(new Handle(6, MAIN, "any", LOOKUP + "Ljava/lang/Class;[Ljava/lang/Object;)Ljava/lang/Object;", false), "byte", "B"));
        g.load("cBad", "I", new Dynamic(new Handle(6, MAIN, "any", LOOKUP + "Ljava/lang/Class;[Ljava/lang/Object;)Ljava/lang/Object;", false), "bad", "I"));
        g.load("cNullText", "Ljava/lang/String;", new Dynamic(new Handle(6, MAIN, "any", LOOKUP + "Ljava/lang/Class;[Ljava/lang/Object;)Ljava/lang/Object;", false), "null", "Ljava/lang/String;"));
        g.load("cBadText", "Ljava/lang/String;", new Dynamic(new Handle(6, MAIN, "any", LOOKUP + "Ljava/lang/Class;[Ljava/lang/Object;)Ljava/lang/Object;", false), "bad2", "Ljava/lang/String;"));
        g.load("cThrows", "Ljava/lang/String;", new Dynamic(new Handle(6, MAIN, "any", LOOKUP + "Ljava/lang/Class;[Ljava/lang/Object;)Ljava/lang/Object;", false), "throws", "Ljava/lang/String;"));
        g.load("cError", "Ljava/lang/String;", new Dynamic(new Handle(6, MAIN, "any", LOOKUP + "Ljava/lang/Class;[Ljava/lang/Object;)Ljava/lang/Object;", false), "error", "Ljava/lang/String;"));
        g.load("cObject", "Ljava/lang/Object;", new Dynamic(new Handle(6, MAIN, "any", LOOKUP + "Ljava/lang/Class;[Ljava/lang/Object;)Ljava/lang/Object;", false), "args", "Ljava/lang/Object;", 1, "two", seven));

        g.load("bNull", "Ljava/lang/Object;", new Dynamic(cb("nullConstant", ")Ljava/lang/Object;"), "x", "Ljava/lang/Object;"));
        g.load("bPrimitive", "Ljava/lang/Class;", new Dynamic(cb("primitiveClass", ")Ljava/lang/Class;"), "J", "Ljava/lang/Class;"));
        g.load("bEnum", "Lcom/example/Main$Color;", new Dynamic(cb("enumConstant", ")Ljava/lang/Enum;"), "RED", "Lcom/example/Main$Color;"));
        g.load("bEnumBad", "Lcom/example/Main$Color;", new Dynamic(cb("enumConstant", ")Ljava/lang/Enum;"), "PINK", "Lcom/example/Main$Color;"));
        g.load("bStatic", "I", new Dynamic(cb("getStaticFinal", "Ljava/lang/Class;)Ljava/lang/Object;"), "N", "I", new Type(MAIN)));
        g.load("bStaticOwn", "Lcom/example/Main$Color;", new Dynamic(cb("getStaticFinal", ")Ljava/lang/Object;"), "BLUE", "Lcom/example/Main$Color;"));
        g.load("bStaticNot", "I", new Dynamic(cb("getStaticFinal", "Ljava/lang/Class;)Ljava/lang/Object;"), "count", "I", new Type(MAIN)));
        g.load("bInvoke", "I", new Dynamic(cb("invoke", "Ljava/lang/invoke/MethodHandle;[Ljava/lang/Object;)Ljava/lang/Object;"), "x", "I", new Handle(6, MAIN, "add", "(II)I", false), 3, 4));
        g.load("bArray", "Ljava/lang/invoke/VarHandle;", new Dynamic(cb("arrayVarHandle", "Ljava/lang/Class;)Ljava/lang/invoke/VarHandle;"), "x", "Ljava/lang/invoke/VarHandle;", new Type("[I")));
        g.load("bField", "Ljava/lang/invoke/VarHandle;", new Dynamic(cb("staticFieldVarHandle", "Ljava/lang/Class;Ljava/lang/Class;)Ljava/lang/invoke/VarHandle;"), "count", "Ljava/lang/invoke/VarHandle;", new Type(MAIN), new Dynamic(cb("primitiveClass", ")Ljava/lang/Class;"), "I", "Ljava/lang/Class;")));
        g.load("bCast", "B", new Dynamic(cb("explicitCast", "Ljava/lang/Object;)Ljava/lang/Object;"), "x", "B", 300));

        String handle = "Ljava/lang/invoke/MethodHandle;";
        g.load("hStatic", handle, new Handle(6, MAIN, "add", "(II)I", false));
        g.load("hStatic2", handle, new Handle(6, MAIN, "add", "(II)I", false));
        g.load("hVirtual", handle, new Handle(5, "java/lang/String", "length", "()I", false));
        g.load("hInterface", handle, new Handle(9, "java/lang/CharSequence", "length", "()I", true));
        g.load("hNew", handle, new Handle(8, "java/lang/StringBuilder", "<init>", "(Ljava/lang/String;)V", false));
        g.load("hGet", handle, new Handle(1, "com/example/Main$Made", "field", "I", false));
        g.load("hPut", handle, new Handle(3, "com/example/Main$Made", "field", "I", false));
        g.load("hGetStatic", handle, new Handle(2, MAIN, "count", "I", false));
        g.load("hPutStatic", handle, new Handle(4, MAIN, "count", "I", false));
        g.load("hVarargs", handle, new Handle(6, MAIN, "object", "([Ljava/lang/Object;)Ljava/lang/Object;", false));
        g.load("hMissing", handle, new Handle(6, MAIN, "noSuch", "()V", false));
        g.load("hNoField", handle, new Handle(2, MAIN, "noField", "I", false));
        g.load("hHidden", handle, new Handle(6, MAIN, "hid", "()I", false));
        g.load("fStaticNot", handle, new Handle(2, "com/example/Main$Made", "field", "I", false));
        g.load("fInstanceNot", handle, new Handle(1, MAIN, "count", "I", false));
        g.load("fFinal", handle, new Handle(4, MAIN, "N", "I", false));
        g.load("fFinalOwn", handle, new Handle(3, "com/example/Main$Made", "fixed", "I", false));
        g.load("fHidden", handle, new Handle(2, MAIN, "hiddenField", "I", false));
        g.load("mSpecial", handle, new Handle(7, "java/lang/Object", "toString", "()Ljava/lang/String;", false));
        g.load("mSpecialBad", handle, new Handle(7, "java/lang/String", "length", "()I", false));
        g.load("mAbstract", handle, new Handle(8, "java/lang/Number", "<init>", "()V", false));
        g.load("mProtected", handle, new Handle(5, "java/lang/Object", "clone", "()Ljava/lang/Object;", false));
        g.load("mHiddenNew", handle, new Handle(8, "com/example/Main$Made", "<init>", "(I)V", false));
        g.load("mExact", handle, new Handle(5, "java/lang/invoke/MethodHandle", "invokeExact", "(II)I", false));
        g.load("mPlain", handle, new Handle(5, "java/lang/invoke/MethodHandle", "invoke", "(SB)J", false));
        g.load("mVar", handle, new Handle(5, "java/lang/invoke/VarHandle", "get", "([II)I", false));
        g.load("mClone", handle, new Handle(5, "[I", "clone", "()Ljava/lang/Object;", false));
        g.load("tInt", MT, new MethodType("(II)I"));
        g.load("tInt2", MT, new MethodType("(II)I"));
        g.load("tMore", MT, new MethodType("(Ljava/lang/String;[[JD)V"));
        g.write(Path.of(args[0]));
    }
}
