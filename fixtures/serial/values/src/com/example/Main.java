package com.example;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.UncheckedIOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.UndeclaredThrowableException;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;
import java.net.HttpRetryException;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryIteratorException;
import java.security.PrivilegedActionException;
import java.util.Currency;
import java.util.Date;
import java.util.IllformedLocaleException;
import java.util.Locale;
import java.util.Random;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/** What the streams have for numbers, names and addresses, and what is said about wrong ones. */
public class Main {
    static byte[] bytes(Object o) throws Exception {
        ByteArrayOutputStream to = new ByteArrayOutputStream();
        new ObjectOutputStream(to).writeObject(o);
        return to.toByteArray();
    }

    /** With another object in the place of one. */
    static byte[] bytes(Object o, Object from, Object with) throws Exception {
        ByteArrayOutputStream to = new ByteArrayOutputStream();
        new Replacing(to, from, with).writeObject(o);
        return to.toByteArray();
    }

    static final class Replacing extends ObjectOutputStream {
        private final Object from, with;

        Replacing(ByteArrayOutputStream to, Object from, Object with) throws IOException {
            super(to);
            this.from = from;
            this.with = with;
            enableReplaceObject(true);
        }

        protected Object replaceObject(Object o) {
            return o == from ? with : o;
        }
    }

    static Object read(byte[] from) throws Exception {
        return new ObjectInputStream(new ByteArrayInputStream(from)).readObject();
    }

    static String text(byte[] from) {
        return new String(from, StandardCharsets.ISO_8859_1);
    }

    /** With another text in the place of the last one like it. */
    static byte[] edited(byte[] from, String old, String with) {
        String all = text(from);
        int at = all.lastIndexOf(old);
        if (at < 0) throw new IllegalArgumentException(old);
        return (all.substring(0, at) + with + all.substring(at + old.length())).getBytes(StandardCharsets.ISO_8859_1);
    }

    /** The end of the stream from the text on is replaced. */
    static byte[] cut(byte[] from, String old, String with) {
        String all = text(from);
        return (all.substring(0, all.indexOf(old)) + with).getBytes(StandardCharsets.ISO_8859_1);
    }

    static void tryRead(String name, byte[] from) {
        try {
            Object back = read(from);
            System.out.println(name + ": " + back + (back instanceof Throwable ? ", cause " + ((Throwable) back).getCause() : ""));
        } catch (Throwable e) {
            System.out.println(name + ": " + e + ", cause " + e.getCause());
        }
    }

    static Object row(Object o) throws Exception {
        byte[] all = bytes(o);
        StringBuilder line = new StringBuilder();
        for (byte b : all) {
            char c = (char) (b & 0xFF);
            if (c >= ' ' && c < 127 && c != '\\') line.append(c);
            else line.append('\\').append(Integer.toHexString(c));
        }
        System.out.println(line);
        Object back = read(all);
        System.out.println("  " + back + " " + (back == o) + " " + back.equals(o));
        return back;
    }

    static void numbers() throws Exception {
        for (String one : new String[] {"0", "1", "-1", "255", "-256", "77777777777777777777", "-1234567890123456789012"}) {
            BigInteger number = new BigInteger(one), back = (BigInteger) row(number);
            System.out.println("  " + back.bitCount() + " " + back.bitLength() + " " + back.getLowestSetBit() + " " + back.hashCode() + " " + back.add(BigInteger.ONE));
        }
        for (String one : new String[] {"12.50", "0", "1E+9", "-123456789012345678901234567890.5"}) {
            BigDecimal back = (BigDecimal) row(new BigDecimal(one));
            System.out.println("  " + back.precision() + " " + back.scale() + " " + back.negate());
        }
        row(MathContext.DECIMAL32);
        byte[] one = bytes(BigInteger.valueOf(255));
        tryRead("sign 2", edited(one, "\0\0\0\1ur", "\0\0\0\2ur"));
        tryRead("sign 0", edited(one, "\0\0\0\1ur", "\0\0\0\0ur"));
        tryRead("no number", edited(one, "\0\0\0\1\377", "\0\0\0\0"));
        tryRead("zero byte first", edited(one, "\0\0\0\1\377", "\0\0\0\2\0\377"));
        tryRead("only a zero byte", edited(one, "\0\0\0\1\377", "\0\0\0\1\0"));
        tryRead("decimal without its number", cut(bytes(new BigDecimal("12.5")), "sr\0\24java.math.BigInteger", "px"));
        byte[] context = bytes(MathContext.DECIMAL32);
        tryRead("digits below 0", edited(context, "\0\0\0\7~", "\377\0\0\7~"));
        tryRead("no rounding", cut(context, "~r\0", "px"));
        row(new Date(5));
        Random random = new Random(5);
        random.nextGaussian();
        System.out.println(((Random) read(bytes(random))).nextGaussian() + " " + random.nextGaussian());
        System.out.println(((Random) read(bytes(random))).nextInt() + " " + random.nextInt());
        byte[] seed = bytes(new Random(5));
        seed[seed.length - 9] = (byte) 0x80;
        tryRead("seed below 0", seed);
        seed[seed.length - 9] = 1;
        System.out.println(((Random) read(seed)).nextInt() + " " + new Random(5).nextInt());
        row(TimeUnit.DAYS);
    }

