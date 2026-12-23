import java.nio.file.Files;
import java.nio.file.Path;
import jdk.internal.org.objectweb.asm.ClassWriter;
import jdk.internal.org.objectweb.asm.MethodVisitor;
import jdk.internal.org.objectweb.asm.Opcodes;

/** Writes com/example/Ops.class with monitorenter and monitorexit in orders that javac never produces. */
public final class Gen implements Opcodes {
    public static void main(String[] args) throws Exception {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(V17, ACC_PUBLIC | ACC_FINAL | ACC_SUPER, "com/example/Ops", null, "java/lang/Object", null);
        // +0 locks the first argument, -1 unlocks the second one.
        method(cw, "unlocked", "-0");
        method(cw, "crossed", "+0 +1 -0 -1");
        method(cw, "nested", "+0 +1 -1 -0");
        method(cw, "twice", "+0 +0 -0 -0");
        method(cw, "often", "+0 +0 -0 -0 -0");
        method(cw, "manyTimes", "+0 +1 ".repeat(40) + "-0 ".repeat(40) + "-1 ".repeat(40) + "+1 -1 -1");
        // Only the instruction has the object.
        MethodVisitor fresh = cw.visitMethod(ACC_PUBLIC | ACC_STATIC, "fresh", "()V", null, null);
        fresh.visitCode();
        fresh.visitTypeInsn(NEW, "java/lang/Object");
        fresh.visitInsn(DUP);
        fresh.visitMethodInsn(INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        fresh.visitInsn(MONITOREXIT);
        fresh.visitInsn(RETURN);
        fresh.visitMaxs(2, 0);
        fresh.visitEnd();
        // An object can be locked before its constructor runs.
        MethodVisitor m = cw.visitMethod(ACC_PUBLIC | ACC_STATIC, "early", "()Ljava/lang/Object;", null, null);
        m.visitCode();
        m.visitTypeInsn(NEW, "java/lang/Object");
        m.visitInsn(DUP);
        m.visitInsn(DUP);
        m.visitInsn(MONITORENTER);
        m.visitVarInsn(ASTORE, 0);
        m.visitMethodInsn(INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        m.visitVarInsn(ALOAD, 0);
        m.visitInsn(MONITOREXIT);
        m.visitVarInsn(ALOAD, 0);
        m.visitInsn(ARETURN);
        m.visitMaxs(3, 1);
        m.visitEnd();
        cw.visitEnd();
        Path out = Path.of(args[0], "com", "example", "Ops.class");
        Files.createDirectories(out.getParent());
        Files.write(out, cw.toByteArray());
    }

    private static void method(ClassWriter cw, String name, String steps) {
        MethodVisitor m = cw.visitMethod(ACC_PUBLIC | ACC_STATIC, name, "(Ljava/lang/Object;Ljava/lang/Object;)V", null, null);
        m.visitCode();
        for (String step : steps.split(" ")) {
            m.visitVarInsn(ALOAD, step.charAt(1) - '0');
            m.visitInsn(step.charAt(0) == '+' ? MONITORENTER : MONITOREXIT);
        }
        m.visitInsn(RETURN);
        m.visitMaxs(1, 2);
        m.visitEnd();
    }
}
