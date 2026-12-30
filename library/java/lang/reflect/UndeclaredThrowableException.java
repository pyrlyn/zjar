package java.lang.reflect;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.ObjectStreamField;
import sun.util.resources.Texts;

/** What it wraps is the cause that `Throwable` keeps. */
public class UndeclaredThrowableException extends RuntimeException {
    private static final long serialVersionUID = 330127114055056639L;

    public UndeclaredThrowableException(Throwable undeclaredThrowable) {
        super(null, undeclaredThrowable);
    }

    public UndeclaredThrowableException(Throwable undeclaredThrowable, String s) {
        super(s, undeclaredThrowable);
    }

    public Throwable getUndeclaredThrowable() {
        return getCause();
    }

    private static final ObjectStreamField[] serialPersistentFields = {new ObjectStreamField("undeclaredThrowable", Throwable.class)};

    private void writeObject(ObjectOutputStream s) throws IOException {
        s.putFields().put("undeclaredThrowable", super.getCause());
        s.writeFields();
    }

    private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
        Throwable own = (Throwable) s.readFields().get("undeclaredThrowable", null);
        if (own != null && super.getCause() == null) Texts.stop("an exception from a stream of an old Java");
    }
}
