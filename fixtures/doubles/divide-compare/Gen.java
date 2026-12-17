import java.nio.file.Files;
import java.nio.file.Path;
import jdk.internal.org.objectweb.asm.ClassWriter;
import jdk.internal.org.objectweb.asm.MethodVisitor;
import jdk.internal.org.objectweb.asm.Opcodes;

/**
 * Writes com/example/Ops.class with comparisons that return their result. javac
 * always branches on it, which only shows the sign.
 */
public final class Gen implements Opcodes {
    public static void main(String[] args) throws Exception {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(V17, ACC_PUBLIC | ACC_FINAL | ACC_SUPER, "com/example/Ops", null, "java/lang/Object", null);
        raw(cw, "rawDcmpl", DCMPL);
        raw(cw, "rawDcmpg", DCMPG);
        cw.visitEnd();
        Path out = Path.of(args[0], "com", "example", "Ops.class");
        Files.createDirectories(out.getParent());
        Files.write(out, cw.toByteArray());
    }

    private static void raw(ClassWriter cw, String name, int opcode) {
        MethodVisitor m = cw.visitMethod(ACC_PUBLIC | ACC_STATIC, name, "(DD)I", null, null);
        m.visitCode();
        m.visitVarInsn(DLOAD, 0);
        m.visitVarInsn(DLOAD, 2);
        m.visitInsn(opcode);
        m.visitInsn(IRETURN);
        m.visitMaxs(4, 4);
        m.visitEnd();
    }
}
