package java.security;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.ObjectStreamField;
import sun.util.resources.Texts;

/** Its exception is the cause that `Throwable` keeps. */
public class PrivilegedActionException extends Exception {
    private static final long serialVersionUID = 4724086851538908602L;

    public PrivilegedActionException(Exception exception) {
        super(null, exception);
    }

    public Exception getException() {
        return (Exception) super.getCause();
    }

    public String toString() {
        Throwable cause = super.getCause();
        String name = getClass().getName();
        return cause == null ? name : name + ": " + cause;
    }

    private static final ObjectStreamField[] serialPersistentFields = {new ObjectStreamField("exception", Exception.class)};

    private void writeObject(ObjectOutputStream s) throws IOException {
        s.putFields().put("exception", super.getCause());
        s.writeFields();
    }

    private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
        Exception own = (Exception) s.readFields().get("exception", null);
        if (own != null && super.getCause() == null) Texts.stop("an exception from a stream of an old Java");
    }
}
