import java.nio.file.Files;
import java.nio.file.Path;
import jdk.internal.org.objectweb.asm.ClassWriter;
import jdk.internal.org.objectweb.asm.MethodVisitor;
import jdk.internal.org.objectweb.asm.Opcodes;

/** Writes com/example/Source.class. javac refuses a default method that `java.lang.Object` has. */
public final class Gen implements Opcodes {
    public static void main(String[] args) throws Exception {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(V17, ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT, "com/example/Source", null, "java/lang/Object", null);
        MethodVisitor m = cw.visitMethod(ACC_PUBLIC, "hashCode", "()I", null, null);
        m.visitCode();
        m.visitInsn(ICONST_1);
        m.visitInsn(IRETURN);
        m.visitMaxs(1, 1);
        m.visitEnd();
        m = cw.visitMethod(ACC_PUBLIC, "text", "()Ljava/lang/String;", null, null);
        m.visitCode();
        m.visitVarInsn(ALOAD, 0);
        m.visitMethodInsn(INVOKEINTERFACE, "com/example/Source", "toString", "()Ljava/lang/String;", true);
        m.visitInsn(ARETURN);
        m.visitMaxs(1, 1);
        m.visitEnd();
        m = cw.visitMethod(ACC_PUBLIC, "same", "(Ljava/lang/Object;)Z", null, null);
        m.visitCode();
        m.visitVarInsn(ALOAD, 0);
        m.visitVarInsn(ALOAD, 1);
        m.visitMethodInsn(INVOKEINTERFACE, "com/example/Source", "equals", "(Ljava/lang/Object;)Z", true);
        m.visitInsn(IRETURN);
        m.visitMaxs(2, 2);
        m.visitEnd();
        cw.visitEnd();
        Path out = Path.of(args[0], "com", "example", "Source.class");
        Files.createDirectories(out.getParent());
        Files.write(out, cw.toByteArray());
    }
}
