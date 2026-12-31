package java.util;

import java.io.IOException;
import java.io.InvalidObjectException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.ObjectStreamException;
import java.io.Serializable;

/** What a stream has for each of the {@link ImmutableCollections}. */
final class CollSer implements Serializable {
    private static final long serialVersionUID = 6309168927139932177L;
    static final int LIST = 1;
    static final int SET = 2;
    static final int MAP = 3;
    static final int LIST_WITH_NULLS = 4;

    private final int tag;
    private transient Object[] all;

    CollSer(int tag, Object... all) {
        this.tag = tag;
        this.all = all;
    }

    private void writeObject(ObjectOutputStream s) throws IOException {
        s.defaultWriteObject();
        s.writeInt(all.length);
        for (Object one : all) s.writeObject(one);
    }

    private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
        s.defaultReadObject();
        int count = s.readInt();
        if (count < 0) throw new InvalidObjectException("negative length " + count);
        Object[] read = new Object[count];
        for (int i = 0; i < count; i++) read[i] = s.readObject();
        all = read;
    }

    private Object readResolve() throws ObjectStreamException {
        try {
            if (all == null) throw new InvalidObjectException("null array");
            return switch (tag & 0xFF) {
                case LIST -> ImmutableCollections.copyOf(all);
                case SET -> ImmutableCollections.setOf(all);
                case MAP -> ImmutableCollections.mapOf(all);
                case LIST_WITH_NULLS -> new ImmutableCollections.ListN<>(all.clone(), true);
                default -> throw new InvalidObjectException(String.format("invalid flags 0x%x", tag));
            };
        } catch (NullPointerException | IllegalArgumentException e) {
            throw (InvalidObjectException) new InvalidObjectException("invalid object").initCause(e);
        }
    }
}
