package java.text;

import java.util.Objects;

public final class StringCharacterIterator implements CharacterIterator {
    private String text;
    private int begin;
    private int end;
    private int pos;

    public StringCharacterIterator(String text) {
        this(text, 0);
    }

    public StringCharacterIterator(String text, int pos) {
        this(text, 0, text.length(), pos);
    }

    public StringCharacterIterator(String text, int begin, int end, int pos) {
        this.text = Objects.requireNonNull(text);
        if (begin < 0 || begin > end || end > text.length()) throw new IllegalArgumentException("Invalid substring range");
        if (pos < begin || pos > end) throw new IllegalArgumentException("Invalid position");
        this.begin = begin;
        this.end = end;
        this.pos = pos;
    }

    public void setText(String text) {
        this.text = Objects.requireNonNull(text);
        begin = 0;
        end = text.length();
        pos = 0;
    }

    public char first() {
        pos = begin;
        return current();
    }

    public char last() {
        pos = end == begin ? end : end - 1;
        return current();
    }

    public char setIndex(int p) {
        if (p < begin || p > end) throw new IllegalArgumentException("Invalid index");
        pos = p;
        return current();
    }

    public char current() {
        return pos >= begin && pos < end ? text.charAt(pos) : DONE;
    }

    public char next() {
        if (pos < end) pos++;
        return current();
    }

    public char previous() {
        if (pos <= begin) return DONE;
        pos--;
        return text.charAt(pos);
    }

    public int getBeginIndex() {
        return begin;
    }

    public int getEndIndex() {
        return end;
    }

    public int getIndex() {
        return pos;
    }

    public boolean equals(Object obj) {
        if (!(obj instanceof StringCharacterIterator)) return false;
        StringCharacterIterator other = (StringCharacterIterator) obj;
        return text.equals(other.text) && pos == other.pos && begin == other.begin && end == other.end;
    }

    public int hashCode() {
        return text.hashCode() ^ pos ^ begin ^ end;
    }

    public Object clone() {
        try {
            return super.clone();
        } catch (CloneNotSupportedException e) {
            throw new Error(e);
        }
    }
}
