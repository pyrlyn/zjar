package java.util;

import java.io.Closeable;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.StringReader;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.CharBuffer;
import java.nio.channels.Channels;
import java.nio.channels.ReadableByteChannel;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.IllegalCharsetNameException;
import java.nio.charset.UnsupportedCharsetException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Consumer;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import sun.util.resources.Numbers;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

public final class Scanner implements Iterator<String>, Closeable {
    private static final Pattern WHITESPACE = Pattern.compile("\\p{javaWhitespace}+");
    private static final Pattern ANY = Pattern.compile("(?s).*");
    private static final Pattern LINE_END = Pattern.compile("\r\n|[\n\r\u2028\u2029\u0085]");
    private static final Pattern LINE = Pattern.compile(".*(\r\n|[\n\r\u2028\u2029\u0085])|.+$");
    private static final Pattern BOOLEAN = Pattern.compile("true|false", Pattern.CASE_INSENSITIVE);

    /** What the documentation of Java calls a numeral, in each radix. */
    private static final Pattern[] integers = new Pattern[Character.MAX_RADIX + 1];
    private static Pattern decimal;
    private static Pattern real;

    /** What a look at the text in the buffer says. */
    private static final int NONE = 0, FOUND = 1, MORE = 2;

    /** The text that was read and can still be needed. */
    private static final class Text implements CharSequence {
        char[] chars = new char[1024];
        int length;

        public int length() {
            return length;
        }

        public char charAt(int index) {
            return chars[index];
        }

        public CharSequence subSequence(int start, int end) {
            return new String(chars, start, end - start);
        }

        public String toString() {
            return new String(chars, 0, length);
        }
    }

    private Reader source;
    private final Text text = new Text();
    private final Matcher matcher;
    private Pattern delimiter = WHITESPACE;
    private Locale locale = Locale.getDefault(Locale.Category.FORMAT);
    /** How it writes numbers. Null if that is as the patterns that all scanners share have it. */
    private Numbers numbers = numbersOf(locale);
    private Pattern[] ownIntegers;
    private Pattern ownDecimal, ownReal;
    private int radix = 10;
    private int at;
    /** The place to come back to after a look ahead, or -1. */
    private int kept = -1;
    private boolean skipped;
    private boolean matched;
    private boolean ended;
    private boolean closed;
    private IOException problem;
    private int changes;

    /**
     * What looks ahead found: the text for a pattern, and a number in a radix. The next call that asks for the same gets it
     * without another look, also when the delimiter is another one now.
     */
    private Pattern knownFor;
    private String known;
    private Object number;
    private int numberRadix;
    private int knownEnd;

    /** The pattern that was last given as a text. */
    private Pattern given;

    public Scanner(Readable source) {
        Objects.requireNonNull(source, "source");
        this.source = source instanceof Reader ? (Reader) source : new OfReadable(source);
        matcher = WHITESPACE.matcher(text).useTransparentBounds(true).useAnchoringBounds(false);
    }

    private static final class OfReadable extends Reader {
        private final Readable source;

        OfReadable(Readable source) {
            this.source = source;
        }

        public int read(char[] cbuf, int off, int len) throws IOException {
            return source.read(CharBuffer.wrap(cbuf, off, len));
        }

        public void close() throws IOException {
            if (source instanceof Closeable) ((Closeable) source).close();
        }
    }

    public Scanner(InputStream source) {
        this(new InputStreamReader(source));
    }

    public Scanner(InputStream source, String charsetName) {
        this(source, named(charsetName));
    }

    private static Charset named(String charsetName) {
        Objects.requireNonNull(charsetName, "charsetName");
        try {
            return Charset.forName(charsetName);
        } catch (IllegalCharsetNameException | UnsupportedCharsetException e) {
            throw new IllegalArgumentException(e);
        }
    }

    public Scanner(InputStream source, Charset charset) {
        this(new InputStreamReader(Objects.requireNonNull(source, "source"), Objects.requireNonNull(charset, "charset")));
    }

    public Scanner(File source) throws FileNotFoundException {
        this(source, Charset.defaultCharset().newDecoder());
    }

