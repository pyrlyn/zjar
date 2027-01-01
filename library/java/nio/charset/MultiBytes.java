package java.nio.charset;

/** What a charset with one byte or more for each character has: its tables, and how Java decodes it. */
final class MultiBytes {
    /** The characters of one byte, U+FFFD for none. Null where there are only pairs. */
    final char[] single;
    final PairBytes pairs;
    /** The bytes before the two of the tables in `more`, the first in the lower half. A table can be null, of which Java knows only the byte. */
    final int[] before;
    final PairBytes[] more;

    MultiBytes(String name) {
        String first = CharsetTables.single(name);
        single = first == null || name.equals("x-IBM300") || name.equals("x-IBM834") || name.equals("x-JIS0208") || name.startsWith("JIS_X0212") ? null : new SingleBytes(first).characters;
        pairs = new PairBytes(CharsetTables.pairs(name) == null ? name + "/0E" : name, single);
        String planes = name.equals("x-EUC-TW") ? "234567F" : name.equals("x-IBM964") ? "2CD" : "";
        boolean three = name.equals("x-euc-jp-linux") || CharsetTables.pairs(name + "/8F") != null;
        before = new int[three ? 1 : planes.length()];
        more = new PairBytes[before.length];
        if (three) {
            before[0] = 0x8F;
            more[0] = name.equals("x-euc-jp-linux") ? null : new PairBytes(name + "/8F", null);
        }
        for (int i = 0; i < planes.length(); i++) {
            before[i] = 0xA08E | Character.digit(planes.charAt(i), 16) << 8;
            more[i] = new PairBytes(name + "/8EA" + planes.charAt(i), null);
        }
    }
}
