package java.text;

import java.text.AttributedCharacterIterator.Attribute;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public class AttributedString {
    /** From here to the next run, or to the end of the text. */
    private static final class Run {
        final int start;
        final Map<Attribute, Object> attributes;

        Run(int start, Map<Attribute, Object> attributes) {
            this.start = start;
            this.attributes = attributes;
        }
    }

    private final String text;
    private final ArrayList<Run> runs = new ArrayList<>();

    public AttributedString(String text) {
        this.text = Objects.requireNonNull(text);
        runs.add(new Run(0, new HashMap<>()));
    }

    public AttributedString(String text, Map<? extends Attribute, ?> attributes) {
        if (text == null || attributes == null) throw new NullPointerException();
        this.text = text;
        if (text.isEmpty() && !attributes.isEmpty()) throw new IllegalArgumentException("Can't add attribute to 0-length text");
        runs.add(new Run(0, new HashMap<>(attributes)));
    }

    public AttributedString(AttributedCharacterIterator text) {
        this(text, text.getBeginIndex(), text.getEndIndex(), null);
    }

    public AttributedString(AttributedCharacterIterator text, int beginIndex, int endIndex) {
        this(text, beginIndex, endIndex, null);
    }

    public AttributedString(AttributedCharacterIterator text, int beginIndex, int endIndex, Attribute[] attributes) {
        Objects.requireNonNull(text);
        if (beginIndex < text.getBeginIndex() || endIndex > text.getEndIndex() || beginIndex > endIndex) throw new IllegalArgumentException("Invalid substring range");
        StringBuilder part = new StringBuilder();
        text.setIndex(beginIndex);
        for (char c = text.current(); text.getIndex() < endIndex; c = text.next()) part.append(c);
        this.text = part.toString();
        runs.add(new Run(0, new HashMap<>()));
        if (beginIndex == endIndex) return;
        Set<Attribute> keys = new HashSet<>();
        if (attributes == null) {
            keys.addAll(text.getAllAttributeKeys());
        } else {
            for (Attribute attribute : attributes) keys.add(attribute);
            keys.retainAll(text.getAllAttributeKeys());
        }
        for (Attribute key : keys) {
            text.setIndex(beginIndex);
            while (text.getIndex() < endIndex) {
                int start = text.getRunStart(key);
                int limit = text.getRunLimit(key);
                Object value = text.getAttribute(key);
                // An annotation is about all of its text.
                if (value != null && !(value instanceof Annotation && (start < beginIndex || limit > endIndex))) {
                    addAttribute(key, value, Math.max(start, beginIndex) - beginIndex, Math.min(limit, endIndex) - beginIndex);
                }
                text.setIndex(limit);
            }
        }
    }

    public void addAttribute(Attribute attribute, Object value) {
        Objects.requireNonNull(attribute);
        if (text.isEmpty()) throw new IllegalArgumentException("Can't add attribute to 0-length text");
        put(attribute, value, 0, text.length());
    }

    public void addAttribute(Attribute attribute, Object value, int beginIndex, int endIndex) {
        Objects.requireNonNull(attribute);
        check(beginIndex, endIndex);
        put(attribute, value, beginIndex, endIndex);
    }

    public void addAttributes(Map<? extends Attribute, ?> attributes, int beginIndex, int endIndex) {
        Objects.requireNonNull(attributes);
        if (beginIndex == endIndex && attributes.isEmpty() && beginIndex >= 0 && endIndex <= text.length()) return;
        if (beginIndex == endIndex && beginIndex >= 0 && endIndex <= text.length()) throw new IllegalArgumentException("Can't add attribute to 0-length text");
        check(beginIndex, endIndex);
        int first = split(beginIndex);
        int last = split(endIndex);
        for (int i = first; i < last; i++) runs.get(i).attributes.putAll(attributes);
    }

    private void check(int beginIndex, int endIndex) {
        if (beginIndex < 0 || endIndex > text.length() || beginIndex >= endIndex) throw new IllegalArgumentException("Invalid substring range");
    }

    private void put(Attribute attribute, Object value, int beginIndex, int endIndex) {
        int first = split(beginIndex);
        int last = split(endIndex);
        for (int i = first; i < last; i++) runs.get(i).attributes.put(attribute, value);
    }

    /** Which run has this place. */
    private int find(int index) {
        int run = runs.size() - 1;
        while (runs.get(run).start > index) run--;
        return run;
    }

    /** Makes a run begin here, unless the text ends. Gives its number. */
    private int split(int index) {
        if (index == text.length()) return runs.size();
        int run = find(index);
        if (runs.get(run).start == index) return run;
        runs.add(run + 1, new Run(index, new HashMap<>(runs.get(run).attributes)));
        return run + 1;
    }

    /** Makes one run of neighbors that have the same attributes. */
    void join() {
        for (int i = runs.size() - 1; i > 0; i--) {
            if (runs.get(i).attributes.equals(runs.get(i - 1).attributes)) runs.remove(i);
        }
    }

    private int limit(int run) {
        return run + 1 == runs.size() ? text.length() : runs.get(run + 1).start;
    }

    public AttributedCharacterIterator getIterator() {
        return new Reader(this, 0, text.length());
    }

    public AttributedCharacterIterator getIterator(Attribute[] attributes) {
        return new Reader(this, 0, text.length());
    }

    /** The attributes only say which ones the caller needs, and it can get the others too. */
    public AttributedCharacterIterator getIterator(Attribute[] attributes, int beginIndex, int endIndex) {
        if (beginIndex < 0 || endIndex > text.length() || beginIndex > endIndex) throw new IllegalArgumentException("Invalid substring range");
        return new Reader(this, beginIndex, endIndex);
    }

    private static final class Reader implements AttributedCharacterIterator {
        private final AttributedString of;
        private final int begin;
        private final int end;
        private int index;

        Reader(AttributedString of, int begin, int end) {
            this.of = of;
            this.begin = begin;
            this.end = end;
            index = begin;
        }

        public char first() {
            return move(begin);
        }

        public char last() {
            return move(end == begin ? end : end - 1);
        }

        public char current() {
            return index == end ? DONE : of.text.charAt(index);
        }

        public char next() {
            return index < end ? move(index + 1) : DONE;
        }

        public char previous() {
            return index > begin ? move(index - 1) : DONE;
        }

        public char setIndex(int position) {
            if (position < begin || position > end) throw new IllegalArgumentException("Invalid index");
            return move(position);
        }

        private char move(int position) {
            index = position;
            return current();
        }

        public int getBeginIndex() {
            return begin;
        }

        public int getEndIndex() {
            return end;
        }

        public int getIndex() {
            return index;
        }

        public int getRunStart() {
            return index == end ? end : Math.max(begin, of.runs.get(of.find(index)).start);
        }

        public int getRunLimit() {
            return index == end ? end : Math.min(end, of.limit(of.find(index)));
        }

        public int getRunStart(Attribute attribute) {
            return index == end ? end : start(attribute, getAttribute(attribute));
        }

        /** An annotation that goes beyond this text does not join runs. */
        private int start(Attribute attribute, Object value) {
            int run = of.find(index);
            while (run > 0 && of.runs.get(run).start > begin && Objects.equals(value(run - 1, attribute), value)) run--;
            return Math.max(begin, of.runs.get(run).start);
        }

        public int getRunLimit(Attribute attribute) {
            return index == end ? end : limit(attribute, getAttribute(attribute));
        }

        private int limit(Attribute attribute, Object value) {
            int run = of.find(index);
            while (of.limit(run) < end && Objects.equals(value(run + 1, attribute), value)) run++;
            return Math.min(end, of.limit(run));
        }

        public int getRunStart(Set<? extends Attribute> attributes) {
            int start = index == end ? end : begin;
            if (index != end) for (Attribute attribute : attributes) start = Math.max(start, start(attribute, value(of.find(index), attribute)));
            return start;
        }

        public int getRunLimit(Set<? extends Attribute> attributes) {
            int limit = end;
            if (index != end) for (Attribute attribute : attributes) limit = Math.min(limit, limit(attribute, value(of.find(index), attribute)));
            return limit;
        }

        private Object value(int run, Attribute attribute) {
            return of.runs.get(run).attributes.get(attribute);
        }

        public Object getAttribute(Attribute attribute) {
            if (index == end) return null;
            Object value = value(of.find(index), attribute);
            if (!(value instanceof Annotation)) return value;
            // Only with all the text that it is about.
            Reader all = new Reader(of, 0, of.text.length());
            all.index = index;
            return all.start(attribute, value) < begin || all.limit(attribute, value) > end ? null : value;
        }

        public Map<Attribute, Object> getAttributes() {
            Map<Attribute, Object> result = new HashMap<>();
            if (index == end) return result;
            for (Attribute attribute : of.runs.get(of.find(index)).attributes.keySet()) {
                Object value = getAttribute(attribute);
                if (value != null || value(of.find(index), attribute) == null) result.put(attribute, value);
            }
            return result;
        }

        public Set<Attribute> getAllAttributeKeys() {
            Set<Attribute> result = new HashSet<>();
            for (int i = 0; i < of.runs.size(); i++) {
                if (of.runs.get(i).start < end && (i == of.runs.size() - 1 || of.limit(i) > begin)) result.addAll(of.runs.get(i).attributes.keySet());
            }
            return result;
        }

        public boolean equals(Object obj) {
            if (!(obj instanceof Reader)) return false;
            Reader other = (Reader) obj;
            return of == other.of && index == other.index && begin == other.begin && end == other.end;
        }

        public int hashCode() {
            return of.text.hashCode() ^ index ^ begin ^ end;
        }

        public Object clone() {
            try {
                return super.clone();
            } catch (CloneNotSupportedException e) {
                throw new Error(e);
            }
        }

        public String toString() {
            return of.text.substring(begin, end);
        }
    }
}
