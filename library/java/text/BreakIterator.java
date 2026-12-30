package java.text;

import java.util.Locale;
import sun.text.RuleBasedBreakIterator;
import sun.util.resources.Texts;

public abstract class BreakIterator implements Cloneable {
    public static final int DONE = -1;

    protected BreakIterator() {}

    @Override
    public Object clone() {
        try {
            return super.clone();
        } catch (CloneNotSupportedException e) {
            throw new InternalError(e);
        }
    }

    public abstract int first();

    public abstract int last();

    public abstract int next(int n);

    public abstract int next();

    public abstract int previous();

    public abstract int following(int offset);

    public int preceding(int offset) {
        int at = following(offset);
        while (at >= offset && at != DONE) at = previous();
        return at;
    }

    public boolean isBoundary(int offset) {
        if (offset == 0) return true;
        int at = following(offset - 1);
        if (at == DONE) throw new IllegalArgumentException();
        return at == offset;
    }

    public abstract int current();

    public abstract CharacterIterator getText();

    public void setText(String newText) {
        setText(new StringCharacterIterator(newText));
    }

    public abstract void setText(CharacterIterator newText);

    public static BreakIterator getWordInstance() {
        return getWordInstance(Locale.getDefault());
    }

    public static BreakIterator getWordInstance(Locale locale) {
        return of(RuleBasedBreakIterator.WORDS, locale);
    }

    public static BreakIterator getLineInstance() {
        return getLineInstance(Locale.getDefault());
    }

    public static BreakIterator getLineInstance(Locale locale) {
        return of(RuleBasedBreakIterator.LINES, locale);
    }

    public static BreakIterator getCharacterInstance() {
        return getCharacterInstance(Locale.getDefault());
    }

    public static BreakIterator getCharacterInstance(Locale locale) {
        return of(RuleBasedBreakIterator.CHARACTERS, locale);
    }

    public static BreakIterator getSentenceInstance() {
        return getSentenceInstance(Locale.getDefault());
    }

    public static BreakIterator getSentenceInstance(Locale locale) {
        return of(RuleBasedBreakIterator.SENTENCES, locale);
    }

    private static BreakIterator of(int kind, Locale locale) {
        // Java looks for Thai words in a dictionary. For other parts and locales its rules are the same.
        if (locale.getLanguage().equals("th") && (kind == RuleBasedBreakIterator.WORDS || kind == RuleBasedBreakIterator.LINES)) {
            Texts.stop("a BreakIterator for Thai words or lines");
        }
        return new RuleBasedBreakIterator(kind);
    }

    public static synchronized Locale[] getAvailableLocales() {
        return Collator.getAvailableLocales();
    }
}