    public Scanner(File source, String charsetName) throws FileNotFoundException {
        this(Objects.requireNonNull(source), decoderOf(charsetName));
    }

    private static CharsetDecoder decoderOf(String charsetName) {
        Objects.requireNonNull(charsetName, "charsetName");
        try {
            return Charset.forName(charsetName).newDecoder();
        } catch (IllegalCharsetNameException | UnsupportedCharsetException e) {
            throw new IllegalArgumentException(charsetName);
        }
    }

    public Scanner(File source, Charset charset) throws IOException {
        this(source, charset.newDecoder());
    }

    public Scanner(Path source) throws IOException {
        this(Files.newInputStream(source));
    }

    public Scanner(Path source, String charsetName) throws IOException {
        this(Objects.requireNonNull(source), named(charsetName));
    }

    public Scanner(Path source, Charset charset) throws IOException {
        this(Files.newInputStream(source), charset);
    }

    /** Here bytes that are no text end the input, as in Java, where a stream gives U+FFFD for them. */
    private Scanner(File source, CharsetDecoder decoder) throws FileNotFoundException {
        this(new InputStreamReader(new WholeFile(source), decoder));
    }

    /** Has a reader go on to the end of the file in one call, as Java's reads a file. */
    private static final class WholeFile extends FileInputStream {
        WholeFile(File file) throws FileNotFoundException {
            super(file);
        }

        public int available() {
            return 1;
        }
    }

    public Scanner(ReadableByteChannel source) {
        this(source, Charset.defaultCharset());
    }

    public Scanner(ReadableByteChannel source, String charsetName) {
        this(Channels.newReader(Objects.requireNonNull(source, "source"), decoderOf(charsetName), -1));
    }

    public Scanner(ReadableByteChannel source, Charset charset) {
        this(Channels.newReader(Objects.requireNonNull(source, "source"), charset));
    }

    public Scanner(String source) {
        this(new StringReader(source));
    }

    private void open() {
        if (closed) throw new IllegalStateException("Scanner closed");
    }

    public void close() {
        if (closed) return;
        try {
            source.close();
        } catch (IOException e) {
            problem = e;
        }
        source = null;
        ended = true;
        closed = true;
    }

    public IOException ioException() {
        return problem;
    }

    public Pattern delimiter() {
        return delimiter;
    }

    public Scanner useDelimiter(Pattern pattern) {
        changes++;
        delimiter = pattern;
        return this;
    }

    public Scanner useDelimiter(String pattern) {
        changes++;
        delimiter = pattern(pattern);
        return this;
    }

    public Locale locale() {
        return locale;
    }

    public Scanner useLocale(Locale locale) {
        if (locale.equals(this.locale)) return this;
        changes++;
        use(locale);
        return this;
    }

    private static Numbers numbersOf(Locale locale) {
        Numbers numbers = Numbers.of(locale);
        return numbers.sign(1) == '.' && numbers.sign(2) == ',' && numbers.symbol(1).equals("\u221e") && numbers.symbol(2).equals("NaN") && numbers.symbol(6).equals("-") ? null : numbers;
    }

    private void use(Locale locale) {
        numbers = numbersOf(locale);
        this.locale = locale;
        ownIntegers = null;
        ownDecimal = null;
        ownReal = null;
    }

    private char point() {
        return numbers == null ? '.' : numbers.sign(1);
    }

    private char group() {
        return numbers == null ? ',' : numbers.sign(2);
    }

    public int radix() {
        return radix;
    }

    public Scanner useRadix(int radix) {
        check(radix);
        if (this.radix == radix) return this;
        changes++;
        this.radix = radix;
        return this;
    }

    private static void check(int radix) {
        if (radix < Character.MIN_RADIX || radix > Character.MAX_RADIX) throw new IllegalArgumentException("radix:" + radix);
    }

    public Scanner reset() {
        delimiter = WHITESPACE;
        use(Locale.getDefault(Locale.Category.FORMAT));
        radix = 10;
        forget();
        changes++;
        return this;
    }

    public MatchResult match() {
        if (!matched) throw new IllegalStateException("No match result available");
        return matcher.toMatchResult();
    }

