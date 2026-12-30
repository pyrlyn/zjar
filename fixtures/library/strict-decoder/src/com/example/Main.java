package com.example;

import java.io.*; import java.util.*; import java.nio.charset.*;
public class Main { static String all(Reader r, int n) { StringBuilder t = new StringBuilder(); char[] c = new char[n]; for (int k = 0; k < 12; k++) try { int m = r.read(c); if (m < 0) { t.append(" end"); break; } t.append("[").append(new String(c, 0, m)).append("]"); } catch (IOException e) { t.append(" !").append(e); break; } catch (IllegalStateException e) { break; } return t.toString(); }
    public static void main(String[] a) throws Exception {
        CharsetDecoder d = StandardCharsets.UTF_8.newDecoder();
        System.out.println(d.charset() + " " + d.malformedInputAction() + " " + d.unmappableCharacterAction() + " " + d.replacement() + " " + d.averageCharsPerByte() + " " + d.maxCharsPerByte() + " " + d.isAutoDetecting());
        try { d.onMalformedInput(null); } catch (Exception e) { System.out.println(e); } try { d.onUnmappableCharacter(null); } catch (Exception e) { System.out.println(e); } System.out.println(d.onMalformedInput(CodingErrorAction.REPLACE) == d);
        try { new InputStreamReader(new ByteArrayInputStream(new byte[0]), (CharsetDecoder) null); } catch (Exception e) { System.out.println(e); } try { new InputStreamReader(null, d); } catch (Exception e) { System.out.println(e); }
        System.out.println(new InputStreamReader(new ByteArrayInputStream(new byte[0]), d).getEncoding());
        for (String cs : new String[] {"UTF-8", "US-ASCII", "ISO-8859-1", "UTF-16", "UTF-16BE", "UTF-16LE"}) { d = Charset.forName(cs).newDecoder();
            System.out.println(cs + d.averageCharsPerByte() + " " + d.maxCharsPerByte() + d.replacement().length()); }
        byte[][] in = {{'a','b',(byte)0xff,'c','d','e'}, {'a',(byte)0xc3,(byte)0xa9,(byte)0xc3}, {'a',(byte)0xe2,(byte)0x82}, {'a',(byte)0xe2,(byte)0x82,'x','y'}, {'a',(byte)0xe2,'x','y'}, {'a',(byte)0xf0,(byte)0x9f,(byte)0x98,(byte)0x80,'b'}, {'a',(byte)0xf0,(byte)0x9f,(byte)0x98,'b'}, {'a',(byte)0xed,(byte)0xa0,(byte)0x80,'b'}, {'a',(byte)0xf4,(byte)0x90,(byte)0x80,(byte)0x80,'b'}, {'a',(byte)0xc0,(byte)0x80,'b'}, {'a',(byte)0xe0,(byte)0x80,(byte)0x80}, {'a','b','c',(byte)0xff,(byte)0xff,(byte)0xfe,'d'}, {(byte)0xd8,0,0,'a','b'}, {0,'a',(byte)0xdc,0,0,'b'}, {(byte)0xff,(byte)0xfe,'a',0,'b'}, {(byte)0xd8,0,(byte)0xdc,0,0,'c'}};
        for (byte[] b : in) for (String cs : new String[] {"UTF-8", "US-ASCII", "UTF-16", "UTF-16LE"}) for (int act = 0; act < 3; act++) for (int n : new int[] {1, 2, 3, 9}) { CodingErrorAction x = act == 0 ? CodingErrorAction.REPORT : act == 1 ? CodingErrorAction.IGNORE : CodingErrorAction.REPLACE;
            System.out.println(Arrays.toString(b) + cs + x + n + all(new InputStreamReader(new ByteArrayInputStream(b), Charset.forName(cs).newDecoder().onMalformedInput(x)), n)); }
    } }
