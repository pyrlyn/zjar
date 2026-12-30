package sun.util;

import java.util.Enumeration;
import java.util.Iterator;
import java.util.NoSuchElementException;
import java.util.Set;

/** First the keys of a bundle, and then those that only its parent has. */
public class ResourceBundleEnumeration implements Enumeration<String> {
    private final Set<String> own;
    private final Iterator<String> keys;
    private final Enumeration<String> others;
    private String next;

    public ResourceBundleEnumeration(Set<String> own, Enumeration<String> others) {
        this.own = own;
        keys = own.iterator();
        this.others = others;
    }

    public boolean hasMoreElements() {
        if (next == null && keys.hasNext()) next = keys.next();
        while (next == null && others != null && others.hasMoreElements()) {
            String other = others.nextElement();
            if (!own.contains(other)) next = other;
        }
        return next != null;
    }

    public String nextElement() {
        if (!hasMoreElements()) throw new NoSuchElementException();
        String found = next;
        next = null;
        return found;
    }
}
