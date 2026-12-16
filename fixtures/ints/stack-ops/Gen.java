import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import jdk.internal.org.objectweb.asm.ClassWriter;
import jdk.internal.org.objectweb.asm.Label;
import jdk.internal.org.objectweb.asm.MethodVisitor;
import jdk.internal.org.objectweb.asm.Opcodes;

/** Writes com/example/Ops.class with stack forms and encodings that javac rarely emits. */
public final class Gen implements Opcodes {
    private static ClassWriter cw;

    public static void main(String[] args) throws Exception {
        cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(V17, ACC_PUBLIC | ACC_FINAL | ACC_SUPER, "com/example/Ops", null, "java/lang/Object", null);
        op("pop", POP, 3);
        op("pop2", POP2, 2);
        op("dup", DUP, 5);
        op("dupX1", DUP_X1, 5);
        op("dupX2", DUP_X2, 5);
        op("dup2", DUP2, 6);
        op("dup2X1", DUP2_X1, 6);
        op("dup2X2", DUP2_X2, 6);
        op("swap", SWAP, 4);
        rawResult("rawByte", "(I)B");
        rawResult("rawChar", "(I)C");
        rawResult("rawShort", "(I)S");
        rawResult("rawBoolean", "(I)Z");
        receiver();
        loop();
        longOp("pop2Long", POP2, "JJ", "J");
        longOp("dup2Long", DUP2, "J", "JJ");
        longOp("dupX2Long", DUP_X2, "JI", "IJI");
        longOp("dup2X1Long", DUP2_X1, "IJ", "JIJ");
        longOp("dup2X2IntInt", DUP2_X2, "JII", "IIJII");
        longOp("dup2X2IntLong", DUP2_X2, "IIJ", "JIIJ");
        longOp("dup2X2Long", DUP2_X2, "JJ", "JJJ");
        rawLcmp();
        jumps();
        constants();
        longSlots();
        boolean skipZero = args.length == 2 && args[1].equals("--skip-zero");
        increments("increments", new int[] {255, 256},
                new int[] {-32768, -129, -128, -1, 0, 1, 127, 128, 32767}, skipZero);
        increments("highIncrements", new int[] {32767, 32768, 65534}, new int[] {-32768, 32767}, false);
        cw.visitEnd();
        Path out = Path.of(args[0], "com", "example", "Ops.class");
        Files.createDirectories(out.getParent());
        Files.write(out, cw.toByteArray());
    }

    private static MethodVisitor begin(String name, String desc) {
        MethodVisitor m = cw.visitMethod(ACC_PUBLIC | ACC_STATIC, name, desc, null, null);
        m.visitCode();
        return m;
    }

    private static void end(MethodVisitor m) {
        m.visitMaxs(0, 0);
        m.visitEnd();
    }

    /** Pushes four arguments, runs one instruction and folds what is left, so that the order shows. */
    private static void op(String name, int opcode, int left) {
        MethodVisitor m = begin(name, "(IIII)I");
        for (int i = 0; i < 4; i++) {
            m.visitVarInsn(ILOAD, i);
        }
        m.visitInsn(opcode);
        for (int i = 1; i < left; i++) {
            m.visitIntInsn(BIPUSH, 31);
            m.visitInsn(IMUL);
            m.visitInsn(IADD);
        }
        m.visitInsn(IRETURN);
        end(m);
    }

    /** The same for the forms with long values; `before` and `after` are the types on the stack. */
    private static void longOp(String name, int opcode, String before, String after) {
        MethodVisitor m = begin(name, "(" + before + ")J");
        int slot = 0;
        for (char type : before.toCharArray()) {
            m.visitVarInsn(type == 'J' ? LLOAD : ILOAD, slot);
            slot += type == 'J' ? 2 : 1;
        }
        m.visitInsn(opcode);
        // Takes the values off the stack from the top: r = r * 31 + value.
        m.visitInsn(after.endsWith("J") ? NOP : I2L);
        m.visitVarInsn(LSTORE, slot);
        for (int i = after.length() - 2; i >= 0; i--) {
            m.visitInsn(after.charAt(i) == 'J' ? NOP : I2L);
            m.visitVarInsn(LLOAD, slot);
            m.visitLdcInsn(31L);
            m.visitInsn(LMUL);
            m.visitInsn(LADD);
            m.visitVarInsn(LSTORE, slot);
        }
        m.visitVarInsn(LLOAD, slot);
        m.visitInsn(LRETURN);
        end(m);
    }

    /** Returns an int as a narrower type without a conversion: ireturn itself narrows it. */
    private static void rawResult(String name, String desc) {
        MethodVisitor m = begin(name, desc);
        m.visitVarInsn(ILOAD, 0);
        m.visitInsn(IRETURN);
        end(m);
    }

    /** The PrintStream goes through dup, swap and pop too. */
    private static void receiver() {
        MethodVisitor m = begin("printTwice", "(I)V");
        m.visitVarInsn(ILOAD, 0);
        m.visitFieldInsn(GETSTATIC, "java/lang/System", "out", "Ljava/io/PrintStream;");
        m.visitInsn(DUP_X1);
        m.visitInsn(SWAP);
        m.visitMethodInsn(INVOKEVIRTUAL, "java/io/PrintStream", "println", "(I)V", false);
        m.visitInsn(DUP);
        m.visitVarInsn(ILOAD, 0);
        m.visitInsn(INEG);
        m.visitMethodInsn(INVOKEVIRTUAL, "java/io/PrintStream", "println", "(I)V", false);
        m.visitInsn(POP);
        m.visitInsn(RETURN);
        end(m);
    }

