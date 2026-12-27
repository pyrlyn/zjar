import java.nio.file.Files;
import java.nio.file.Path;
import jdk.internal.org.objectweb.asm.ClassWriter;
import jdk.internal.org.objectweb.asm.MethodVisitor;
import jdk.internal.org.objectweb.asm.Opcodes;

/** Writes classes whose InnerClasses and EnclosingMethod attributes (JVMS 4.7.6, 4.7.7) javac never writes. */
public final class Gen implements Opcodes {
    static final String OPS = "com/example/Ops";
    static final String[] NAMES = {"Said", "Unsaid", "Hidden", "Both", "Nameless", "Outerless", "Secret"};
    static Path out;

    static void save(ClassWriter cw, String name) throws Exception {
        cw.visitEnd();
        Path file = out.resolve(name + ".class");
        Files.createDirectories(file.getParent());
        Files.write(file, cw.toByteArray());
    }

    static void entry(ClassWriter cw, String name) {
        int flags = switch (name) {
            case "Said", "Secret" -> ACC_STATIC | ACC_ENUM;
            case "Hidden" -> ACC_STATIC | ACC_SYNTHETIC;
            default -> ACC_STATIC;
        };
        cw.visitInnerClass(OPS + "$" + name, name.equals("Outerless") ? null : OPS, name.equals("Nameless") ? null : name, flags);
    }

    public static void main(String[] args) throws Exception {
        out = Path.of(args[0]);
        ClassWriter ops = new ClassWriter(0);
        ops.visit(V17, ACC_PUBLIC | ACC_FINAL | ACC_SUPER, OPS, null, "java/lang/Object", null);
        for (String name : NAMES) entry(ops, name);
        MethodVisitor m = ops.visitMethod(ACC_STATIC, "all", "()[Ljava/lang/Class;", null, null);
        m.visitCode();
        m.visitIntInsn(BIPUSH, NAMES.length);
        m.visitTypeInsn(ANEWARRAY, "java/lang/Class");
        for (int i = 0; i < NAMES.length; i++) {
            m.visitInsn(DUP);
            m.visitIntInsn(BIPUSH, i);
            m.visitLdcInsn(jdk.internal.org.objectweb.asm.Type.getObjectType(OPS + "$" + NAMES[i]));
            m.visitInsn(AASTORE);
        }
        m.visitInsn(ARETURN);
        m.visitMaxs(4, 0);
        m.visitEnd();
        m = ops.visitMethod(ACC_STATIC, "orphan", "()Ljava/lang/Class;", null, null);
        m.visitCode();
        m.visitLdcInsn(jdk.internal.org.objectweb.asm.Type.getObjectType("com/example/Orphan"));
        m.visitInsn(ARETURN);
        m.visitMaxs(1, 0);
        m.visitEnd();
        save(ops, OPS);

        // No class file has its outer class.
        ClassWriter orphan = new ClassWriter(0);
        orphan.visit(V17, ACC_SUPER, "com/example/Orphan", null, "java/lang/Object", null);
        orphan.visitInnerClass("com/example/Orphan", "com/example/Gone", "Orphan", ACC_PROTECTED | ACC_STATIC);
        save(orphan, "com/example/Orphan");

        for (String name : NAMES) {
            ClassWriter cw = new ClassWriter(0);
            boolean isEnum = name.equals("Said") || name.equals("Unsaid") || name.equals("Secret");
            // Only one of the class and its entry says what the class is.
            int flags = ACC_FINAL | ACC_SUPER | (name.equals("Unsaid") ? ACC_ENUM | ACC_SYNTHETIC : 0);
            cw.visit(V17, flags, OPS + "$" + name, null, isEnum ? "java/lang/Enum" : "java/lang/Object", null);
            if (name.equals("Both")) cw.visitOuterClass(OPS, null, null);
            // The entry of another class comes first.
            entry(cw, name.equals("Said") ? "Hidden" : "Said");
            if (!name.equals("Said")) entry(cw, name);
            else entry(cw, "Said");
            if (name.equals("Secret")) {
                String type = "[L" + OPS + "$Secret;";
                MethodVisitor values = cw.visitMethod(ACC_PRIVATE | ACC_STATIC, "values", "()" + type, null, null);
                values.visitCode();
                values.visitInsn(ICONST_0);
                values.visitTypeInsn(ANEWARRAY, OPS + "$Secret");
                values.visitInsn(ARETURN);
                values.visitMaxs(1, 0);
                values.visitEnd();
            }
            save(cw, OPS + "$" + name);
        }
    }
}
