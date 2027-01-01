package java.nio.charset;

import java.util.HashMap;
import java.util.Map;

/** A charset of Java that is not in `StandardCharsets`. */
final class OtherCharset extends Charset {
    private static final Map<String, OtherCharset> KNOWN = new HashMap<>();
    /** What the Chinese charsets with escape sequences read: GB 2312 and the first three planes of CNS 11643. */
    private static final String[] CHINA = {"GB2312", "x-EUC-TW", "x-EUC-TW/8EA2", "x-EUC-TW/8EA3"};
    /** What one of them writes. */
    private static final String[] TAIWAN = {"x-EUC-TW", "x-EUC-TW/8EA2", "x-EUC-TW/8EA3"};

    /** Of a charset with one byte for each character. */
    private SingleBytes single;
    /** Of a charset that has also characters of more bytes. */
    private MultiBytes multi;
    private FourBytes four;
    /** Of a charset with escape sequences: all characters of two bytes, those of the shift first. */
    private PairBytes[] planes;
    /** Those that a Chinese one of them reads, which are more than it writes. */
    private PairBytes[] readable;

    private OtherCharset(String name, String[] aliases) {
        super(name, aliases);
    }

    static synchronized OtherCharset of(String name, String[] aliases) {
        OtherCharset charset = KNOWN.get(name);
        if (charset == null) KNOWN.put(name, charset = new OtherCharset(name, aliases));
        return charset;
    }

    @Override
    public boolean contains(Charset cs) {
        return OtherCharsets.contains(name(), cs);
    }

    @Override
    public boolean canEncode() {
        return !name().equals("ISO-2022-CN") && !name().equals("x-JISAutoDetect");
    }

    private SingleBytes single() {
        if (single == null) single = new SingleBytes(CharsetTables.single(name()));
        return single;
    }

    private FourBytes four() {
        if (four == null) four = new FourBytes();
        return four;
    }

    private boolean isEscape() {
        return CharsetTables.pairs(name() + "/1B2442") != null;
    }

    private boolean isPlane() {
        return name().contains("ISO-2022");
    }

    private PairBytes[] planes() {
        if (planes == null) {
            String[] names = switch (name()) {
                case "ISO-2022-KR" -> new String[] {"EUC-KR"};
                case "x-ISO-2022-CN-GB" -> new String[] {"GB2312"};
                case "x-ISO-2022-CN-CNS" -> TAIWAN;
                default -> new String[] {name() + "/1B2442", name() + "/1B242844"};
            };
            planes = read(names);
        }
        return planes;
    }

    private static PairBytes[] read(String[] names) {
        PairBytes[] all = new PairBytes[names.length];
        for (int i = 0; i < names.length; i++) if (CharsetTables.pairs(names[i]) != null) all[i] = new PairBytes(names[i], null);
        return all;
    }

    private boolean isShift() {
        return CharsetTables.pairs(name() + "/0E") != null;
    }

    private boolean isMulti() {
        return CharsetTables.pairs(name()) != null;
    }

    private MultiBytes multi() {
        if (multi == null) multi = new MultiBytes(name());
        return multi;
    }

    private MultiDecoder multiDecoder() {
        float average = 0.5f;
        MultiDecoder.Style style = multi().single == null ? MultiDecoder.Style.PLAIN : MultiDecoder.Style.USUAL;
        boolean isRoomFirst = true;
        String bad = "";
        switch (name()) {
            case "x-IBM1383", "x-IBM970":
                style = MultiDecoder.Style.PLAIN;
                bad = "\u008E\u008F";
                break;
            case "x-SJIS_0213", "x-MS932_0213":
                style = MultiDecoder.Style.SHORT;
                isRoomFirst = false;
                break;
            case "x-EUC-TW":
                average = 2;
                style = MultiDecoder.Style.TAIWAN;
                isRoomFirst = false;
                break;
            case "x-IBM964", "x-IBM33722":
                average = 1;
                style = MultiDecoder.Style.STRICT;
                isRoomFirst = false;
                bad = name().equals("x-IBM964") ? "\u008F\u00A0\u00FF" : "\u00A0\u00FF";
                break;
            case "x-euc-jp-linux":
                average = 1;
                style = MultiDecoder.Style.PLAIN;
                isRoomFirst = false;
                break;
            case "EUC-JP", "x-eucJP-Open", "x-IBM29626C", "Big5-HKSCS", "x-Big5-HKSCS-2001", "x-MS950-HKSCS", "x-MS950-HKSCS-XP":
                style = MultiDecoder.Style.PLAIN;
                isRoomFirst = false;
                break;
            default:
        }
        return new MultiDecoder(this, multi(), average, average > 1 ? 2 : 1, style, isRoomFirst, bad);
    }

    @Override
    public CharsetDecoder newDecoder() {
        String name = name();
        if (name.contains("UTF-16")) return StandardDecoder.of(this);
        if (name.contains("UTF-32")) return new Utf32Decoder(this);
        if (name.equals("CESU-8")) return new Cesu8Decoder(this);
        if (name.equals("GB18030")) return new FourDecoder(this, four());
        if (name.equals("x-ISCII91")) return new IndianDecoder(this);
        if (name.equals("x-JISAutoDetect")) return new DetectingDecoder(this);
        if (isShift()) return new ShiftDecoder(this, multi());
        if (isMulti()) return multiDecoder();
        if (isEscape()) return new EscapeDecoder(this, planes()[0], planes()[1]);
        if (name.equals("ISO-2022-KR")) return new PlaneDecoder(this, planes());
        if (isPlane()) {
            if (readable == null) readable = read(CHINA);
            return new PlaneDecoder(this, readable);
        }
        return new SingleDecoder(this, single());
    }

    @Override
    public CharsetEncoder newEncoder() {
        String name = name();
        if (name.contains("UTF-16")) return StandardEncoder.of(this);
        if (name.contains("UTF-32")) return new Utf32Encoder(this);
        if (name.equals("CESU-8")) return new Cesu8Encoder(this);
        if (name.equals("GB18030")) return new FourEncoder(this, four());
        if (name.equals("x-ISCII91")) return new IndianEncoder(this);
        if (isShift()) return new ShiftEncoder(this, multi());
        if (isMulti()) {
            float average = name.equals("x-EUC-TW") ? 4 : name.equals("EUC-JP") || name.equals("x-eucJP-Open") || name.startsWith("x-IBM29") || name.equals("x-IBM33722") || name.equals("x-IBM964") ? 3 : 2;
            int unknown = switch (name) {
                case "JIS_X0212-1990" -> 0x2244;
                case "x-JIS0208" -> 0x2129;
                case "x-IBM300" -> 0x426F;
                case "x-IBM834" -> 0xFEFE;
                default -> 0;
            };
            byte[] replacement = unknown == 0 ? new byte[] {'?'} : new byte[] {(byte) (unknown >> 8), (byte) unknown};
            return new MultiEncoder(this, multi(), average, name.equals("x-IBM33722") || name.equals("x-IBM964") ? 4 : average, replacement);
        }
        if (isEscape()) return new EscapeEncoder(this, planes()[0], planes()[1]);
        if (!canEncode()) throw new UnsupportedOperationException();
        if (isPlane()) return new PlaneEncoder(this, planes(), name.endsWith("KR") ? "\033$)C" : name.endsWith("GB") ? "\033$)A" : "\033$)G");
        return new SingleEncoder(this, single());
    }
}
