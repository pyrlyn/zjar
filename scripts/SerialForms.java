import java.io.Externalizable;
import java.io.ObjectStreamClass;
import java.io.ObjectStreamField;
import java.io.Serializable;
import java.lang.reflect.Method;
import java.net.URI;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Prints src/serial.txt: the form in a stream of objects of each class of java.base below
 * {@code java} and {@code javax} that is Serializable, as {@link ObjectStreamClass} of the pinned Java tells it. A
 * line has the name, the serialVersionUID, {@code ext} for an Externalizable one, the fields and
 * the methods that a stream calls.
 */
class SerialForms {
    static final List<String> CALLED = List.of("writeObject", "readObject", "writeReplace", "readResolve", "readObjectNoData");

    static String form(String name) throws ClassNotFoundException {
        Class<?> type = Class.forName(name.replace('/', '.'), false, null);
        if (type.isInterface() || !Serializable.class.isAssignableFrom(type)) return null;
        ObjectStreamClass form = ObjectStreamClass.lookup(type);
        StringBuilder line = new StringBuilder(name).append(' ').append(form.getSerialVersionUID());
        if (Externalizable.class.isAssignableFrom(type)) line.append(" ext");
        for (ObjectStreamField field : form.getFields()) {
            line.append(' ').append(field.getName()).append(':');
            line.append(field.isPrimitive() ? String.valueOf(field.getTypeCode()) : field.getTypeString());
        }
        for (String called : CALLED) {
            for (Method method : type.getDeclaredMethods()) if (method.getName().equals(called)) line.append(" #").append(called);
        }
        return line.toString();
    }

    public static void main(String[] args) throws Exception {
        try (FileSystem image = FileSystems.newFileSystem(URI.create("jrt:/"), Map.of())) {
            Path base = image.getPath("/modules/java.base");
            List<String> names;
            try (Stream<Path> files = Stream.concat(Files.walk(base.resolve("java")), Files.walk(base.resolve("javax")))) {
                names = files.map(file -> base.relativize(file).toString()).filter(file -> file.endsWith(".class"))
                        .map(file -> file.substring(0, file.length() - ".class".length())).sorted().toList();
            }
            for (String name : names) {
                String line = form(name);
                if (line != null) System.out.println(line);
            }
        }
    }
}
