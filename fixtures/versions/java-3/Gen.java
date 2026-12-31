import java.nio.file.Files;
import java.nio.file.Path;
import jdk.internal.org.objectweb.asm.ClassWriter;
import jdk.internal.org.objectweb.asm.Label;
import jdk.internal.org.objectweb.asm.MethodVisitor;
import jdk.internal.org.objectweb.asm.Opcodes;

/** Writes com/example/Finally.class with subroutines, as javac compiled `finally` before Java 6. */
public final class Gen implements Opcodes {
    static final String MAIN = "com/example/Main";

    public static void main(String[] args) throws Exception {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(V1_3, ACC_PUBLIC | ACC_FINAL | ACC_SUPER, "com/example/Finally", null, "java/lang/Object", null);
        cw.visitSource("Finally.java", null);

        // try { return work(n); } finally { say("one"); }
        MethodVisitor m = start(cw, "one", "(I)I");
        Label from = new Label(), to = new Label(), any = new Label(), body = new Label();
        m.visitTryCatchBlock(from, to, any, null);
        m.visitLabel(from);
        line(m, 10);
        m.visitVarInsn(ILOAD, 0);
        work(m);
        m.visitVarInsn(ISTORE, 1);
        m.visitJumpInsn(JSR, body);
        m.visitVarInsn(ILOAD, 1);
        m.visitInsn(IRETURN);
        m.visitLabel(to);
        m.visitLabel(any);
        m.visitVarInsn(ASTORE, 2);
        m.visitJumpInsn(JSR, body);
        m.visitVarInsn(ALOAD, 2);
        m.visitInsn(ATHROW);
        m.visitLabel(body);
        m.visitVarInsn(ASTORE, 3);
        line(m, 12);
        say(m, "one");
        m.visitVarInsn(RET, 3);
        end(m, 2, 4);

        // Two of them in each other: the inner one is called from the outer
        // try, and the outer one also runs for what the inner one throws. Both
        // have a loop, a switch and a handler of their own.
        MethodVisitor n = start(cw, "two", "(I)I");
        Label outerFrom = new Label(), outerTo = new Label(), outerAny = new Label(), outer = new Label();
        Label innerFrom = new Label(), innerTo = new Label(), innerAny = new Label(), inner = new Label();
        n.visitTryCatchBlock(innerFrom, innerTo, innerAny, null);
        Label quietFrom = new Label(), quietTo = new Label(), quiet = new Label(), out = new Label();
        n.visitTryCatchBlock(quietFrom, quietTo, quiet, "java/lang/IllegalStateException");
        n.visitTryCatchBlock(outerFrom, outerTo, outerAny, null);
        n.visitLabel(outerFrom);
        n.visitLabel(innerFrom);
        line(n, 20);
        n.visitVarInsn(ILOAD, 0);
        work(n);
        n.visitVarInsn(ISTORE, 1);
        n.visitJumpInsn(JSR, inner);
        n.visitJumpInsn(JSR, outer);
        n.visitVarInsn(ILOAD, 1);
        n.visitInsn(IRETURN);
        n.visitLabel(innerTo);
        n.visitLabel(innerAny);
        n.visitVarInsn(ASTORE, 2);
        n.visitJumpInsn(JSR, inner);
        n.visitVarInsn(ALOAD, 2);
        n.visitInsn(ATHROW);
        n.visitLabel(inner);
        n.visitVarInsn(ASTORE, 3);
        line(n, 23);
        say(n, "inner");
        n.visitVarInsn(ILOAD, 0);
        n.visitIntInsn(BIPUSH, 6);
        Label leave = new Label();
        n.visitJumpInsn(IF_ICMPNE, leave);
        n.visitVarInsn(ILOAD, 0);
        n.visitInsn(INEG);
        work(n);
        n.visitInsn(POP);
        n.visitLabel(leave);
        n.visitVarInsn(RET, 3);
        n.visitLabel(outerTo);
        n.visitLabel(outerAny);
        n.visitVarInsn(ASTORE, 4);
        n.visitJumpInsn(JSR, outer);
        n.visitVarInsn(ALOAD, 4);
        n.visitInsn(ATHROW);
        n.visitLabel(outer);
        n.visitVarInsn(ASTORE, 5);
        n.visitInsn(ICONST_2);
        n.visitVarInsn(ISTORE, 6);
        Label again = new Label();
        n.visitLabel(again);
        line(n, 26);
        say(n, "outer");
        Label a = new Label(), b = new Label();
        n.visitVarInsn(ILOAD, 6);
        n.visitTableSwitchInsn(1, 2, b, a, b);
        n.visitLabel(a);
        n.visitLabel(quietFrom);
        n.visitVarInsn(ILOAD, 0);
        n.visitInsn(ICONST_4);
        n.visitInsn(ISUB);
        work(n);
        n.visitInsn(POP);
        n.visitLabel(quietTo);
        n.visitJumpInsn(GOTO, out);
        n.visitLabel(quiet);
        n.visitMethodInsn(INVOKEVIRTUAL, "java/lang/IllegalStateException", "getMessage", "()Ljava/lang/String;", false);
        n.visitMethodInsn(INVOKESTATIC, MAIN, "say", "(Ljava/lang/String;)V", false);
        n.visitJumpInsn(GOTO, out);
        n.visitLabel(b);
        n.visitIincInsn(6, -1);
        n.visitVarInsn(ILOAD, 6);
        n.visitLookupSwitchInsn(out, new int[] {1}, new Label[] {again});
        n.visitLabel(out);
        n.visitVarInsn(RET, 5);
        end(n, 2, 7);

        // `break` in finally: the subroutine leaves the loop with no ret, so
        // the code after the loop runs for it too.
        MethodVisitor l = start(cw, "left", "(I)I");
        Label round = new Label(), roundTo = new Label(), roundAny = new Label(), last = new Label(), done = new Label();
        l.visitTryCatchBlock(round, roundTo, roundAny, null);
        l.visitInsn(ICONST_0);
        l.visitVarInsn(ISTORE, 1);
        l.visitLabel(round);
        l.visitVarInsn(ILOAD, 0);
        l.visitVarInsn(ILOAD, 1);
        l.visitInsn(IADD);
        work(l);
        l.visitInsn(POP);
        l.visitJumpInsn(JSR, last);
        l.visitJumpInsn(GOTO, round);
        l.visitLabel(roundTo);
        l.visitLabel(roundAny);
        l.visitVarInsn(ASTORE, 2);
        l.visitJumpInsn(JSR, last);
        l.visitVarInsn(ALOAD, 2);
        l.visitInsn(ATHROW);
        l.visitLabel(last);
        l.visitVarInsn(ASTORE, 3);
        say(l, "round");
        l.visitIincInsn(1, 1);
        l.visitVarInsn(ILOAD, 1);
        l.visitInsn(ICONST_3);
        l.visitJumpInsn(IF_ICMPGE, done);
        l.visitVarInsn(RET, 3);
        l.visitLabel(done);
        say(l, "done");
        l.visitVarInsn(ILOAD, 1);
        l.visitInsn(IRETURN);
        end(l, 2, 4);

        // A local that the subroutine does not use has another type at each
        // call, and one subroutine calls the other. Each call leaves a value
        // under the address on the stack.
        MethodVisitor t = start(cw, "types", "(Z)Ljava/lang/String;");
        Label second = new Label(), first = new Label(), next = new Label(), no = new Label();
        t.visitVarInsn(ILOAD, 0);
        t.visitJumpInsn(IFEQ, no);
        t.visitLdcInsn("text");
        t.visitVarInsn(ASTORE, 1);
        t.visitLdcInsn("under");
        t.visitJumpInsn(JSR, first);
        t.visitVarInsn(ALOAD, 1);
        t.visitMethodInsn(INVOKEVIRTUAL, "java/lang/String", "concat", "(Ljava/lang/String;)Ljava/lang/String;", false);
        t.visitInsn(ARETURN);
        t.visitLabel(no);
        t.visitLdcInsn(2.5);
        t.visitVarInsn(DSTORE, 1);
        t.visitLdcInsn("below");
        t.visitJumpInsn(JSR, first);
        t.visitInsn(POP);
        t.visitVarInsn(DLOAD, 1);
        t.visitMethodInsn(INVOKESTATIC, "java/lang/String", "valueOf", "(D)Ljava/lang/String;", false);
        t.visitInsn(ARETURN);
        t.visitLabel(first);
        t.visitVarInsn(ASTORE, 3);
        t.visitJumpInsn(JSR, second);
        t.visitVarInsn(RET, 3);
        t.visitLabel(second);
        // An address can go through the stack.
        t.visitInsn(DUP);
        t.visitVarInsn(ASTORE, 5);
        t.visitVarInsn(ASTORE, 4);
        say(t, "second");
        t.visitLabel(next);
        t.visitVarInsn(RET, 5);
        end(t, 4, 6);

        // An object that waits for its constructor while a subroutine runs,
        // and a subroutine that is never left.
        MethodVisitor c = start(cw, "made", "(Z)Ljava/lang/Object;");
        Label sub = new Label(), never = new Label();
        c.visitTypeInsn(NEW, "java/lang/StringBuffer");
        c.visitInsn(DUP);
        c.visitVarInsn(ASTORE, 2);
        c.visitVarInsn(ASTORE, 3);
        c.visitJumpInsn(JSR, sub);
        c.visitVarInsn(ALOAD, 3);
        c.visitVarInsn(ALOAD, 2);
        c.visitLdcInsn("made");
        c.visitMethodInsn(INVOKESPECIAL, "java/lang/StringBuffer", "<init>", "(Ljava/lang/String;)V", false);
        c.visitVarInsn(ILOAD, 0);
        Label ok = new Label();
        c.visitJumpInsn(IFNE, ok);
        c.visitJumpInsn(JSR, never);
        c.visitInsn(NOP);
        c.visitLabel(ok);
        c.visitInsn(ARETURN);
        c.visitLabel(sub);
        c.visitVarInsn(ASTORE, 1);
        say(c, "sub");
        c.visitVarInsn(RET, 1);
        c.visitLabel(never);
        c.visitInsn(POP);
        c.visitInsn(ARETURN);
        // Code that never runs may break most rules.
        c.visitInsn(IADD);
        c.visitVarInsn(RET, 1);
        end(c, 4, 4);

        cw.visitEnd();
        Path directory = Files.createDirectories(Path.of(args[0], "com", "example"));
        Files.write(directory.resolve("Finally.class"), cw.toByteArray());

        // Java 1.1 has fewer rules for flags. An initializer is static without saying so, an
        // interface need not be abstract, and one named so with an argument is
        // no initializer.
        ClassWriter old = new ClassWriter(0);
        old.visit(V1_1, ACC_PUBLIC | ACC_INTERFACE | ACC_SUPER, "com/example/First", null, "java/lang/Object", null);
        old.visitField(ACC_PUBLIC | ACC_STATIC | ACC_FINAL, "TEXT", "Ljava/lang/String;", null, null).visitEnd();
        MethodVisitor i = old.visitMethod(0, "<clinit>", "()V", null, null);
        i.visitCode();
        i.visitLdcInsn("from the initializer");
        i.visitFieldInsn(PUTSTATIC, "com/example/First", "TEXT", "Ljava/lang/String;");
        i.visitInsn(RETURN);
        end(i, 1, 0);
        i = old.visitMethod(0, "<clinit>", "(I)V", null, null);
        i.visitCode();
        i.visitInsn(RETURN);
        end(i, 0, 1);
        old.visitMethod(ACC_PUBLIC | ACC_ABSTRACT | ACC_SYNCHRONIZED | ACC_STRICT, "later", "()V", null, null).visitEnd();
        old.visitEnd();
        Files.write(directory.resolve("First.class"), old.toByteArray());
    }

    static MethodVisitor start(ClassWriter cw, String name, String descriptor) {
        MethodVisitor m = cw.visitMethod(ACC_PUBLIC | ACC_STATIC, name, descriptor, null, null);
        m.visitCode();
        return m;
    }

    static void end(MethodVisitor m, int stack, int locals) {
        m.visitMaxs(stack, locals);
        m.visitEnd();
    }

    static void line(MethodVisitor m, int number) {
        Label here = new Label();
        m.visitLabel(here);
        m.visitLineNumber(number, here);
    }

    static void work(MethodVisitor m) {
        m.visitMethodInsn(INVOKESTATIC, MAIN, "work", "(I)I", false);
    }

    static void say(MethodVisitor m, String text) {
        m.visitLdcInsn(text);
        m.visitMethodInsn(INVOKESTATIC, MAIN, "say", "(Ljava/lang/String;)V", false);
    }
}