    static void names() throws Exception {
        row(new File("a/b"));
        byte[] file = bytes(new File("a/b"));
        tryRead("file with other separators", edited(edited(file, "a/b", "a\\b"), "\0/", "\0\\"));
        tryRead("file with too many", edited(file, "a/b", "//b"));
        row(Locale.US);
        row(Locale.ROOT);
        Locale many = new Locale.Builder().setLanguage("sr").setScript("Latn").setRegion("RS").setVariant("abcde").setUnicodeLocaleKeyword("nu", "thai").build();
        row(many);
        row(new Locale("ja", "JP", "JP"));
        row(new Locale("no", "NO", "NY"));
        row(new Locale("en", "US", "a_b c"));
        System.out.println(read(bytes(new Locale("sr"))) == read(bytes(new Locale("sr"))));
        byte[] locale = bytes(new Locale("xx"));
        tryRead("locale in capitals", edited(locale, "xx", "XX"));
        tryRead("locale with an old name", edited(locale, "xx", "iw"));
        System.out.println(read(edited(locale, "xx", "iw")).equals(new Locale("he")));
        tryRead("bad extension", edited(bytes(many), "u-nu-thai", "u-nu-tha!"));
        tryRead("own extension", edited(bytes(many), "u-nu-thai", "x-nu-thai"));
        row(Currency.getInstance("EUR"));
        tryRead("unknown currency", edited(bytes(Currency.getInstance("EUR")), "EUR", "EUQ"));
        Pattern pattern = (Pattern) read(bytes(Pattern.compile("a+b", Pattern.CASE_INSENSITIVE)));
        System.out.println(pattern + " " + pattern.flags() + " " + pattern.matcher("AAB").matches());
        for (Pattern one : new Pattern[] {Pattern.compile("(?i)a"), Pattern.compile("a", Pattern.UNICODE_CHARACTER_CLASS), Pattern.compile("(a", Pattern.LITERAL), Pattern.compile("")}) {
            Pattern back = (Pattern) read(bytes(one));
            System.out.println(one.flags() + " " + back.flags() + " " + back.matcher("(a").matches() + " " + back.matcher("A").find() + " " + back.flags());
        }
        Pattern wrong = (Pattern) read(edited(bytes(Pattern.compile("ab")), "ab", "(b"));
        try {
            System.out.println(wrong.pattern() + " " + wrong.flags());
            wrong.matcher("x");
        } catch (PatternSyntaxException e) {
            System.out.println(e.getMessage());
        }
    }

