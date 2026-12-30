package com.example;

import java.io.*; import java.util.*; import java.nio.charset.*;
public class Main {    static final File DIR = directory();

    static File directory() {
        try {
            File made = File.createTempFile("zjar", "");
            if (!made.delete() || !made.mkdir()) throw new IOException(made.getPath());
            return made;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static void remove(File file) {
        File[] all = file.listFiles();
        if (all != null) for (File one : all) remove(one);
        file.delete();
    }

    public static void main(String[] a) throws Exception { File f = new File(DIR, "f");
        for (byte[] b : new byte[][] {"ab cd\nx\u00e9 yz\n".getBytes("UTF-8"), {'a',' ','b',(byte)0xff,'c',' ','d','\n','e'}, {'a',' ','b',(byte)0xc3}, {'a',' ',(byte)0xc3}, {(byte)0xff,'a'}}) {
            try (FileOutputStream o = new FileOutputStream(f)) { o.write(b); }
            for (int k = 0; k < 4; k++) { Scanner s = k == 0 ? new Scanner(f) : k == 1 ? new Scanner(f, "UTF-8") : k == 2 ? new Scanner(f, StandardCharsets.US_ASCII) : new Scanner(new FileInputStream(f)); StringBuilder t = new StringBuilder(k + ":"); while (s.hasNext()) t.append(s.next()).append('|');
                System.out.println(t + " " + s.ioException()); }
        }
        Scanner s = new Scanner(f, "UTF-8"); try { s.nextLine(); } catch (Exception e) { System.out.println(e + " " + s.ioException()); }
        byte[] big = new byte[5000]; Arrays.fill(big, (byte) 'x'); for (int i = 9; i < 5000; i += 10) big[i] = ' '; big[3000] = (byte) 0xff;
        try (FileOutputStream o = new FileOutputStream(f)) { o.write(big); }
        s = new Scanner(f); int n = 0; while (s.hasNext()) { n++; s.next(); } System.out.println(n + " " + s.ioException()); remove(DIR); } }