    public String toString() {
        return "java.util.Scanner[delimiters=" + delimiter + "][position=" + at + "][match valid=" + matched + "][need input=false][source closed=" + ended
            + "][skipped=false][group separator=\\x{" + Integer.toHexString(group()) + "}][decimal separator=\\x{" + Integer.toHexString(point())
            + "}][positive prefix=][negative prefix=\\Q" + (numbers == null ? "-" : numbers.symbol(6)) + "\\E][positive suffix=][negative suffix=][NaN string=\\Q" + (numbers == null ? "NaN" : numbers.symbol(2))
            + "\\E][infinity string=\\Q" + (numbers == null ? "\u221e" : numbers.symbol(1)) + "\\E]";
    }

    private Pattern pattern(String text) {
        if (given == null || !given.pattern().equals(text)) given = Pattern.compile(text);
        return given;
    }

    /** Reads what the source has. When the buffer is full, drops what is before the place, or makes a longer one. */
    private void fill() {
        char[] chars = text.chars;
        if (text.length == chars.length) {
            int gone = kept < 0 ? at : kept;
            if (gone > 0) {
                text.length -= gone;
                System.arraycopy(chars, gone, chars, 0, text.length);
                at -= gone;
                if (kept > 0) kept = 0;
            } else {
                text.chars = chars = Arrays.copyOf(chars, 2 * chars.length);
            }
        }
        int count;
        try {
            count = source.read(chars, text.length, chars.length - text.length);
        } catch (IOException e) {
            problem = e;
            count = -1;
        }
        if (count < 0) ended = true;
        else text.length += count;
    }

    /** Goes past delimiters. Gives false when there may be more of them. */
    private boolean skipDelimiters() {
        matcher.usePattern(delimiter).region(at, text.length);
        if (!matcher.lookingAt()) return true;
        if (matcher.hitEnd() && !ended) return false;
        at = matcher.end();
        skipped = true;
        return true;
    }

    /** Whether a token begins after the delimiters. */
    private int begin() {
        matched = false;
        if (!skipDelimiters()) return MORE;
        return at < text.length ? FOUND : ended ? NONE : MORE;
    }

    /** Goes past the next token if the pattern matches all of it. */
    private int token(Pattern pattern) {
        matched = false;
        if (skipped) matcher.usePattern(delimiter);
        else if (!skipDelimiters()) return MORE;
        if (at == text.length) return ended ? NONE : MORE;
        matcher.region(at, text.length);
        // A delimiter without a length ends no token where it begins.
        boolean found = matcher.find() && (matcher.end() != at || matcher.find());
        if (!ended && (!found || matcher.requireEnd())) return MORE;
        int end = found ? matcher.start() : text.length;
        return took(matcher.usePattern(pattern).region(at, end).matches());
    }

    /** Goes past what the pattern finds, no further than `horizon` characters if that is not 0. */
    private int find(Pattern pattern, int horizon) {
        matched = false;
        // The sum can be too great.
        boolean near = horizon > 0 && horizon <= text.length - at;
        matcher.usePattern(pattern).region(at, near ? at + horizon : text.length);
        boolean found = matcher.find();
        if (!ended && (found ? near ? matcher.requireEnd() : matcher.hitEnd() : !near)) return MORE;
        return took(found);
    }

    /** Goes past what the pattern matches here. */
    private int skipOnce(Pattern pattern) {
        matched = false;
        boolean found = matcher.usePattern(pattern).region(at, text.length).lookingAt();
        if (!ended && (!found || matcher.hitEnd())) return MORE;
        return took(found);
    }

    private int took(boolean found) {
        if (!found) return NONE;
        matched = true;
        at = matcher.end();
        return FOUND;
    }

    private boolean nextToken(Pattern pattern) {
        int result;
        while ((result = token(pattern)) == MORE) fill();
        skipped = false;
        return result == FOUND;
    }

    private boolean nextFound(Pattern pattern, int horizon) {
        int result;
        while ((result = find(pattern, horizon)) == MORE) fill();
        return result == FOUND;
    }

    private void back() {
        at = kept;
        kept = -1;
        skipped = false;
    }

