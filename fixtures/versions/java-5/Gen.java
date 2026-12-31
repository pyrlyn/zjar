import java.nio.file.Files;
import java.nio.file.Path;
import jdk.internal.org.objectweb.asm.ClassWriter;
import jdk.internal.org.objectweb.asm.Label;
import jdk.internal.org.objectweb.asm.MethodVisitor;
import jdk.internal.org.objectweb.asm.Opcodes;

/** Writes com/example/Meet.class, where paths meet with different types and no cast helps, as compilers of the time wrote it. */
public final class Gen implements Opcodes {
    static final String NAMED = "com/example/Named", LEFT = "com/example/Left", RIGHT = "com/example/Right", OTHER = "com/example/Other", BASE = "com/example/Base";

    public static void main(String[] args) throws Exception {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(V1_5, ACC_PUBLIC | ACC_FINAL | ACC_SUPER, "com/example/Meet", null, BASE, null);

        // Named: neither class has a superclass with the interface.
        MethodVisitor m = start(cw, "one", "(Z)Ljava/lang/String;");
        either(m, () -> make(m, LEFT), () -> make(m, RIGHT));
        name(m);
        end(m, ARETURN, 2, 1);

        // Three classes, two of them with a common superclass, in a local.
        MethodVisitor t = start(cw, "three", "(ZZ)Ljava/lang/String;");
        either(t, () -> make(t, LEFT), () -> {
            t.visitVarInsn(ILOAD, 1);
            choose(t, () -> make(t, RIGHT), () -> make(t, OTHER));
        });
        t.visitVarInsn(ASTORE, 2);
        t.visitVarInsn(ALOAD, 2);
        t.visitTypeInsn(CHECKCAST, "java/lang/Object");
        t.visitInsn(POP);
        t.visitVarInsn(ALOAD, 2);
        name(t);
        end(t, ARETURN, 2, 3);

        // The local has another class from the second round on, and a field and
        // a method of the common superclass are used.
        MethodVisitor l = start(cw, "loop", "(I)Ljava/lang/String;");
        make(l, RIGHT);
        l.visitVarInsn(ASTORE, 1);
        l.visitLdcInsn("");
        l.visitVarInsn(ASTORE, 2);
        Label again = new Label();
        l.visitLabel(again);
        l.visitVarInsn(ALOAD, 2);
        l.visitVarInsn(ALOAD, 1);
        name(l);
        l.visitMethodInsn(INVOKEVIRTUAL, "java/lang/String", "concat", "(Ljava/lang/String;)Ljava/lang/String;", false);
        l.visitVarInsn(ALOAD, 1);
        l.visitFieldInsn(GETFIELD, BASE, "text", "Ljava/lang/String;");
        l.visitMethodInsn(INVOKEVIRTUAL, "java/lang/String", "concat", "(Ljava/lang/String;)Ljava/lang/String;", false);
        l.visitVarInsn(ASTORE, 2);
        make(l, OTHER);
        l.visitVarInsn(ASTORE, 1);
        l.visitIincInsn(0, -1);
        l.visitVarInsn(ILOAD, 0);
        l.visitJumpInsn(IFGT, again);
        l.visitVarInsn(ALOAD, 2);
        end(l, ARETURN, 2, 3);

        // Arrays of two classes: their elements, their length and a store.
        MethodVisitor a = start(cw, "arrays", "(Z[Ljava/lang/String;[Ljava/lang/Integer;)I");
        either(a, () -> a.visitVarInsn(ALOAD, 1), () -> a.visitVarInsn(ALOAD, 2));
        a.visitVarInsn(ASTORE, 3);
        a.visitVarInsn(ALOAD, 3);
        a.visitInsn(ICONST_0);
        a.visitVarInsn(ALOAD, 3);
        a.visitInsn(ICONST_1);
        a.visitInsn(AALOAD);
        a.visitInsn(AASTORE);
        a.visitVarInsn(ALOAD, 3);
        a.visitInsn(ICONST_0);
        a.visitInsn(AALOAD);
        a.visitVarInsn(ALOAD, 3);
        a.visitInsn(ICONST_1);
        a.visitInsn(AALOAD);
        a.visitMethodInsn(INVOKEINTERFACE, "java/lang/Comparable", "compareTo", "(Ljava/lang/Object;)I", true);
        a.visitVarInsn(ALOAD, 3);
        a.visitInsn(ARRAYLENGTH);
        a.visitInsn(IADD);
        end(a, IRETURN, 4, 4);

        // Nothing but an object is known of these, and one local has an int, a
        // long and a reference before it is written again.
        MethodVisitor o = start(cw, "object", "(I)Ljava/lang/Object;");
        Label second = new Label(), third = new Label(), done = new Label();
        o.visitVarInsn(ILOAD, 0);
        o.visitTableSwitchInsn(1, 2, third, second, third);
        o.visitInsn(NOP);
        o.visitInsn(ATHROW);
        o.visitLabel(second);
        o.visitInsn(ICONST_3);
        o.visitInsn(DUP);
        o.visitVarInsn(ISTORE, 1);
        o.visitIntInsn(NEWARRAY, T_LONG);
        o.visitJumpInsn(GOTO, done);
        o.visitLabel(third);
        o.visitInsn(LCONST_1);
        o.visitVarInsn(LSTORE, 1);
        make(o, LEFT);
        o.visitLabel(done);
        o.visitInsn(ACONST_NULL);
        o.visitVarInsn(ASTORE, 1);
        end(o, ARETURN, 2, 3);

        // null on one path, and an exception of one of two kinds in a handler.
        MethodVisitor c = start(cw, "caught", "([Ljava/lang/Object;I)Ljava/lang/Object;");
        Label from = new Label(), middle = new Label(), to = new Label(), first = new Label(), other = new Label(), both = new Label();
        c.visitTryCatchBlock(from, to, first, "java/lang/ArrayIndexOutOfBoundsException");
        c.visitTryCatchBlock(from, to, other, "java/lang/NullPointerException");
        c.visitLabel(from);
        c.visitInsn(ACONST_NULL);
        c.visitVarInsn(ASTORE, 2);
        c.visitVarInsn(ALOAD, 0);
        c.visitVarInsn(ILOAD, 1);
        c.visitInsn(AALOAD);
        c.visitVarInsn(ASTORE, 2);
        c.visitLabel(middle);
        c.visitVarInsn(ALOAD, 2);
        c.visitMethodInsn(INVOKEVIRTUAL, "java/lang/Object", "hashCode", "()I", false);
        c.visitInsn(POP);
        c.visitLabel(to);
        c.visitVarInsn(ALOAD, 2);
        c.visitInsn(ARETURN);
        c.visitLabel(first);
        c.visitVarInsn(ASTORE, 3);
        c.visitJumpInsn(GOTO, both);
        c.visitLabel(other);
        c.visitVarInsn(ASTORE, 3);
        c.visitLabel(both);
        c.visitVarInsn(ALOAD, 3);
        c.visitMethodInsn(INVOKEVIRTUAL, "java/lang/RuntimeException", "getMessage", "()Ljava/lang/String;", false);
        end(c, ARETURN, 2, 4);

        // What the superclass gets depends on the argument, and `this` waits.
        MethodVisitor i = cw.visitMethod(ACC_PUBLIC, "<init>", "(Z)V", null, null);
        i.visitCode();
        i.visitVarInsn(ALOAD, 0);
        i.visitVarInsn(ILOAD, 1);
        choose(i, () -> i.visitLdcInsn("yes"), () -> i.visitInsn(ACONST_NULL));
        i.visitMethodInsn(INVOKESPECIAL, BASE, "<init>", "(Ljava/lang/String;)V", false);
        end(i, RETURN, 2, 2);

        cw.visitEnd();
        Path out = Path.of(args[0], "com", "example", "Meet.class");
        Files.createDirectories(out.getParent());
        Files.write(out, cw.toByteArray());
    }

