package com.example;

import java.nio.charset.*; import java.nio.file.*; import java.util.*;
/** What readString and readAllLines say of bytes that are no text. */
public class Main {
  static Path r;
  static String of(byte[] b, Charset c, boolean lines) throws Exception { Files.write(r, b); try { return lines ? Files.readAllLines(r, c).toString().length() + "" : Files.readString(r, c).length() + ""; } catch (CharacterCodingException e) { return e.getClass().getSimpleName() + e.getMessage().replaceAll("[^0-9]", ""); } }
  public static void main(String[] a) throws Exception {
    r = Files.createTempFile("zjar", "");
    int[] some = {0x41, 0x80, 0x8f, 0x90, 0x9f, 0xa0, 0xbf, 0xc0, 0xc1, 0xc2, 0xdf, 0xe0, 0xe1, 0xed, 0xef, 0xf0, 0xf1, 0xf4, 0xf5, 0xff};
    int n = some.length;
    for (int len = 1; len <= 2; len++) for (int i = 0; i < Math.pow(n, len); i++) { byte[] b = new byte[len]; int x = i; String t = ""; for (int j = 0; j < len; j++) { b[j] = (byte) some[x % n]; t += Integer.toHexString(some[x % n]) + " "; x /= n; }
      System.out.println(t + of(b, StandardCharsets.UTF_8, false)); }
    Random random = new Random(9); for (int i = 0; i < 1500; i++) { byte[] b = new byte[4 + random.nextInt(3)]; String t = ""; for (int j = 0; j < b.length; j++) { b[j] = (byte) some[random.nextInt(n)]; if (random.nextInt(3) == 0) b[j] = (byte) 0x80; t += Integer.toHexString(b[j] & 255) + " "; } if (random.nextInt(2) == 0) b[0] = (byte) (0xf0 + random.nextInt(5)); t += (b[0] & 255); System.out.println(t + " " + of(b, StandardCharsets.UTF_8, false) + " " + of(b, StandardCharsets.UTF_8, true) + " " + of(b, StandardCharsets.UTF_16, false) + of(b, StandardCharsets.UTF_16LE, false) + of(b, StandardCharsets.US_ASCII, false)); }
    Files.delete(r);
  }
}