    private void forget() {
        knownFor = null;
        number = null;
    }

    private void know(String what, Pattern pattern) {
        known = what;
        knownFor = pattern;
        knownEnd = at;
    }

    private void goPastKnown() {
        at = knownEnd;
        changes++;
        forget();
    }

    public boolean hasNext() {
        open();
        changes++;
        kept = at;
        int result;
        while ((result = begin()) == MORE) fill();
        back();
        return result == FOUND;
    }

    public String next() {
        open();
        forget();
        changes++;
        return take(ANY);
    }

    private String take(Pattern pattern) {
        if (nextToken(pattern)) return matcher.group();
        throw at == text.length && ended ? new NoSuchElementException() : new InputMismatchException();
    }

    public void remove() {
        throw new UnsupportedOperationException();
    }

    public boolean hasNext(String pattern) {
        return hasNext(pattern(pattern));
    }

    public String next(String pattern) {
        return next(pattern(pattern));
    }

    public boolean hasNext(Pattern pattern) {
        open();
        if (pattern == null) throw new NullPointerException();
        knownFor = null;
        changes++;
        kept = at;
        boolean found = nextToken(pattern);
        if (found) know(matcher.group(), pattern);
        back();
        return found;
    }

    public String next(Pattern pattern) {
        open();
        if (pattern == null) throw new NullPointerException();
        if (knownFor == pattern) {
            open();
            goPastKnown();
            return known;
        }
        forget();
        changes++;
        return take(pattern);
    }

    public boolean hasNextLine() {
        kept = at;
        String line = line();
        if (line != null) know(line, LINE);
        back();
        return line != null;
    }

    public String nextLine() {
        changes++;
        // Also after `close`.
        if (knownFor == LINE) {
            goPastKnown();
            return known;
        }
        String line = line();
        if (line == null) throw new NoSuchElementException("No line found");
        return line;
    }

    private String line() {
        if (findWithinHorizon(LINE, 0) == null) return null;
        int start = matcher.start(), end = matcher.start(1);
        return new String(text.chars, start, (end < 0 ? matcher.end() : end) - start);
    }

    public String findInLine(String pattern) {
        return findInLine(pattern(pattern));
    }

    public String findInLine(Pattern pattern) {
        open();
        if (pattern == null) throw new NullPointerException();
        forget();
        changes++;
        kept = at;
        int end = nextFound(LINE_END, 0) ? matcher.start() : text.length;
        back();
        matched = false;
        return end == at ? null : findWithinHorizon(pattern, end - at);
    }

    public String findWithinHorizon(String pattern, int horizon) {
        return findWithinHorizon(pattern(pattern), horizon);
    }

    public String findWithinHorizon(Pattern pattern, int horizon) {
        open();
        if (pattern == null) throw new NullPointerException();
        if (horizon < 0) throw new IllegalArgumentException("horizon < 0");
        forget();
        changes++;
        return nextFound(pattern, horizon) ? matcher.group() : null;
    }

    public Scanner skip(Pattern pattern) {
        open();
        if (pattern == null) throw new NullPointerException();
        forget();
        changes++;
        int result;
        while ((result = skipOnce(pattern)) == MORE) fill();
        if (result == NONE) throw new NoSuchElementException();
        return this;
    }

    public Scanner skip(String pattern) {
        return skip(pattern(pattern));
    }

    public boolean hasNextBoolean() {
        return hasNext(BOOLEAN);
    }

    public boolean nextBoolean() {
        forget();
        return Boolean.parseBoolean(next(BOOLEAN));
    }

    // Numbers. Each kind has a letter. The next fraction is for each radix, which is written as 0.

    private Pattern integers(int radix) {
        check(radix);
        Pattern[] all = numbers == null ? integers : ownIntegers == null ? ownIntegers = new Pattern[integers.length] : ownIntegers;
        if (all[radix] == null) all[radix] = Pattern.compile(sign() + numeral(radix, group()));
        return all[radix];
    }

    private String sign() {
        return numbers == null || numbers.symbol(6).equals("-") ? "[-+]?" : "(?:[-+]|\\Q" + numbers.symbol(6) + "\\E)?";
    }

