import java.nio.file.Files;
import java.nio.file.Path;
import jdk.internal.org.objectweb.asm.ClassWriter;
import jdk.internal.org.objectweb.asm.Label;
import jdk.internal.org.objectweb.asm.MethodVisitor;
import jdk.internal.org.objectweb.asm.Opcodes;

/**
 * Writes com/example/Ops.class. Its methods keep a new string where javac never
 * does while the constructor has not run.
 */
public final class Gen implements Opcodes {
    private static final String STRING = "java/lang/String";

    public static void main(String[] args) throws Exception {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(V17, ACC_PUBLIC | ACC_FINAL | ACC_SUPER, "com/example/Ops", null, "java/lang/Object", null);
        // Two locals, and a stack slot with a long below it.
        MethodVisitor m = start(cw, "everywhere", "(Ljava/lang/String;)Ljava/lang/String;");
        m.visitLdcInsn(7L);
        create(m);
        m.visitInsn(DUP);
        m.visitInsn(DUP);
        m.visitVarInsn(ASTORE, 1);
        m.visitVarInsn(ASTORE, 3);
        m.visitVarInsn(ALOAD, 3);
        m.visitInsn(SWAP);
        m.visitVarInsn(ALOAD, 0);
        construct(m);
        m.visitVarInsn(ALOAD, 1);
        concat(m);
        m.visitVarInsn(ALOAD, 3);
        concat(m);
        m.visitVarInsn(ASTORE, 0);
        m.visitInsn(POP2);
        m.visitVarInsn(ALOAD, 0);
        end(m, ARETURN, 6, 4);
        // Only a local. A second string is made between.
        m = start(cw, "local", "(Ljava/lang/String;)Ljava/lang/String;");
        create(m);
        m.visitVarInsn(ASTORE, 1);
        create(m);
        m.visitInsn(DUP);
        m.visitVarInsn(ALOAD, 0);
        construct(m);
        m.visitVarInsn(ASTORE, 2);
        m.visitVarInsn(ALOAD, 1);
        m.visitVarInsn(ALOAD, 2);
        construct(m);
        m.visitVarInsn(ALOAD, 1);
        end(m, ARETURN, 3, 3);
        // Nothing keeps it.
        m = start(cw, "lost", "(Ljava/lang/String;)I");
        create(m);
        m.visitVarInsn(ALOAD, 0);
        construct(m);
        m.visitInsn(ICONST_5);
        end(m, IRETURN, 2, 1);
        // Never constructed.
        m = start(cw, "abandoned", "(Ljava/lang/String;)I");
        create(m);
        m.visitVarInsn(ASTORE, 1);
        create(m);
        m.visitInsn(POP);
        m.visitInsn(ICONST_3);
        end(m, IRETURN, 1, 2);
        // The code branches before the constructor.
        m = start(cw, "branch", "(ILjava/lang/String;Ljava/lang/String;)Ljava/lang/String;");
        Label at = new Label(), other = new Label(), join = new Label();
        m.visitLabel(at);
        create(m);
        m.visitInsn(DUP);
        m.visitVarInsn(ASTORE, 3);
        m.visitVarInsn(ILOAD, 0);
        m.visitJumpInsn(IFEQ, other);
        m.visitVarInsn(ALOAD, 1);
        m.visitJumpInsn(GOTO, join);
        m.visitLabel(other);
        m.visitFrame(F_FULL, 4, new Object[] {INTEGER, STRING, STRING, at}, 1, new Object[] {at});
        m.visitVarInsn(ALOAD, 2);
        m.visitLabel(join);
        m.visitFrame(F_FULL, 4, new Object[] {INTEGER, STRING, STRING, at}, 2, new Object[] {at, STRING});
        construct(m);
        m.visitVarInsn(ALOAD, 3);
        end(m, ARETURN, 2, 4);
        // The constructor throws while a local has the object.
        m = start(cw, "caught", "(Ljava/lang/String;)Ljava/lang/String;");
        Label from = new Label(), to = new Label(), handler = new Label();
        m.visitTryCatchBlock(from, to, handler, "java/lang/NullPointerException");
        create(m);
        m.visitVarInsn(ASTORE, 1);
        m.visitLabel(from);
        m.visitVarInsn(ALOAD, 1);
        m.visitVarInsn(ALOAD, 0);
        construct(m);
        m.visitLabel(to);
        m.visitVarInsn(ALOAD, 1);
        m.visitInsn(ARETURN);
        m.visitLabel(handler);
        m.visitFrame(F_FULL, 1, new Object[] {STRING}, 1, new Object[] {"java/lang/NullPointerException"});
        m.visitMethodInsn(INVOKEVIRTUAL, "java/lang/Throwable", "getMessage", "()Ljava/lang/String;", false);
        end(m, ARETURN, 2, 2);
        cw.visitEnd();
        Path out = Path.of(args[0], "com", "example", "Ops.class");
        Files.createDirectories(out.getParent());
        Files.write(out, cw.toByteArray());
    }

    private static MethodVisitor start(ClassWriter cw, String name, String descriptor) {
        MethodVisitor m = cw.visitMethod(ACC_PUBLIC | ACC_STATIC, name, descriptor, null, null);
        m.visitCode();
        return m;
    }

    private static void create(MethodVisitor m) {
        m.visitTypeInsn(NEW, STRING);
    }

    private static void construct(MethodVisitor m) {
        m.visitMethodInsn(INVOKESPECIAL, STRING, "<init>", "(Ljava/lang/String;)V", false);
    }

    private static void concat(MethodVisitor m) {
        m.visitMethodInsn(INVOKEVIRTUAL, STRING, "concat", "(Ljava/lang/String;)Ljava/lang/String;", false);
    }

    private static void end(MethodVisitor m, int result, int stack, int locals) {
        m.visitInsn(result);
        m.visitMaxs(stack, locals);
        m.visitEnd();
    }
}
