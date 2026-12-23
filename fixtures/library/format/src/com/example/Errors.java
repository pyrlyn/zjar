package com.example;

import java.util.DuplicateFormatFlagsException;
import java.util.FormatFlagsConversionMismatchException;
import java.util.FormatterClosedException;
import java.util.IllegalFormatCodePointException;
import java.util.IllegalFormatConversionException;
import java.util.IllegalFormatException;
import java.util.IllegalFormatFlagsException;
import java.util.IllegalFormatPrecisionException;
import java.util.IllegalFormatWidthException;
import java.util.Locale;
import java.util.MissingFormatArgumentException;
import java.util.MissingFormatWidthException;
import java.util.UnknownFormatConversionException;
import java.util.UnknownFormatFlagsException;

/** Formats that are wrong or unusual, and the exceptions for them. */
final class Errors {
    private static final String[] FORMATS = {
        // The end, and what is no conversion.
        "", "abc", "%", "abc%", "%q", "%5", "%5.", "%5.3", "%.d", "%-", "% ", "%$d", "%1$", "%-1$5d", "%1$1$d", "%1 d", "%\u00e9", "%\ud83d\ude00", "%\0", "%\0d", "%d\0%d", "%ll", "%Lx", "%D", "%F", "%N", "%O", "%i", "a%zb", "%[", "%`", "%{", "%@",
        "%t", "%T", "%tq", "%Tq", "%t%", "%t1", "%5t", "%hd", "%tYd",
        // Numbers of arguments.
        "%d %d", "%1$d %1$d", "%2$d %1$d %d %d %d %d", "%<d", "%d %<d", "%2$s %s %<s %s %s", "%0$d", "%01$d", "%0005$d", "%4$d", "%2147483647$d", "%2147483648$d", "%99999999999999999999$d", "%1$<s", "%<1$s", "%s%<<s", "%5<s", "%s%<5s",
        "%s%<-5S|", "%n%<s", "%d%%%<d", "%2$-5.3f", "%3$-+,10.3f", "%4$-+,10.3e", "%4$S", "%4$TA", "%4$tA", "%4$%", "%4$n",
        // Widths and precisions.
        "%-d", "%0d", "%-s", "%-S", "%-+s", "%-b", "%-c", "%-tY", "%-TY", "%-x", "%-2$d", "%-e", "%0a", "%-%", "%-3$%", "%05d", "%00005d", "%1$05d", "%2147483647q", "%2147483648d", "%21474836470d", "%.2147483648f", "%99999999999999999999d", "%.2d", "%5.2x", "%.1c",
        "%5.1tY", "%.0s|", "%.-1s", "%5n", "%-5n", "%.1n", "%5.1n", "%.3%", "%5.3%",
        // Flags.
        "%--5d", "%##x", "%++d", "%  d", "%00d", "%,,d", "%((d", "%-05d", "%0-5d", "%-0,5d", "%+ d", "% +d", "%-+ d", "%-+ 5d", "%+ E", "%-#+ 0,(9G", "%-05.2d", "%-05e", "%#d", "%#5s", "%-#5s", "%#h", "%#b", "%#c", "%#S", "%#g", "%#tY", "%+s", "% s",
        "%05s", "%,s", "%(s", "%+-5s", "%,b", "%05h", "%05c", "%+c", "%+tY", "%05tY", "%,tY", "%(tY", "% tY", "%,x", "%, o", "%0,x", "%,e", "%,(e", "%,a", "%(a", "%(,a", "%#n", "%+n", "%05n", "%-n", "%+%", "%05%", "%-05%", "%<%", "%<n", "%-5%|",
        // The first error counts, before anything is written.
        "%s %q", "%q %-d", "%-d %q", "%#d %d", "%d %f", "%9$d %q",
    };

    private Errors() {
    }

    /** Tells when it is asked for its text. */
    private static final class Told {
        @Override
        public String toString() {
            System.out.print("(asked)");
            return "told";
        }
    }

    private static void number(int i) {
        try {
            switch (i) {
                case 0 -> throw new IllegalFormatFlagsException(null);
                case 1 -> throw new DuplicateFormatFlagsException(null);
                case 2 -> throw new UnknownFormatFlagsException(null);
                case 3 -> throw new MissingFormatWidthException(null);
                case 4 -> throw new MissingFormatArgumentException(null);
                case 5 -> throw new UnknownFormatConversionException(null);
                case 6 -> throw new IllegalFormatConversionException('c', null);
                case 7 -> throw new FormatFlagsConversionMismatchException(null, 'c');
                case 8 -> String.format(null);
                case 9 -> String.format(null, 1);
                default -> ((String) null).formatted(1);
            }
        } catch (IllegalFormatException | NullPointerException e) {
            System.out.println(i + " " + e);
        }
    }

    static void main() {
        for (String format : FORMATS) {
            String text;
            try {
                text = "[" + String.format(Locale.ROOT, format, 1, "two", 3.5) + "]";
            } catch (IllegalFormatException e) {
                text = e.toString();
            }
            System.out.println(format + " " + text);
        }
        for (String format : new String[] {"%s%s", "%s%d", "%s%q", "%s%9$s"}) {
            try {
                System.out.println(String.format(format, new Told(), "x"));
            } catch (IllegalFormatException e) {
                System.out.println(e);
            }
        }
        // No arguments at all are as many as are asked for.
        System.out.println(String.format("%s %d %1$s %7$x %<c", (Object[]) null));
        IllegalFormatFlagsException flags = new IllegalFormatFlagsException("x");
        DuplicateFormatFlagsException twice = new DuplicateFormatFlagsException("x");
        UnknownFormatFlagsException unknown = new UnknownFormatFlagsException("x");
        MissingFormatWidthException width = new MissingFormatWidthException("x");
        MissingFormatArgumentException argument = new MissingFormatArgumentException("x");
        UnknownFormatConversionException conversion = new UnknownFormatConversionException("x");
        IllegalFormatPrecisionException precision = new IllegalFormatPrecisionException(-3);
        IllegalFormatWidthException wrongWidth = new IllegalFormatWidthException(4);
        IllegalFormatCodePointException codePoint = new IllegalFormatCodePointException(-77);
        IllegalFormatConversionException of = new IllegalFormatConversionException('c', int[].class);
        FormatFlagsConversionMismatchException mismatch = new FormatFlagsConversionMismatchException("f", 'c');
        System.out.println(flags.getFlags() + twice.getFlags() + unknown.getFlags() + width.getFormatSpecifier() + argument.getFormatSpecifier() + conversion.getConversion());
        System.out.println(precision.getPrecision() + " " + wrongWidth.getWidth() + " " + codePoint.getCodePoint() + " " + of.getConversion() + of.getArgumentClass() + " " + mismatch.getFlags() + mismatch.getConversion());
        for (RuntimeException e : new RuntimeException[] {flags, twice, unknown, width, argument, conversion, precision, wrongWidth, codePoint, of, mismatch, new FormatterClosedException()}) {
            System.out.println(e + " " + (e instanceof IllegalFormatException) + (e instanceof IllegalArgumentException) + (e instanceof IllegalStateException));
        }
        for (int i = 0; i < 11; i++) {
            number(i);
        }
    }
}
