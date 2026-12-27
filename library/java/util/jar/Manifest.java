package java.util.jar;

import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.HashMap;
import java.util.Map;

public class Manifest implements Cloneable {
    private final Attributes attr = new Attributes();
    private final Map<String, Attributes> entries = new HashMap<>();

    public Manifest() {}

    public Manifest(InputStream is) throws IOException {
        read(is);
    }

    public Manifest(Manifest man) {
        attr.putAll(man.getMainAttributes());
        entries.putAll(man.getEntries());
    }

    public Attributes getMainAttributes() {
        return attr;
    }

    public Map<String, Attributes> getEntries() {
        return entries;
    }

    public Attributes getAttributes(String name) {
        return getEntries().get(name);
    }

    public void clear() {
        attr.clear();
        entries.clear();
    }

    public void write(OutputStream out) throws IOException {
        DataOutputStream all = new DataOutputStream(out);
        attr.writeMain(all);
        for (Map.Entry<String, Attributes> e : entries.entrySet()) {
            Attributes.writeLine(all, "Name: " + e.getKey());
            e.getValue().write(all);
        }
        all.flush();
    }

    public void read(InputStream is) throws IOException {
        ManifestLines lines = new ManifestLines(is);
        attr.read(lines);
        while (lines.next()) {
            if (lines.length == 0) continue;
            if (lines.length < 6 || !lines.text(0, 6).equalsIgnoreCase("Name: ")) throw lines.error("invalid manifest format");
            String name = lines.textWithNext(6);
            if (name == null) return;
            Attributes known = getAttributes(name);
            if (known == null) {
                known = new Attributes();
                entries.put(name, known);
            }
            known.read(lines);
        }
    }

    public boolean equals(Object o) {
        return o instanceof Manifest other && attr.equals(other.getMainAttributes()) && entries.equals(other.getEntries());
    }

    public int hashCode() {
        return attr.hashCode() + entries.hashCode();
    }

    public Object clone() {
        return new Manifest(this);
    }
}