    /** Return the comparison itself. A branch would only observe its sign. */
    private static void rawLcmp() {
        MethodVisitor m = begin("rawLcmp", "(JJ)I");
        m.visitVarInsn(LLOAD, 0);
        m.visitVarInsn(LLOAD, 2);
        m.visitInsn(LCMP);
        m.visitInsn(IRETURN);
        end(m);
    }

    /** Take both jump widths with a live int. Falling through changes the result. */
    private static void jumps() {
        MethodVisitor m = begin("jumps", "(I)I");
        Label twice = new Label();
        Label back = new Label();
        Label finish = new Label();
        m.visitVarInsn(ILOAD, 0);
        m.visitJumpInsn(0xc8, twice); // goto_w
        m.visitLabel(finish);
        m.visitFrame(F_SAME1, 0, null, 1, new Object[] {INTEGER});
        m.visitIntInsn(BIPUSH, 7);
        m.visitInsn(ISUB);
        // Both goto_w displacements must exceed the signed short range.
        for (int i = 0; i < 32768; i++) m.visitInsn(NOP);
        m.visitInsn(IRETURN);
        m.visitLabel(back);
        m.visitFrame(F_SAME1, 0, null, 1, new Object[] {INTEGER});
        m.visitJumpInsn(0xc8, finish); // goto_w
        m.visitLabel(twice);
        m.visitFrame(F_SAME1, 0, null, 1, new Object[] {INTEGER});
        m.visitInsn(ICONST_2);
        m.visitInsn(IMUL);
        m.visitJumpInsn(GOTO, back);
        end(m);
    }

    /** Move a live long across overlapping slot pairs and into the last legal pair. */
    private static void longSlots() {
        MethodVisitor m = begin("longSlots", "(J)J");
        m.visitVarInsn(LLOAD, 0);
        for (int slot : new int[] {255, 256, 32767, 32768, 65533}) {
            m.visitInsn(LCONST_1);
            m.visitInsn(LADD);
            m.visitVarInsn(LSTORE, slot);
            m.visitVarInsn(LLOAD, slot);
        }
        m.visitVarInsn(LLOAD, 0);
        m.visitInsn(LADD);
        m.visitInsn(LRETURN);
        end(m);
    }

    /** Restart from the input and print each result so opposite increments cannot cancel. */
    private static void increments(String name, int[] slots, int[] deltas, boolean skipZero) {
        MethodVisitor m = begin(name, "(I)V");
        for (int slot : slots) {
            for (int delta : deltas) {
                m.visitVarInsn(ILOAD, 0);
                m.visitVarInsn(ISTORE, slot);
                if (skipZero && slot == 256 && delta == 0) {
                    // Control: MAX skips just this no-op. MIN still executes it.
                    Label print = new Label();
                    m.visitVarInsn(ILOAD, 0);
                    m.visitJumpInsn(IFGE, print);
                    m.visitIincInsn(slot, delta);
                    m.visitLabel(print);
                    Object[] locals = new Object[slot + 1];
                    Arrays.fill(locals, TOP);
                    locals[0] = locals[slot] = INTEGER;
                    m.visitFrame(F_FULL, locals.length, locals, 0, null);
                } else {
                    m.visitIincInsn(slot, delta);
                }
                m.visitFieldInsn(GETSTATIC, "java/lang/System", "out", "Ljava/io/PrintStream;");
                m.visitVarInsn(ILOAD, slot);
                m.visitMethodInsn(INVOKEVIRTUAL, "java/io/PrintStream", "println", "(I)V", false);
            }
        }
        m.visitInsn(RETURN);
        end(m);
    }

    /** Feed every short int constant and both pool index widths into the result. */
    private static void constants() {
        MethodVisitor m = begin("constants", "(I)I");
        m.visitVarInsn(ILOAD, 0);
        for (int op = ICONST_M1; op <= ICONST_5; op++) {
            m.visitIntInsn(BIPUSH, 31);
            m.visitInsn(IMUL);
            m.visitInsn(op);
            m.visitInsn(IADD);
        }
        m.visitIntInsn(SIPUSH, -12345);
        m.visitInsn(IXOR);
        m.visitLdcInsn(0x76543210);
        m.visitInsn(IADD);
        // Force the next integer past constant-pool index 255 (ldc_w).
        for (int i = 0; i < 256; i++) cw.newConst(i);
        m.visitLdcInsn(0x89abcdef);
        m.visitInsn(IXOR);
        m.visitInsn(IRETURN);
        end(m);
    }

    /** Fibonacci numbers that live only on the stack while the loop runs. */
    private static void loop() {
        MethodVisitor m = begin("stackLoop", "(I)I");
        Label head = new Label();
        m.visitInsn(ICONST_0);
        m.visitInsn(ICONST_1);
        m.visitLabel(head);
        m.visitFrame(F_FULL, 1, new Object[] {INTEGER}, 2, new Object[] {INTEGER, INTEGER});
        m.visitInsn(DUP_X1);
        m.visitInsn(IADD);
        m.visitIincInsn(0, -1);
        m.visitVarInsn(ILOAD, 0);
        m.visitJumpInsn(IFGT, head);
        m.visitInsn(SWAP);
        m.visitInsn(POP);
        m.visitInsn(IRETURN);
        end(m);
    }
}
