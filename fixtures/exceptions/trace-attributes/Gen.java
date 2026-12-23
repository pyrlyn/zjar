import java.nio.file.Files;
import java.nio.file.Path;
import jdk.internal.org.objectweb.asm.Attribute;
import jdk.internal.org.objectweb.asm.ByteVector;
import jdk.internal.org.objectweb.asm.ClassWriter;
import jdk.internal.org.objectweb.asm.MethodVisitor;
import jdk.internal.org.objectweb.asm.Opcodes;

/** Writes line numbers and names of source files (JVMS 4.7.10, 4.7.12) that javac never writes. */
public final class Gen implements Opcodes {
    static class Lines extends Attribute {
        final int[] table;

        /** Each entry is where the instructions start and their line. */
        Lines(int... table) {
            super("LineNumberTable");
            this.table = table;
        }

        @Override
        public boolean isCodeAttribute() {
            return true;
        }

        @Override
        protected ByteVector write(ClassWriter cw, byte[] code, int length, int stack, int locals) {
            ByteVector out = new ByteVector().putShort(table.length / 2);
            for (int value : table) out.putShort(value);
            return out;
        }
    }

    static ClassWriter start(String name, String file) {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(V17, ACC_PUBLIC | ACC_FINAL | ACC_SUPER, name, null, "java/lang/Object", null);
        if (file != null) cw.visitSource(file, null);
        return cw;
    }

    /** Divides by zero at 2. ASM writes the attributes last to first. */
    static void method(ClassWriter cw, String name, Lines... attributes) {
        MethodVisitor m = cw.visitMethod(ACC_STATIC | ACC_PUBLIC, name, "()I", null, null);
        m.visitCode();
        m.visitInsn(ICONST_1);
        m.visitInsn(ICONST_0);
        m.visitInsn(IDIV);
        m.visitInsn(NOP);
        m.visitInsn(IRETURN);
        for (Lines lines : attributes) m.visitAttribute(lines);
        m.visitMaxs(2, 0);
        m.visitEnd();
    }

    static void save(ClassWriter cw, Path out, String name) throws Exception {
        cw.visitEnd();
        Path file = out.resolve(name + ".class");
        Files.createDirectories(file.getParent());
        Files.write(file, cw.toByteArray());
    }

    public static void main(String[] args) throws Exception {
        Path out = Path.of(args[0]);
        ClassWriter ops = start("com/example/Ops", "Ops.java");
        method(ops, "none");
        method(ops, "empty", new Lines());
        method(ops, "before", new Lines(0, 5));
        method(ops, "nearest", new Lines(1, 9, 0, 5));
        method(ops, "exact", new Lines(2, 1, 2, 2, 0, 5));
        method(ops, "same", new Lines(1, 5, 1, 6, 0, 7));
        method(ops, "after", new Lines(3, 8, 4, 9));
        method(ops, "zero", new Lines(0, 0));
        method(ops, "zeroLater", new Lines(1, 0));
        method(ops, "zeroTwice", new Lines(0, 0, 1, 5));
        method(ops, "zeroAfter", new Lines(0, 5, 0, 0));
        method(ops, "again", new Lines(0, 5, 0, 5, 1, 9));
        method(ops, "againLater", new Lines(1, 9), new Lines(1, 9), new Lines(2, 10));
        method(ops, "againElsewhere", new Lines(0, 5, 1, 5, 0, 5, 2, 9));
        method(ops, "large", new Lines(0, 40000));
        method(ops, "largest", new Lines(2, 65535));
        method(ops, "two", new Lines(0, 5), new Lines(1, 7));
        method(ops, "twoTurned", new Lines(1, 7), new Lines(0, 5));
        method(ops, "twoSame", new Lines(1, 7), new Lines(1, 8));
        method(ops, "twoExact", new Lines(2, 7), new Lines(2, 8));
        method(ops, "with \"space\" \u00e9\ud83d\ude00", new Lines(0, 5));
        save(ops, out, "com/example/Ops");
        int number = 0;
        for (String file : new String[] {null, "", "\u00e9\ud83d\ude00\"\\.java", "dir/Name.java"}) {
            String name = "com/example/File" + number++;
            ClassWriter cw = start(name, file);
            method(cw, "none");
            method(cw, "line", new Lines(0, 5));
            save(cw, out, name);
        }
        ClassWriter calls = start("com/example/Calls", "Calls.java");
        MethodVisitor m = calls.visitMethod(ACC_STATIC | ACC_PUBLIC, "special", "()I", null, null);
        m.visitCode();
        m.visitMethodInsn(INVOKESTATIC, "com/example/Ops", "with \"space\" \u00e9\ud83d\ude00", "()I", false);
        m.visitInsn(IRETURN);
        m.visitMaxs(1, 0);
        m.visitEnd();
        save(calls, out, "com/example/Calls");
    }
}
