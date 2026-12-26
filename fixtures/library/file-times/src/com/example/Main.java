package com.example;

import java.nio.file.attribute.*; import java.util.*; import java.util.concurrent.TimeUnit;
public class Main {
    interface C { Object get() throws Exception; }
    static void t(String n, C c) { try { System.out.println(n + ": " + c.get()); } catch (Throwable e) { System.out.println(n + " ! " + e); } }
    public static void main(String[] a) {
        long[] v = {0, 1, -1, 999, 1000, 1001, -999, -1000, 59, 60, 86399, 86400, -86400, -86401, 951782400L, 1709164800L, 1709251200L, 4102444800L, -62135596800L, -62135596801L, -62167219200L, 253402300799L, 253402300800L, 1766844000123L, 1766844000123456L, 1766844000123456789L, Long.MAX_VALUE, Long.MIN_VALUE, Long.MAX_VALUE / 1000, Long.MIN_VALUE / 60, 31556889864403199L, 31556889864403200L, -31557014167219200L, -31557014167219201L, 366, 1 << 30, -5000000000L, 106751991167L, 365242134247L};
        List<FileTime> all = new ArrayList<>();
        for (long x : v) for (TimeUnit u : TimeUnit.values()) { FileTime f = FileTime.from(x, u); all.add(f); StringBuilder b = new StringBuilder(); for (TimeUnit w : TimeUnit.values()) b.append(f.to(w)).append(' ').append(w.convert(x, u)).append(' ');
            System.out.println(x + " " + u + " " + f + " " + f.hashCode() + " " + f.toMillis() + " " + b + u.toNanos(x) + " " + u.toMicros(x) + " " + u.toMillis(x) + " " + u.toSeconds(x) + " " + u.toMinutes(x) + " " + u.toHours(x) + " " + u.toDays(x)); }
        Random r = new Random(3); for (int i = 0; i < 800; i++) { TimeUnit u = TimeUnit.values()[r.nextInt(7)]; long x = r.nextLong() >> r.nextInt(64); FileTime f = FileTime.from(x, u); all.add(f); System.out.println(x + " " + u + " " + f + " " + f.hashCode()); }
        long h = 0; for (FileTime x : all) { int s = 0; for (FileTime y : all) { int c = x.compareTo(y); if (x.equals(y) != (c == 0)) System.out.println("eq " + x + y); s += Integer.signum(c); } System.out.println(s); }
        t("null", () -> FileTime.from(1, null)); t("null2", () -> FileTime.fromMillis(1).to(null)); t("null3", () -> TimeUnit.DAYS.convert(1, null)); t("m", () -> FileTime.fromMillis(-1)); t("eq", () -> FileTime.fromMillis(1).equals("x")); t("cmp", () -> FileTime.fromMillis(1).compareTo(null));
        for (String s : new String[] {"rwxr-x---", "---------", "rwxrwxrwx", "rwx", "rwxrwxrwr", "xwrxwrxwr", "", "r--r--r--"}) t(s, () -> PosixFilePermissions.fromString(s) + PosixFilePermissions.toString(PosixFilePermissions.fromString(s)) + PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString(s)).name() + PosixFilePermissions.toString(PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString(s)).value()));
        t("np", () -> PosixFilePermissions.fromString(null)); t("np2", () -> PosixFilePermissions.toString(null)); t("np3", () -> PosixFilePermissions.asFileAttribute(null)); t("np4", () -> PosixFilePermissions.asFileAttribute(new HashSet<>(Arrays.asList((PosixFilePermission) null)))); t("ro", () -> PosixFilePermissions.asFileAttribute(EnumSet.allOf(PosixFilePermission.class)).value().add(null));
    }
}
