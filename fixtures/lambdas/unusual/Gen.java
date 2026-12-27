import java.nio.file.Files;
import java.nio.file.Path;
import jdk.internal.org.objectweb.asm.ClassWriter;
import jdk.internal.org.objectweb.asm.Handle;
import jdk.internal.org.objectweb.asm.MethodVisitor;
import jdk.internal.org.objectweb.asm.Opcodes;
import jdk.internal.org.objectweb.asm.Type;

/** Writes calls of LambdaMetafactory that javac never writes, or not like this. */
public final class Gen implements Opcodes {
    static final String CASES = "com/example/Cases";
    static final String WIDE = "com/example/Wide";
    static final String NARROW = "com/example/Narrow";
    static final String MARKER = "com/example/Marker";
    static final String OBJECT = "(Ljava/lang/Object;)Ljava/lang/Object;";
    static final String NUMBER = "(Ljava/lang/Integer;)Ljava/lang/Number;";
    static final String INTEGER = "(Ljava/lang/Integer;)Ljava/lang/Integer;";

    static Handle factory(boolean other) {
        return new Handle(H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", other ? "altMetafactory" : "metafactory",
                "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;"
                        + (other ? "[Ljava/lang/Object;)" : "Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)")
                        + "Ljava/lang/invoke/CallSite;",
                false);
    }

    static void make(ClassWriter cw, String name, String site, boolean other, Object... arguments) {
        MethodVisitor m = cw.visitMethod(ACC_STATIC, name, site, null, null);
        m.visitCode();
        int slot = 0;
        for (Type type : Type.getArgumentTypes(site)) {
            m.visitVarInsn(type.getOpcode(ILOAD), slot);
            slot += type.getSize();
        }
        for (int i = 0; i < arguments.length; i++) {
            if (arguments[i] instanceof String text) arguments[i] = text.startsWith("(") ? Type.getMethodType(text) : Type.getObjectType(text);
        }
        m.visitInvokeDynamicInsn("run", site, factory(other), arguments);
        m.visitInsn(ARETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
    }

    static Handle handle(int kind, String owner, String name, String descriptor) {
        return new Handle(kind, owner, name, descriptor, kind == H_INVOKEINTERFACE);
    }

    public static void main(String[] args) throws Exception {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(V17, ACC_SUPER, CASES, null, "java/lang/Object", null);
        MethodVisitor m = cw.visitMethod(0, "<init>", "()V", null, null);
        m.visitCode();
        m.visitVarInsn(ALOAD, 0);
        m.visitMethodInsn(INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        m.visitInsn(RETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        // Older compilers named a private method in this way.
        m = cw.visitMethod(ACC_PRIVATE, "own", INTEGER, null, null);
        m.visitCode();
        m.visitVarInsn(ALOAD, 1);
        m.visitInsn(ARETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();

        Handle twice = handle(H_INVOKESTATIC, "com/example/Main", "twice", INTEGER);
        // The same method, and the bridges of the other names for it.
        make(cw, "plain", "()L" + WIDE + ";", true, OBJECT, twice, INTEGER, 0);
        make(cw, "bridged", "()L" + NARROW + ";", true, INTEGER, twice, INTEGER, 4, 2, OBJECT, NUMBER);
        make(cw, "unbridged", "()Lcom/example/Alone;", true, INTEGER, twice, INTEGER, 4, 0);
        make(cw, "marked", "()L" + NARROW + ";", true, NUMBER, twice, INTEGER, 6, 3, MARKER, NARROW, MARKER, 2, OBJECT, INTEGER);
        make(cw, "text", "()L" + WIDE + ";", false, OBJECT, handle(H_INVOKEVIRTUAL, "java/lang/Object", "toString", "()Ljava/lang/String;"), "(L" + MARKER + ";)Ljava/lang/Object;");
        make(cw, "bound", "(L" + WIDE + ";)L" + WIDE + ";", false, OBJECT, handle(H_INVOKEINTERFACE, WIDE, "run", OBJECT), "(Ljava/lang/String;)Ljava/lang/Object;");
        make(cw, "lower", "(L" + NARROW + ";)L" + WIDE + ";", false, OBJECT, handle(H_INVOKEINTERFACE, WIDE, "run", OBJECT), OBJECT);
        make(cw, "own", "(L" + CASES + ";)L" + WIDE + ";", false, OBJECT, handle(H_INVOKESPECIAL, CASES, "own", INTEGER), INTEGER);
        make(cw, "created", "()L" + WIDE + ";", false, OBJECT, handle(H_NEWINVOKESPECIAL, "java/lang/StringBuilder", "<init>", "(Ljava/lang/String;)V"), "(Ljava/lang/String;)Ljava/lang/CharSequence;");
        cw.visitEnd();
        Path file = Path.of(args[0], CASES + ".class");
        Files.createDirectories(file.getParent());
        Files.write(file, cw.toByteArray());
    }
}
