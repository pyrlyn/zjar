import java.nio.file.Files;
import java.nio.file.Path;
import jdk.internal.org.objectweb.asm.ClassWriter;
import jdk.internal.org.objectweb.asm.Label;
import jdk.internal.org.objectweb.asm.MethodVisitor;
import jdk.internal.org.objectweb.asm.Opcodes;

/** Writes com/example/Ops.class: exception tables that javac does not make. */
public final class Gen implements Opcodes {
    private static final String ARITHMETIC = "java/lang/ArithmeticException";
    private static final String NULL = "java/lang/NullPointerException";

    private static ClassWriter cw;

    public static void main(String[] args) throws Exception {
        cw = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        cw.visit(V17, ACC_PUBLIC | ACC_SUPER, "com/example/Ops", null, "java/lang/Object", null);
        again();
        pending();
        order();
        first();
        falls();
        nullThrown();
        merged();
        unused();
        dropped();
        same();
        cw.visitEnd();
        Path out = Path.of(args[0], "com/example/Ops.class");
        Files.createDirectories(out.getParent());
        Files.write(out, cw.toByteArray());
    }

    private static MethodVisitor open(String name, String descriptor) {
        MethodVisitor m = cw.visitMethod(ACC_PUBLIC | ACC_STATIC, name, descriptor, null, null);
        m.visitCode();
        return m;
    }

