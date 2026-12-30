package com.example;

import java.io.*;
import java.util.*;
import java.util.regex.*;
import java.util.stream.*;

/** Random calls of a `Scanner`: its text, and what each call gave and left. */
public class Main {
    static final String[] WORDS = {"a", "bc", "12", "-7", "+5", "1,234", "12,34", "1,234,567", "-1,234", "0x1F", "ff", "FF", "a,bcd", "0", "007", "0,123", "300", "40000", "-129", "99999999999", "99999999999999999999", "1.5", "-1.5e3", "1,234.5E-2", ".5", "5.", ".", "1.e5", "NaN", "-NaN", "Infinity", "\u221e", "-\u221e", "infinity", "true", "FALSE", "truex", "1e400", "0x1.8p3", "0x1.8", "0x.8p1", "-", "+", "e5", "\u0661\u0662", "-\u0661.\u0665", "1\u0662", "\uD83D\uDE00", "x,y", "1.5f", "1_0", "--1", "+-1", "1,2345", "1234,567", "123,456.7", "zz", "\uFF11"};
    static final String[] GAPS = {" ", " ", " ", " ", "  ", "\n", "\r\n", "\r", "\n\n", "\t", ",", ", ", ";", "", "\u2028", "\u0085", "\u00a0", " \n ", "\u3000"};
    static final String[] PATTERNS = {"a", "[a-z]+", "\\d+", "(\\d)(\\d)?", ".", ".*", "x*", "$", "^", "\\b", "\\s*", "\\s+", ",", "\\s*,\\s*", " ", "(?=\\d)", "\\n", "\\w+$", "b|c", "[^\\n]*\\n", "(?s).+", "zzz", "\\G.", "(?<=a).", "-?\\d+", "\\r\\n|\\n", ";|,", "\\z", ""};

    static final class Chunks extends Reader {
        final String text; final Random r; final StringBuilder log; int at; final boolean broken;
        Chunks(String text, Random r, StringBuilder log) { this.text = text; this.r = r; this.log = log; broken = r.nextInt(8) == 0; }
        public int read(char[] c, int off, int len) throws IOException {
            log.append("{").append(c.length).append(',').append(off).append(',').append(len).append('}');
            if (at == text.length()) { if (broken) throw new IOException("broken"); return -1; }
            int n = Math.min(Math.min(1 + r.nextInt(4), len), text.length() - at);
            if (r.nextInt(6) == 0) n = 0;
            text.getChars(at, at + n, c, off); at += n; return n;
        }
        public void close() { log.append("{close}"); }
    }

    static String of(Random r) {
        StringBuilder b = new StringBuilder();
        if (r.nextInt(40) == 0) b.append("w".repeat(990 + r.nextInt(60)));
        for (int n = r.nextInt(12); n >= 0; n--) { if (r.nextInt(8) != 0) b.append(WORDS[r.nextInt(WORDS.length)]); b.append(GAPS[r.nextInt(GAPS.length)]); }
        return b.toString();
    }

    static Object call(Scanner s, int op, Random r, StringBuilder log, Object[] keep) {
        String p = PATTERNS[r.nextInt(PATTERNS.length)];
        int radix = r.nextInt(3) != 0 ? 10 : r.nextInt(3) != 0 ? 16 : r.nextInt(40);
        switch (op) {
            case 0: return s.hasNext();
            case 1: return s.next();
            case 2: log.append(p); return s.hasNext(p);
            case 3: log.append(p); return s.next(p);
            case 4: return s.hasNextLine();
            case 5: return s.nextLine();
            case 6: log.append(p); return s.findInLine(p);
            case 7: log.append(p); int h = r.nextInt(12) - 1; log.append(h); return s.findWithinHorizon(p, h);
            case 8: log.append(p); s.skip(p); return "ok";
            case 9: log.append(p); s.useDelimiter(p); return "ok";
            case 10: log.append(radix); s.useRadix(radix); return s.radix();
            case 11: return s.hasNextBoolean();
            case 12: return s.nextBoolean();
            case 13: log.append(radix); return s.hasNextInt(radix);
            case 14: log.append(radix); return s.nextInt(radix);
            case 15: return s.hasNextInt();
            case 16: return s.nextInt();
            case 17: return s.hasNextByte();
            case 18: return s.nextByte();
            case 19: return s.hasNextShort();
            case 20: return s.nextShort();
            case 21: return s.hasNextLong();
            case 22: return s.nextLong();
            case 23: return s.hasNextFloat();
            case 24: return s.nextFloat();
            case 25: return s.hasNextDouble();
            case 26: return s.nextDouble();
            case 27: return s.hasNextBigInteger();
            case 28: return s.nextBigInteger();
            case 29: return s.hasNextBigDecimal();
            case 30: return s.nextBigDecimal();
            case 31: if (r.nextInt(4) == 0) s.reset(); return s.delimiter();
            case 32: if (r.nextInt(12) == 0) s.close(); return s.ioException();
            case 33: if (keep[0] == null) keep[0] = s.tokens().iterator(); return ((Iterator<?>) keep[0]).next();
            case 34: if (keep[1] == null) { log.append(p); keep[1] = s.findAll(p).spliterator(); }
                Object[] got = {"none"}; ((Spliterator<?>) keep[1]).tryAdvance(m -> { MatchResult x = (MatchResult) m; got[0] = x.start() + "-" + x.end() + x.group(); }); return got[0];
            case 35: log.append(p); return s.findAll(p).limit(3).map(x -> x.start() + "-" + x.end() + x.group()).collect(Collectors.toList());
            case 36: return s.tokens().limit(3).collect(Collectors.toList());
            default: return s.radix();
        }
    }

    static String state(Scanner s) {
        String t = s.toString();
        String m;
        try { MatchResult r = s.match(); m = r.start() + "-" + r.end() + "[" + r.group() + "]"; if (r.groupCount() > 0 && r.groupCount() < 3) m += "[" + r.group(1) + "]" + r.start(1); } catch (IllegalStateException e) { m = e.getMessage().substring(0, 2); }
        int i = t.indexOf("[position"), j = t.indexOf("[group sep");
        return " " + t.substring(i, j).replaceAll("[a-z ]", "") + t.substring(i, j).replaceAll("[^=a-z]|[b-eg-su-z]", "") + m;
    }

    public static void main(String[] args) {
        for (long n = 0; n < 1500; n++) {
            Random r = new Random(n);
            StringBuilder log = new StringBuilder();
            String text = of(r);
            Scanner s = r.nextInt(3) == 0 ? new Scanner(text) : new Scanner(new Chunks(text, r, log));
            if (r.nextInt(3) == 0) s.useDelimiter(PATTERNS[r.nextInt(PATTERNS.length)]);
            log.append(n).append(" ").append(text).append(s.delimiter()).append("\n");
            Object[] keep = new Object[2];
            int narrow = r.nextInt(4);
            for (int k = 0; k < 14; k++) {
                int op = narrow == 0 ? 13 + r.nextInt(18) : narrow == 1 ? r.nextInt(9) : r.nextInt(37);
                log.append(" ").append(op).append(":");
                // The numbers for the call come from the same place whatever it reads.
                try { log.append(call(s, op, r, log, keep)); } catch (RuntimeException e) { log.append("!").append(e); }
                log.append(state(s)).append("\n");
            }
            StringBuilder line = new StringBuilder();
            for (int i = 0; i < log.length(); i++) { char c = log.charAt(i); if (c == '\n' || c >= ' ' && c < 127) line.append(c); else line.append("\\u").append(Integer.toHexString(c)); }
            System.out.println(line);
        }
    }
}
