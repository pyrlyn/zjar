import java.nio.file.Files;
import java.nio.file.Path;
import jdk.internal.org.objectweb.asm.ClassWriter;
import jdk.internal.org.objectweb.asm.Label;
import jdk.internal.org.objectweb.asm.MethodVisitor;
import jdk.internal.org.objectweb.asm.Opcodes;

/**
 * Writes com/example/Ops.class. javac narrows a value before it stores it in
 * an array of a narrow type, uses local 256 and later only in huge methods,
 * and does not compare System.out.
 */
public final class Gen implements Opcodes {
    private static final String OPS = "com/example/Ops";

    public static void main(String[] args) throws Exception {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(V17, ACC_PUBLIC | ACC_FINAL | ACC_SUPER, OPS, null, "java/lang/Object", null);
        element(cw, "Z", T_BOOLEAN, BASTORE, BALOAD);
        element(cw, "B", T_BYTE, BASTORE, BALOAD);
        element(cw, "C", T_CHAR, CASTORE, CALOAD);
        element(cw, "S", T_SHORT, SASTORE, SALOAD);
        wideLocals(cw);
        compareOut(cw);
        cw.visitEnd();
        Path out = Path.of(args[0], "com", "example", "Ops.class");
        Files.createDirectories(out.getParent());
        Files.write(out, cw.toByteArray());
    }

    /** a = new T[3]; a[1] = x; return a[0] + 31 * (a[1] + 31 * a[2]), without narrowing x. */
    private static void element(ClassWriter cw, String type, int code, int store, int load) {
        MethodVisitor m = cw.visitMethod(ACC_STATIC, "store" + type, "(I)I", null, null);
        m.visitCode();
        m.visitInsn(ICONST_3);
        m.visitIntInsn(NEWARRAY, code);
        m.visitVarInsn(ASTORE, 1);
        m.visitVarInsn(ALOAD, 1);
        m.visitInsn(ICONST_1);
        m.visitVarInsn(ILOAD, 0);
        m.visitInsn(store);
        for (int i = 0; i < 3; i++) {
            m.visitVarInsn(ALOAD, 1);
            m.visitInsn(ICONST_0 + i);
            m.visitInsn(load);
        }
        for (int i = 0; i < 2; i++) {
            m.visitIntInsn(BIPUSH, 31);
            m.visitInsn(IMUL);
            m.visitInsn(IADD);
        }
        m.visitInsn(IRETURN);
        m.visitMaxs(4, 2);
        m.visitEnd();
    }

    private static void wideLocals(ClassWriter cw) {
        MethodVisitor m = cw.visitMethod(ACC_STATIC, "wideLocals", "(I)I", null, null);
        m.visitCode();
        m.visitVarInsn(ILOAD, 0);
        m.visitIntInsn(NEWARRAY, T_LONG);
        m.visitVarInsn(ASTORE, 256);
        m.visitVarInsn(ALOAD, 256);
        m.visitInsn(ARRAYLENGTH);
        m.visitInsn(IRETURN);
        m.visitMaxs(1, 257);
        m.visitEnd();
    }

    /** A frame calls System.out an Object. It is not null and equal to itself. */
    private static void compareOut(ClassWriter cw) {
        MethodVisitor m = cw.visitMethod(ACC_STATIC, "compareOut", "()I", null, null);
        m.visitCode();
        m.visitFieldInsn(GETSTATIC, "java/lang/System", "out", "Ljava/io/PrintStream;");
        Label merge = new Label();
        m.visitJumpInsn(GOTO, merge);
        m.visitLabel(merge);
        m.visitFrame(F_NEW, 0, null, 1, new Object[] {"java/lang/Object"});
        m.visitInsn(DUP);
        m.visitVarInsn(ASTORE, 0);
        m.visitVarInsn(ALOAD, 0);
        Label different = new Label();
        m.visitJumpInsn(IF_ACMPNE, different);
        m.visitVarInsn(ALOAD, 0);
        m.visitJumpInsn(IFNULL, different);
        m.visitInsn(ICONST_1);
        m.visitInsn(IRETURN);
        m.visitLabel(different);
        m.visitFrame(F_NEW, 1, new Object[] {"java/lang/Object"}, 0, null);
        m.visitInsn(ICONST_0);
        m.visitInsn(IRETURN);
        m.visitMaxs(2, 1);
        m.visitEnd();
    }
}
