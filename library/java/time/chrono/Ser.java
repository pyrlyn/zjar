package java.time.chrono;

import java.io.Externalizable;
import java.io.IOException;
import java.io.ObjectInput;
import java.io.ObjectOutput;
import java.io.Serializable;
import java.io.StreamCorruptedException;

/** What a stream of objects has for a chronology: its name. */
final class Ser implements Externalizable {
    private static final long serialVersionUID = -6103370247208168577L;
    private static final byte CHRONOLOGY = 1;

    private Serializable object;

    /** For the stream. */
    public Ser() {
    }

    Ser(IsoChronology of) {
        object = of;
    }

    public void writeExternal(ObjectOutput out) throws IOException {
        out.writeByte(CHRONOLOGY);
        out.writeUTF(((Chronology) object).getId());
    }

    public void readExternal(ObjectInput in) throws IOException, ClassNotFoundException {
        if (in.readByte() != CHRONOLOGY) throw new StreamCorruptedException("Unknown serialized type");
        object = (Serializable) Chronology.of(in.readUTF());
    }

    private Object readResolve() {
        return object;
    }
}
