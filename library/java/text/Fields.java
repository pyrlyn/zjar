package java.text;

import java.util.ArrayList;

/** What a format tells about the parts of the text that it writes. */
abstract class Fields {
    /** An `id` below 0 stands for a field that has no number. */
    abstract void add(int id, Format.Field field, Object value, int start, int end);

    void add(Format.Field field, int start, int end) {
        add(-1, field, field, start, end);
    }

    /** Looks for the first part that is not empty. */
    static final class Search extends Fields {
        private final FieldPosition position;
        private boolean found;

        Search(FieldPosition position) {
            this.position = position;
            position.setBeginIndex(0);
            position.setEndIndex(0);
        }

        void add(int id, Format.Field field, Object value, int start, int end) {
            Format.Field wanted = position.getFieldAttribute();
            if (found || (wanted != null ? wanted != field : id < 0 || id != position.getField())) return;
            position.setBeginIndex(start);
            position.setEndIndex(end);
            found = start != end;
        }
    }

    /** Keeps all parts. */
    static final class All extends Fields {
        private final ArrayList<Part> parts = new ArrayList<>();

        void add(int id, Format.Field field, Object value, int start, int end) {
            add(field, value, start, end);
        }

        void add(AttributedCharacterIterator.Attribute attribute, Object value, int start, int end) {
            if (start != end) parts.add(new Part(attribute, value, start, end));
        }

        AttributedCharacterIterator over(String text) {
            AttributedString result = new AttributedString(text);
            for (Part part : parts) result.addAttribute(part.attribute, part.value, part.start, part.end);
            result.join();
            return result.getIterator();
        }
    }

    private static final class Part {
        final AttributedCharacterIterator.Attribute attribute;
        final Object value;
        final int start;
        final int end;

        Part(AttributedCharacterIterator.Attribute attribute, Object value, int start, int end) {
            this.attribute = attribute;
            this.value = value;
            this.start = start;
            this.end = end;
        }
    }
}
