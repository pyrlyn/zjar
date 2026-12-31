import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import jdk.internal.org.objectweb.asm.AnnotationVisitor;
import jdk.internal.org.objectweb.asm.ClassReader;
import jdk.internal.org.objectweb.asm.ClassVisitor;
import jdk.internal.org.objectweb.asm.FieldVisitor;
import jdk.internal.org.objectweb.asm.MethodVisitor;
import jdk.internal.org.objectweb.asm.Opcodes;

/**
 * Compares the public classes in src/library.jar with those of the Java that runs this. What a
 * program can see must be there too, with the same modifiers. Methods may be missing, as zjar
 * refuses a call of one, but not if the class inherits another version of it: then the program
 * would run that one. A program can also read the generic types, and the annotations of annotation
 * types. Those types of the classes in src/library.zig are in src/signatures.txt.
 */
public final class LibraryApi {
    private static final int SEEN = Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED;
    private static final int COMPARED = SEEN | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL | Opcodes.ACC_ABSTRACT | Opcodes.ACC_INTERFACE | Opcodes.ACC_VOLATILE | Opcodes.ACC_TRANSIENT;
    /** What src/library.zig has of java.lang.Object, without the final methods. */
    private static final List<String> OF_OBJECT = List.of("clone()Ljava/lang/Object;", "equals(Ljava/lang/Object;)Z", "hashCode()I", "toString()Ljava/lang/String;");

    private record Member(int access, String signature) {}

    /** The names and values of an annotation, as one text. */
    private static final class Values extends AnnotationVisitor {
        private final StringBuilder text;

        Values(StringBuilder text) {
            super(Opcodes.ASM8);
            this.text = text;
        }

        @Override
        public void visit(String name, Object value) {
            text.append(' ').append(name).append('=').append(value);
        }

        @Override
        public void visitEnum(String name, String descriptor, String value) {
            visit(name, value);
        }

        @Override
        public AnnotationVisitor visitArray(String name) {
            visit(name, "");
            return this;
        }
    }

    /** A class and what it declares, each with its modifiers and its generic type. */
    private static final class Shape extends ClassVisitor {
        int access;
        String above;
        String signature;
        boolean isSealed;
        /** Only of an annotation type. */
        final StringBuilder annotations = new StringBuilder();
        final Map<String, Member> methods = new TreeMap<>();
        final Map<String, Member> fields = new TreeMap<>();

        Shape(InputStream in) throws IOException {
            super(Opcodes.ASM8);
            new ClassReader(in.readAllBytes()).accept(this, ClassReader.SKIP_CODE);
        }

        @Override
        public void visit(int version, int access, String name, String signature, String superName, String[] interfaces) {
            this.access = access & COMPARED;
            above = superName + " " + String.join(" ", interfaces);
            this.signature = signature;
        }

        @Override
        public AnnotationVisitor visitAnnotation(String descriptor, boolean isVisible) {
            if (!isVisible || !above.endsWith(" java/lang/annotation/Annotation")) return null;
            return new Values(annotations.append(' ').append(descriptor));
        }

        /** A class of Java may be sealed, for which this version of ASM would want another number. */
        @Override
        @SuppressWarnings("deprecation")
        public void visitPermittedSubclassExperimental(String name) {
            isSealed = true;
        }

        @Override
        public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
            if ((access & Opcodes.ACC_SYNTHETIC) == 0) methods.put(name + descriptor, new Member(access & COMPARED, signature));
            return null;
        }

        @Override
        public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
            if ((access & Opcodes.ACC_SYNTHETIC) == 0) fields.put(name + " " + descriptor, new Member(access & COMPARED, signature));
            return null;
        }
    }

    private static final Map<String, Shape> ours = new TreeMap<>();
    private static final List<String> wrong = new ArrayList<>();

    private static void compare(String name, Map<String, Member> have, Map<String, Member> want) {
        have.forEach((member, its) -> {
            Member other = want.get(member);
            if ((its.access & SEEN) == 0) return;
            if (other == null || its.access != other.access) wrong.add(name + "." + member + " is not in Java, or has other modifiers");
            else if (!Objects.equals(its.signature, other.signature)) wrong.add(name + "." + member + " has not the generic type " + other.signature);
        });
    }

    private static boolean inherits(String name, String method) {
        for (String above : ours.get(name).above.split(" ")) {
            if (above.equals("java/lang/Object") && OF_OBJECT.contains(method)) return true;
            Shape shape = ours.get(above);
            if (shape != null && shape.methods.containsKey(method) && (shape.methods.get(method).access & SEEN) != 0 && (shape.methods.get(method).access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_STATIC)) == 0) return true;
            if (shape != null && inherits(above, method)) return true;
        }
        return false;
    }

    public static void main(String[] args) throws IOException {
        try (ZipFile jar = new ZipFile(args[0])) {
            for (ZipEntry entry : Collections.list(jar.entries())) {
                ours.put(entry.getName().replace(".class", ""), new Shape(jar.getInputStream(entry)));
            }
        }
        for (String name : ours.keySet()) {
            Shape have = ours.get(name);
            // No module of Java offers `jdk.internal` to programs.
            if ((have.access & Opcodes.ACC_PUBLIC) == 0 || name.startsWith("jdk/internal/") || name.startsWith("sun/")) continue;
            InputStream in = ClassLoader.getSystemResourceAsStream(name + ".class");
            if (in == null) {
                wrong.add(name + " is not in Java");
                continue;
            }
            Shape want = new Shape(in);
            if (have.access != want.access || !have.above.equals(want.above)) wrong.add(name + " has other modifiers, or is not below " + want.above);
            if (!Objects.equals(have.signature, want.signature)) wrong.add(name + " has not the generic type " + want.signature);
            if (have.isSealed != want.isSealed) wrong.add(name + (want.isSealed ? " is not sealed" : " is sealed"));
            if (!have.annotations.toString().equals(want.annotations.toString())) wrong.add(name + " has not the annotations" + want.annotations);
            compare(name, have.fields, want.fields);
            compare(name, have.methods, want.methods);
            want.methods.forEach((method, its) -> {
                if ((its.access & SEEN) != 0 && !have.methods.containsKey(method) && inherits(name, method)) wrong.add(name + " inherits " + method + ", which Java has a version of its own of");
            });
        }
        for (String line : Files.readAllLines(Path.of(args[1]))) {
            if (line.startsWith("#")) continue;
            String[] known = line.split(" ");
            String want = new Shape(ClassLoader.getSystemResourceAsStream(known[0] + ".class")).signature;
            if (!known[1].equals(want == null ? "-" : want)) wrong.add(known[0] + " in " + args[1] + " has not the generic type " + want);
        }
        wrong.forEach(System.err::println);
        if (!wrong.isEmpty()) System.exit(1);
    }
}