    static MethodVisitor start(ClassWriter cw, String name, String descriptor) {
        MethodVisitor m = cw.visitMethod(ACC_PUBLIC | ACC_STATIC, name, descriptor, null, null);
        m.visitCode();
        return m;
    }

    static void end(MethodVisitor m, int result, int stack, int locals) {
        m.visitInsn(result);
        m.visitMaxs(stack, locals);
        m.visitEnd();
    }

    static void either(MethodVisitor m, Runnable yes, Runnable no) {
        m.visitVarInsn(ILOAD, 0);
        choose(m, yes, no);
    }

    static void choose(MethodVisitor m, Runnable yes, Runnable no) {
        Label other = new Label(), end = new Label();
        m.visitJumpInsn(IFEQ, other);
        yes.run();
        m.visitJumpInsn(GOTO, end);
        m.visitLabel(other);
        no.run();
        m.visitLabel(end);
    }

    static void make(MethodVisitor m, String name) {
        m.visitTypeInsn(NEW, name);
        m.visitInsn(DUP);
        m.visitMethodInsn(INVOKESPECIAL, name, "<init>", "()V", false);
    }

    static void name(MethodVisitor m) {
        m.visitMethodInsn(INVOKEINTERFACE, NAMED, "name", "()Ljava/lang/String;", true);
    }
}