    static void addresses() throws Exception {
        row(new URI("http://a/b?c#d"));
        URI made = (URI) row(new URI("http", "u", "h", 80, "/p", "q", "f"));
        System.out.println("  " + made.getHost() + " " + made.getPort() + " " + made.getUserInfo() + " " + made.getPath() + " " + made.getQuery() + " " + made.getFragment());
        tryRead("bad URI", edited(bytes(new URI("http://a/b?c#d")), "a/b?", "a/ ?"));
        URL numbers = new URL("http://1.2.3.4:81/x");
        System.out.println(row(numbers).hashCode() == numbers.hashCode());
        System.out.println(row(numbers).hashCode() == numbers.hashCode());
        byte[] all = bytes(new URL("http://u@1.2.3.4:9/b?c#d"));
        URL url = (URL) read(all);
        System.out.println(url + " " + url.getUserInfo() + " " + url.getPath() + " " + url.getQuery() + " " + url.getAuthority() + " " + url.getPort() + " " + url.getRef() + " " + url.getFile() + " " + url.getHost());
        tryRead("unknown protocol", edited(all, "http", "htzp"));
        tryRead("no authority", edited(all, "t\0\13u@1.2.3.4:9", "p"));
        tryRead("no file", edited(all, "t\0\4/b?c", "p"));
        tryRead("bad port", edited(all, "u@1.2.3.4:9", "u@1.2.3.4:x"));
        for (String one : new String[] {"mailto:a@b", "file:/a/b", "jar:file:/a!/b"}) tryRead(one, bytes(new URL(one)));

        row(InetAddress.getByAddress("host", new byte[] {1, 2, 3, 4}));
        row(InetAddress.getByAddress(new byte[] {1, 2, 3, 4}));
        byte[] four = bytes(InetAddress.getByAddress("host", new byte[] {1, 2, 3, 4}));
        tryRead("family 1", edited(four, "\1\2\3\4\0\0\0\2", "\1\2\3\4\0\0\0\1"));
        tryRead("family 30", edited(four, "\1\2\3\4\0\0\0\2", "\1\2\3\4\0\0\0\36"));
        byte[] local = new byte[16];
        local[0] = (byte) 0xfe;
        local[1] = (byte) 0x80;
        local[15] = 1;
        row(InetAddress.getByAddress("host", local));
        row(Inet6Address.getByAddress("host", local, 3));
        byte[] six = bytes(Inet6Address.getByAddress("host", local, 3));
        tryRead("15 bytes", edited(six, "\0\0\0\20\376\200", "\0\0\0\17\376"));
        tryRead("scope not there", edited(six, "\0\0\0\3\1\0", "\0\0\0\3\0\0"));
        Inet6Address loop = Inet6Address.getByAddress("host", local, NetworkInterface.getByName("lo0"));
        row(loop);
        System.out.println(((Inet6Address) read(bytes(loop))).getScopedInterface() + " " + ((Inet6Address) read(bytes(loop))).getScopeId());
        Inet6Address none = (Inet6Address) read(edited(bytes(loop), "t\0\3lo0", "t\0\3zz9"));
        System.out.println(none + " " + none.getScopedInterface() + " " + none.getScopeId());

        row(InetSocketAddress.createUnresolved("h", 5));
        InetSocketAddress socket = new InetSocketAddress(InetAddress.getByAddress("q", new byte[] {1, 2, 3, 4}), 5);
        row(socket);
        byte[] name = bytes(InetSocketAddress.createUnresolved("h", 5));
        tryRead("no name and no address", edited(name, "t\0\1h", "p"));
        tryRead("big port", edited(name, "\0\0\0\5", "\1\0\0\5"));
        InetSocketAddress both = (InetSocketAddress) read(edited(bytes(socket), "px", "t\0\2hhx"));
        System.out.println(both + " " + both.getHostString() + " " + both.getHostName() + " " + both.equals(socket) + " " + both.isUnresolved());
    }

    static void exceptions() throws Exception {
        IOException io = new IOException("y");
        for (Throwable one : new Throwable[] {
            new ClassNotFoundException("x", io), new ClassNotFoundException("x"), new InvocationTargetException(io, "m"), new InvocationTargetException(null, "m"),
            new UndeclaredThrowableException(io, "m"), new UndeclaredThrowableException(null, "m"), new PrivilegedActionException(io), new PrivilegedActionException(null),
            new DirectoryIteratorException(io), new UncheckedIOException("m", io), new IllformedLocaleException("m", 3), new HttpRetryException("m", 3, "l")
        }) {
            one.setStackTrace(new StackTraceElement[0]);
            io.setStackTrace(new StackTraceElement[0]);
            byte[] all = bytes(one);
            System.out.println(one.getClass().getSimpleName() + " " + all.length + " " + java.util.Arrays.hashCode(all));
            tryRead("  back", all);
        }
        System.out.println(((IllformedLocaleException) read(bytes(new IllformedLocaleException("m", 3)))).getErrorIndex());
        HttpRetryException retry = (HttpRetryException) read(bytes(new HttpRetryException("m", 3, "l")));
        System.out.println(retry.responseCode() + " " + retry.getLocation() + " " + retry.getReason());
        Throwable other = new RuntimeException("other");
        for (Throwable one : new Throwable[] {new UncheckedIOException("m", io), new DirectoryIteratorException(io)}) {
            tryRead("other cause", bytes(one, io, other));
            tryRead("no cause", bytes(one, io, null));
        }
        PrivilegedActionException action = new PrivilegedActionException(io);
        try {
            System.out.println(read(bytes(action, io, null)));
            read(bytes(action, io, new Error("e")));
        } catch (ClassCastException e) {
            System.out.println("an error is no exception");
        }
    }

    public static void main(String[] args) throws Exception {
        numbers();
        names();
        addresses();
        exceptions();
    }
}
