package java.lang;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.ObjectStreamField;
import sun.util.resources.Texts;

public class ClassNotFoundException extends ReflectiveOperationException {
    private static final long serialVersionUID = 1;

    public ClassNotFoundException() {
        super((Throwable) null);
    }

    public ClassNotFoundException(String s) {
        super(s, null);
    }

    public ClassNotFoundException(String s, Throwable ex) {
        super(s, ex);
    }

    public Throwable getException() {
        return super.getCause();
    }

    private static final ObjectStreamField[] serialPersistentFields = {new ObjectStreamField("ex", Throwable.class)};

    private void writeObject(ObjectOutputStream s) throws IOException {
        s.putFields().put("ex", super.getCause());
        s.writeFields();
    }

    private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
        Throwable own = (Throwable) s.readFields().get("ex", null);
        if (own != null && super.getCause() == null) Texts.stop("an exception from a stream of an old Java");
    }
}