    /** With or without a separator before each three digits. */
    private static String numeral(int radix, char group) {
        String digit = "[" + "0123456789abcdefghijklmnopqrstuvwxyz".substring(0, radix) + "\\p{javaDigit}]";
        return "(?i:[\\p{javaDigit}&&[^0]]" + digit + "?" + digit + "?(?:\\x{" + Integer.toHexString(group) + "}" + digit + "{3})+|" + digit + "++)";
    }

    private Pattern decimals() {
        if (numbers != null) return ownDecimal == null ? ownDecimal = Pattern.compile(decimalText()) : ownDecimal;
        if (decimal == null) decimal = Pattern.compile(decimalText());
        return decimal;
    }

    private String decimalText() {
        String point = "\\x{" + Integer.toHexString(point()) + "}";
        return sign() + "(?:" + numeral(10, group()) + "(?:" + point + "\\p{javaDigit}*+)?|" + point + "\\p{javaDigit}++)(?:[eE][-+]?\\p{javaDigit}+)?";
    }

    private String realText() {
        return decimalText() + "|[-+]?0[xX][0-9a-fA-F]*\\.[0-9a-fA-F]+(?:[pP][-+]?[0-9]+)?|" + sign() + "(?:NaN|Infinity|"
            + (numbers == null ? "\u221e" : "\\Q" + numbers.symbol(1) + "\\E|\\Q" + numbers.symbol(2) + "\\E") + ")";
    }

    private Pattern reals() {
        if (numbers != null) return ownReal == null ? ownReal = Pattern.compile(realText()) : ownReal;
        if (real == null) real = Pattern.compile(realText());
        return real;
    }

    private String withoutCommas(String text) {
        char group = group();
        return text.indexOf(group) < 0 ? text : text.replace(String.valueOf(group), "");
    }

