import java.nio.file.Files;
import java.nio.file.Path;
import jdk.internal.org.objectweb.asm.ClassWriter;
import jdk.internal.org.objectweb.asm.MethodVisitor;
import jdk.internal.org.objectweb.asm.Opcodes;

/**
 * Writes com/example/Ops.class. javac copies a constant field into its users
 * instead of reading it, narrows a value before it stores it, and refuses a
 * name that a superclass and an interface both declare.
 */
public final class Gen implements Opcodes {
    private static final String OPS = "com/example/Ops";

    public static void main(String[] args) throws Exception {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(V17, ACC_PUBLIC | ACC_FINAL | ACC_SUPER, OPS, null, "com/example/Base", new String[] {"com/example/Face"});
        // The values that do not fit are narrowed as putstatic does.
        field(cw, "Z", 3, ILOAD, IRETURN);
        field(cw, "B", 200, ILOAD, IRETURN);
        field(cw, "C", -2, ILOAD, IRETURN);
        field(cw, "S", 40000, ILOAD, IRETURN);
        field(cw, "I", Integer.MIN_VALUE, ILOAD, IRETURN);
        field(cw, "J", Long.MIN_VALUE + 1, LLOAD, LRETURN);
        field(cw, "F", -0.1f, FLOAD, FRETURN);
        field(cw, "D", 1e-310, DLOAD, DRETURN);
        get(cw, "interfaceFirst", "both", "I", IRETURN);
        get(cw, "byDescriptor", "typed", "I", IRETURN);
        cw.visitEnd();
        Path out = Path.of(args[0], "com", "example", "Ops.class");
        Files.createDirectories(out.getParent());
        Files.write(out, cw.toByteArray());
    }

    private static void field(ClassWriter cw, String type, Object value, int load, int ret) {
        cw.visitField(ACC_STATIC, "x" + type, type, null, value).visitEnd();
        get(cw, "get" + type, "x" + type, type, ret);
        // An int argument for the types that are ints on the stack.
        String argument = load == ILOAD ? "I" : type;
        MethodVisitor m = cw.visitMethod(ACC_STATIC, "put" + type, "(" + argument + ")V", null, null);
        m.visitCode();
        m.visitVarInsn(load, 0);
        m.visitFieldInsn(PUTSTATIC, OPS, "x" + type, type);
        m.visitInsn(RETURN);
        m.visitMaxs(2, 2);
        m.visitEnd();
    }

    private static void get(ClassWriter cw, String method, String field, String type, int ret) {
        MethodVisitor m = cw.visitMethod(ACC_STATIC, method, "()" + type, null, null);
        m.visitCode();
        m.visitFieldInsn(GETSTATIC, OPS, field, type);
        m.visitInsn(ret);
        m.visitMaxs(2, 0);
        m.visitEnd();
    }
}
