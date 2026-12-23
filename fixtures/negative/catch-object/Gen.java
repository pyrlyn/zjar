import java.nio.file.Files;
import java.nio.file.Path;
import jdk.internal.org.objectweb.asm.ClassWriter;
import jdk.internal.org.objectweb.asm.Label;
import jdk.internal.org.objectweb.asm.MethodVisitor;
import jdk.internal.org.objectweb.asm.Opcodes;

/** Writes a handler for a class that is no Throwable. */
public final class Gen implements Opcodes {
    public static void main(String[] args) throws Exception {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(V17, ACC_PUBLIC | ACC_SUPER, "com/example/Ops", null, "java/lang/Object", null);
        MethodVisitor m = cw.visitMethod(ACC_PUBLIC | ACC_STATIC, "call", "()I", null, null);
        m.visitCode();
        Label start = new Label(), end = new Label(), handler = new Label();
        m.visitTryCatchBlock(start, end, handler, "com/example/Main");
        m.visitLabel(start);
        m.visitInsn(ICONST_1);
        m.visitInsn(IRETURN);
        m.visitLabel(end);
        m.visitLabel(handler);
        m.visitFrame(F_FULL, 0, null, 1, new Object[] {"com/example/Main"});
        m.visitInsn(POP);
        m.visitInsn(ICONST_2);
        m.visitInsn(IRETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        cw.visitEnd();
        Path out = Path.of(args[0], "com/example/Ops.class");
        Files.createDirectories(out.getParent());
        Files.write(out, cw.toByteArray());
    }
}