    /** With the digits that the methods to parse a fraction know. */
    private String plain(String text) {
        text = withoutCommas(text);
        if (point() != '.') text = text.replace(point(), '.');
        StringBuilder out = null;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c < 0x80 || c != '\u221e' && Character.digit(c, 10) < 0) continue;
            // Java matches this but cannot read it.
            if (c == '\u221e') return text;
            if (out == null) out = new StringBuilder(text);
            out.setCharAt(i, (char) ('0' + Character.digit(c, 10)));
        }
        return out == null ? text : out.toString();
    }

    private Pattern patternFor(char kind, int radix) {
        return kind == 'F' || kind == 'D' ? reals() : kind == 'd' ? decimals() : integers(radix);
    }

    private Object number(char kind, String text, int radix) {
        switch (kind) {
            case 'B': return Byte.parseByte(withoutCommas(text), radix);
            case 'S': return Short.parseShort(withoutCommas(text), radix);
            case 'I': return Integer.parseInt(withoutCommas(text), radix);
            case 'J': return Long.parseLong(withoutCommas(text), radix);
            case 'F': return Float.parseFloat(plain(text));
            case 'D': return Double.parseDouble(plain(text));
            case 'i': return new BigInteger(withoutCommas(text), radix);
            default: return new BigDecimal(plain(text));
        }
    }

    private boolean hasNumber(char kind, int radix) {
        Pattern pattern = patternFor(kind, radix);
        // Also when nothing is found: then `number` still has what was found in another radix, as in Java.
        if (radix != 0) numberRadix = radix;
        if (!hasNext(pattern)) return false;
        try {
            number = number(kind, known, radix);
        } catch (NumberFormatException e) {
            return false;
        }
        return true;
    }

    private Object nextNumber(char kind, Class<?> of, int radix) {
        Pattern pattern = patternFor(kind, radix);
        Object number = this.number;
        if (of.isInstance(number) && (radix == 0 || numberRadix == radix)) {
            open();
            goPastKnown();
            return number;
        }
        forget();
        String text = next(pattern);
        try {
            return number(kind, text, radix);
        } catch (NumberFormatException e) {
            at = matcher.start();
            throw new InputMismatchException(e.getMessage());
        }
    }

    public boolean hasNextByte() {
        return hasNextByte(radix);
    }

    public boolean hasNextByte(int radix) {
        return hasNumber('B', radix);
    }

    public byte nextByte() {
        return nextByte(radix);
    }

    public byte nextByte(int radix) {
        return (Byte) nextNumber('B', Byte.class, radix);
    }

    public boolean hasNextShort() {
        return hasNextShort(radix);
    }

    public boolean hasNextShort(int radix) {
        return hasNumber('S', radix);
    }

    public short nextShort() {
        return nextShort(radix);
    }

    public short nextShort(int radix) {
        return (Short) nextNumber('S', Short.class, radix);
    }

    public boolean hasNextInt() {
        return hasNextInt(radix);
    }

    public boolean hasNextInt(int radix) {
        return hasNumber('I', radix);
    }

    public int nextInt() {
        return nextInt(radix);
    }

    public int nextInt(int radix) {
        return (Integer) nextNumber('I', Integer.class, radix);
    }

    public boolean hasNextLong() {
        return hasNextLong(radix);
    }

    public boolean hasNextLong(int radix) {
        return hasNumber('J', radix);
    }

    public long nextLong() {
        return nextLong(radix);
    }

    public long nextLong(int radix) {
        return (Long) nextNumber('J', Long.class, radix);
    }

    public boolean hasNextFloat() {
        return hasNumber('F', 10);
    }

    public float nextFloat() {
        return (Float) nextNumber('F', Float.class, 0);
    }

    public boolean hasNextDouble() {
        return hasNumber('D', 10);
    }

    public double nextDouble() {
        return (Double) nextNumber('D', Double.class, 0);
    }

    public boolean hasNextBigInteger() {
        return hasNextBigInteger(radix);
    }

    public boolean hasNextBigInteger(int radix) {
        return hasNumber('i', radix);
    }

    public BigInteger nextBigInteger() {
        return nextBigInteger(radix);
    }

    public BigInteger nextBigInteger(int radix) {
        return (BigInteger) nextNumber('i', BigInteger.class, radix);
    }

    public boolean hasNextBigDecimal() {
        return hasNumber('d', 10);
    }

    public BigDecimal nextBigDecimal() {
        return (BigDecimal) nextNumber('d', BigDecimal.class, 0);
    }

    // The streams. They and the program must not take turns in a way that surprises the other.

    public Stream<String> tokens() {
        open();
        return StreamSupport.<String>stream(new Rest<>(this, null), false).onClose(this::close);
    }

    public Stream<MatchResult> findAll(Pattern pattern) {
        Objects.requireNonNull(pattern);
        open();
        return StreamSupport.<MatchResult>stream(new Rest<>(this, pattern), false).onClose(this::close);
    }

    public Stream<MatchResult> findAll(String patString) {
        Objects.requireNonNull(patString);
        open();
        return findAll(pattern(patString));
    }

    /** The tokens, or the matches of a pattern. */
    private static final class Rest<T> extends Spliterators.AbstractSpliterator<T> {
        private final Scanner of;
        private final Pattern pattern;
        private int changes = -1;
        private boolean wasEmpty;

        Rest(Scanner of, Pattern pattern) {
            super(Long.MAX_VALUE, NONNULL | ORDERED | IMMUTABLE);
            this.of = of;
            this.pattern = pattern;
        }

        private void check() {
            if (changes >= 0 && changes != of.changes) throw new ConcurrentModificationException();
        }

        @SuppressWarnings("unchecked")
        public boolean tryAdvance(Consumer<? super T> action) {
            Objects.requireNonNull(action);
            if (pattern != null) of.open();
            check();
            Object next = pattern == null ? of.hasNext() ? of.next() : null : match();
            changes = of.changes;
            if (next == null) return false;
            action.accept((T) next);
            check();
            return true;
        }

        private MatchResult match() {
            if (wasEmpty) {
                // The next one begins later.
                while (of.at == of.text.length && !of.ended) of.fill();
                if (of.at == of.text.length) return null;
                of.at++;
            }
            if (!of.nextFound(pattern, 0)) return null;
            of.matched = false;
            wasEmpty = of.matcher.start() == of.matcher.end();
            return of.matcher.toMatchResult();
        }
    }
}