    private static void close(MethodVisitor m) {
        m.visitInsn(IRETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
    }

    private static void create(MethodVisitor m, String name) {
        m.visitTypeInsn(NEW, name);
        m.visitInsn(DUP);
        m.visitMethodInsn(INVOKESPECIAL, name, "<init>", "()V", false);
    }

    // The handler covers itself: it runs until the division succeeds.
    private static void again() {
        MethodVisitor m = open("again", "(I)I");
        Label start = new Label(), end = new Label();
        m.visitTryCatchBlock(start, end, start, null);
        m.visitInsn(ACONST_NULL);
        m.visitLabel(start);
        m.visitInsn(POP);
        m.visitIincInsn(0, 1);
        m.visitIntInsn(BIPUSH, 60);
        m.visitVarInsn(ILOAD, 0);
        m.visitInsn(IDIV);
        m.visitLabel(end);
        close(m);
    }

    // The stack holds references and wide values when the division throws.
    private static void pending() {
        MethodVisitor m = open("pending", "([II)I");
        Label start = new Label(), end = new Label(), handler = new Label();
        m.visitTryCatchBlock(start, end, handler, ARITHMETIC);
        m.visitVarInsn(ALOAD, 0);
        m.visitInsn(ICONST_3);
        m.visitIntInsn(NEWARRAY, T_LONG);
        m.visitInsn(LCONST_1);
        create(m, "com/example/Main$Box");
        m.visitLabel(start);
        m.visitIntInsn(BIPUSH, 9);
        m.visitVarInsn(ILOAD, 1);
        m.visitInsn(IREM);
        m.visitLabel(end);
        m.visitVarInsn(ISTORE, 1);
        m.visitInsn(POP);
        m.visitInsn(POP2);
        m.visitInsn(ARRAYLENGTH);
        m.visitVarInsn(ILOAD, 1);
        m.visitInsn(IADD);
        m.visitInsn(SWAP);
        m.visitInsn(ARRAYLENGTH);
        m.visitInsn(IADD);
        m.visitInsn(IRETURN);
        m.visitLabel(handler);
        m.visitInsn(POP);
        m.visitIntInsn(BIPUSH, 77);
        close(m);
    }

    // The first entry that matches wins, also if a later one is narrower or
    // covers less.
    private static void order() {
        MethodVisitor m = open("order", "(I)I");
        Label start = new Label(), inner = new Label(), end = new Label();
        Label wide = new Label(), narrow = new Label(), all = new Label(), never = new Label();
        m.visitTryCatchBlock(inner, end, wide, "java/lang/ArrayStoreException");
        m.visitTryCatchBlock(start, end, wide, "java/lang/RuntimeException");
        m.visitTryCatchBlock(inner, end, narrow, ARITHMETIC);
        m.visitTryCatchBlock(inner, end, all, null);
        m.visitTryCatchBlock(inner, end, never, null);
        m.visitLabel(start);
        m.visitInsn(ICONST_1);
        m.visitVarInsn(ILOAD, 0);
        m.visitInsn(IDIV);
        m.visitInsn(POP);
        m.visitLabel(inner);
        m.visitInsn(ICONST_1);
        m.visitVarInsn(ILOAD, 0);
        m.visitInsn(ICONST_1);
        m.visitInsn(ISUB);
        m.visitInsn(IDIV);
        m.visitInsn(POP);
        create(m, "java/lang/Error");
        m.visitInsn(ATHROW);
        m.visitLabel(end);
        catching(m, wide, 1);
        catching(m, narrow, 2);
        catching(m, all, 3);
        m.visitLabel(never);
        m.visitInsn(POP);
        m.visitInsn(ICONST_4);
        close(m);
    }

    private static void catching(MethodVisitor m, Label at, int value) {
        m.visitLabel(at);
        m.visitInsn(POP);
        m.visitIntInsn(BIPUSH, value);
        m.visitInsn(IRETURN);
    }

    // Two handlers for one instruction in the middle of a block.
    private static void first() {
        MethodVisitor m = open("first", "([II)I");
        Label start = new Label(), end = new Label(), one = new Label(), two = new Label();
        m.visitTryCatchBlock(start, end, one, NULL);
        m.visitTryCatchBlock(start, end, two, "java/lang/ArrayIndexOutOfBoundsException");
        m.visitVarInsn(ALOAD, 0);
        m.visitVarInsn(ILOAD, 1);
        m.visitLabel(start);
        m.visitInsn(IALOAD);
        m.visitLabel(end);
        m.visitInsn(IRETURN);
        catching(m, one, 5);
        m.visitLabel(two);
        m.visitInsn(POP);
        m.visitIntInsn(BIPUSH, 6);
        close(m);
    }

    // Code runs into a handler with an exception that nothing has thrown.
    private static void falls() {
        MethodVisitor m = open("falls", "(I)I");
        Label start = new Label(), handler = new Label();
        m.visitTryCatchBlock(start, handler, handler, "java/lang/RuntimeException");
        m.visitLabel(start);
        m.visitIntInsn(BIPUSH, 8);
        m.visitVarInsn(ILOAD, 0);
        m.visitInsn(IDIV);
        m.visitVarInsn(ISTORE, 0);
        create(m, NULL);
        m.visitLabel(handler);
        m.visitTypeInsn(INSTANCEOF, ARITHMETIC);
        m.visitVarInsn(ILOAD, 0);
        m.visitInsn(IADD);
        close(m);
    }

    // athrow of null throws a NullPointerException, here into its own range.
    private static void nullThrown() {
        MethodVisitor m = open("nullThrown", "()I");
        Label start = new Label(), end = new Label(), handler = new Label();
        m.visitTryCatchBlock(start, end, handler, null);
        m.visitLabel(start);
        m.visitInsn(ACONST_NULL);
        m.visitInsn(ATHROW);
        m.visitLabel(end);
        m.visitLabel(handler);
        m.visitTypeInsn(INSTANCEOF, NULL);
        close(m);
    }

    // The thrown value comes from two branches.
    private static void merged() {
        MethodVisitor m = open("merged", "(I)I");
        Label start = new Label(), end = new Label(), handler = new Label(), other = new Label(), join = new Label();
        m.visitTryCatchBlock(start, end, handler, "java/lang/Throwable");
        m.visitLabel(start);
        m.visitVarInsn(ILOAD, 0);
        m.visitJumpInsn(IFEQ, other);
        create(m, NULL);
        m.visitJumpInsn(GOTO, join);
        m.visitLabel(other);
        create(m, ARITHMETIC);
        m.visitLabel(join);
        m.visitInsn(ATHROW);
        m.visitLabel(end);
        m.visitLabel(handler);
        m.visitTypeInsn(INSTANCEOF, ARITHMETIC);
        close(m);
    }

    // Nothing in the range can throw, so the handler never runs.
    private static void unused() {
        MethodVisitor m = open("unused", "(I)I");
        Label start = new Label(), end = new Label(), handler = new Label(), join = new Label();
        m.visitTryCatchBlock(start, end, handler, ARITHMETIC);
        m.visitLabel(start);
        m.visitVarInsn(ILOAD, 0);
        m.visitInsn(ICONST_2);
        m.visitInsn(IDIV);
        m.visitLabel(end);
        m.visitJumpInsn(GOTO, join);
        m.visitLabel(handler);
        m.visitInsn(POP);
        m.visitInsn(ICONST_M1);
        m.visitLabel(join);
        close(m);
    }

    // The local is an array at one place that throws and an int at the other,
    // so the handler has no such local.
    private static void dropped() {
        MethodVisitor m = open("dropped", "(II)I");
        Label start = new Label(), end = new Label(), handler = new Label();
        m.visitTryCatchBlock(start, end, handler, ARITHMETIC);
        m.visitInsn(ICONST_2);
        m.visitIntInsn(NEWARRAY, T_INT);
        m.visitVarInsn(ASTORE, 2);
        m.visitLabel(start);
        m.visitInsn(ICONST_1);
        m.visitVarInsn(ILOAD, 0);
        m.visitInsn(IDIV);
        m.visitVarInsn(ISTORE, 2);
        m.visitInsn(ICONST_1);
        m.visitVarInsn(ILOAD, 1);
        m.visitInsn(IDIV);
        m.visitLabel(end);
        m.visitVarInsn(ILOAD, 2);
        m.visitInsn(IADD);
        m.visitInsn(IRETURN);
        m.visitLabel(handler);
        m.visitVarInsn(ASTORE, 2);
        m.visitIntInsn(BIPUSH, 50);
        close(m);
    }

    // The thrown object is in a local and twice on the stack.
    private static void same() {
        MethodVisitor m = open("same", "()I");
        Label start = new Label(), end = new Label(), handler = new Label();
        m.visitTryCatchBlock(start, end, handler, NULL);
        create(m, NULL);
        m.visitVarInsn(ASTORE, 0);
        m.visitVarInsn(ALOAD, 0);
        m.visitVarInsn(ALOAD, 0);
        m.visitLabel(start);
        m.visitInsn(ATHROW);
        m.visitLabel(end);
        m.visitLabel(handler);
        Label no = new Label();
        m.visitVarInsn(ALOAD, 0);
        m.visitJumpInsn(IF_ACMPNE, no);
        m.visitInsn(ICONST_1);
        m.visitInsn(IRETURN);
        m.visitLabel(no);
        m.visitInsn(ICONST_0);
        close(m);
    }
}
