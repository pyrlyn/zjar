package com.example;

import java.io.*; import java.nio.*; import java.nio.file.*; import java.nio.file.attribute.*; import java.util.*; import java.nio.charset.*;
/** Attributes, owners and stores of files, as the system has them. */
public class Main {
    static String place = "";
    interface T { Object get() throws Exception; }
    static String clean(Object o) { if (o instanceof Map) { o = new TreeMap<Object,Object>((Map<?,?>) o) {{ for (String k : new String[]{"fileKey","ino","dev","ctime","lastAccessTime","creationTime","lastModifiedTime","rdev"}) if (containsKey(k)) put(k, get(k) == null ? "null" : k.equals("fileKey") ? "a key" : "a " + get(k).getClass().getSimpleName()); }}; }
        if (o instanceof Map && ((Map<?,?>) o).containsKey("permissions")) { @SuppressWarnings("unchecked") Map<Object,Object> its = (Map<Object,Object>) o; its.put("permissions", new TreeSet<Object>((Set<?>) its.get("permissions"))); }
        if (o instanceof Set) o = new TreeSet<Object>((Set<?>) o);
        return String.valueOf(o).replace(place, "D"); }
    static void p(String what, T t) { String s; try { s = clean(t.get()); } catch (Throwable e) { s = e.getClass().getName() + ": " + clean(e.getMessage()) + (e.getCause() == null ? "" : " / " + e.getCause()); } System.out.println(what + " -> " + s); }
    public static void main(String[] a) throws Exception {
        Path d = Files.createTempDirectory("v").toRealPath(), f = d.resolve("f.txt"), l = d.resolve("l"), no = d.resolve("no"), sub = Files.createDirectory(d.resolve("sub"));
        String ds = place = d.toString();
        Files.writeString(f, "hello"); Files.createSymbolicLink(l, f); Files.setPosixFilePermissions(f, PosixFilePermissions.fromString("rw-r-----"));
        LinkOption nf = LinkOption.NOFOLLOW_LINKS;
        p("views", () -> f.getFileSystem().supportedFileAttributeViews());
        for (String q : new String[]{"*", "basic:*", "posix:*", "unix:*", "owner:*", "user:*", "dos:*", "acl:*", "x:*", "size", "size,isDirectory", "size,*", "nope", "size,nope", "", "basic:", ":size", "posix:owner", "owner:owner", "posix:size", "posix:permissions,group", "unix:mode", "unix:mode,nlink,uid,gid", "unix:nope", "owner:nope", "basic:permissions", "a:b:c", "Size", "size, isDirectory", "user:x", "posix:", ",", "size,", "unix:*,mode", "owner:owner,owner"}) {
            p("read " + q, () -> Files.readAttributes(f, q)); p("get " + q, () -> { Object o = Files.getAttribute(f, q); return o instanceof FileTime ? "time" : o; }); }
        p("link", () -> Files.readAttributes(l, "isSymbolicLink,isOther", nf)); p("link f", () -> Files.readAttributes(l, "isSymbolicLink,size"));
        p("unix link", () -> Integer.toOctalString((Integer) Files.getAttribute(l, "unix:mode", nf)));
        p("no", () -> Files.readAttributes(no, "*").toString().replace(ds, "D")); p("no get", () -> { try { return Files.getAttribute(no, "size"); } catch (NoSuchFileException e) { return e.getMessage().replace(ds, "D"); } });
        p("null", () -> Files.readAttributes(f, (String) null)); p("null p", () -> Files.readAttributes(null, "*")); p("null o", () -> Files.readAttributes(f, "*", (LinkOption) null)); p("null os", () -> Files.readAttributes(f, "*", (LinkOption[]) null));
        p("owner", () -> Files.getOwner(f)); p("owner no", () -> { try { return Files.getOwner(no); } catch (NoSuchFileException e) { return e.getMessage().replace(ds, "D"); } });
        UserPrincipal me = Files.getOwner(f); GroupPrincipal g = Files.readAttributes(f, PosixFileAttributes.class).group();
        p("me", () -> me.getName() + " " + me.equals(Files.getOwner(sub)) + (me == Files.getOwner(f)) + me.equals(g) + me.equals(null) + (me.hashCode() == Files.getOwner(d).hashCode()) + (me instanceof GroupPrincipal) + (g instanceof UserPrincipal));
        p("group", () -> g + " " + g.getName());
        p("root", () -> Files.getOwner(Path.of("/")) + " " + Files.readAttributes(Path.of("/"), PosixFileAttributes.class).group());
        UserPrincipalLookupService ls = f.getFileSystem().getUserPrincipalLookupService();
        for (String n : new String[]{"root", "nobody", "daemon", "nosuchuser", "0", "12345678", "-2", "", "wheel"}) { p("user " + n, () -> ls.lookupPrincipalByName(n) + "|" + ls.lookupPrincipalByName(n).getName()); p("grp " + n, () -> ls.lookupPrincipalByGroupName(n)); }
        p("user null", () -> ls.lookupPrincipalByName(null)); p("grp null", () -> ls.lookupPrincipalByGroupName(null));
        p("nf name", () -> { try { ls.lookupPrincipalByName("nosuchuser"); return ""; } catch (UserPrincipalNotFoundException e) { return e.getName() + " " + e.getMessage(); } });
        p("eq", () -> ls.lookupPrincipalByName("root").equals(Files.getOwner(Path.of("/"))) + " " + ls.lookupPrincipalByName("0").equals(ls.lookupPrincipalByName("root")) + ls.lookupPrincipalByName("root").equals(ls.lookupPrincipalByGroupName("wheel")));
        p("setOwner me", () -> Files.setOwner(f, me) == f); p("setOwner root", () -> { try { return Files.setOwner(f, ls.lookupPrincipalByName("root")); } catch (FileSystemException e) { return e.getClass() + e.getMessage().replace(ds, "D"); } });
        p("setOwner null", () -> Files.setOwner(f, null)); p("setOwner group", () -> Files.setOwner(f, g)); p("setOwner other", () -> Files.setOwner(f, new UserPrincipal() { public String getName() { return "x"; } }));
        p("set size", () -> Files.setAttribute(f, "size", 4L));
        Object[][] sets = {{"lastModifiedTime", FileTime.fromMillis(1000)}, {"basic:lastAccessTime", FileTime.fromMillis(2000)}, {"creationTime", FileTime.fromMillis(500)}, {"posix:permissions", PosixFilePermissions.fromString("rwx------")}, {"posix:owner", me}, {"posix:group", g}, {"owner:owner", me}, {"unix:mode", 0640}, {"unix:mode", 0100640}, {"unix:mode", "x"}, {"unix:uid", 0}, {"unix:gid", "x"}, {"unix:nlink", 1}, {"permissions", new HashSet<Object>()}, {"lastModifiedTime", 5L}, {"lastModifiedTime", null}, {"posix:permissions", null}, {"posix:permissions", "x"}, {"posix:permissions", new HashSet<Object>(Arrays.asList("x"))}, {"nope", 1}, {"x:y", 1}, {"", 1}, {"*", 1}, {"owner:x", me}, {"owner:owner", null}, {"owner:owner", "x"}, {"posix:group", null}, {"user:hi", ByteBuffer.wrap(new byte[]{1, 2})}, {"user:hi", "x"}, {"user:hi2", new byte[]{1}}, {"posix:lastModifiedTime", FileTime.fromMillis(3000)}, {"unix:lastModifiedTime", FileTime.fromMillis(4000)}, {"unix:permissions", PosixFilePermissions.fromString("rwx---r--")}};
        for (Object[] s : sets) { p("set " + s[0] + " " + (s[1] == null ? null : s[1] instanceof ByteBuffer ? "ByteBuffer" : s[1].getClass().getSimpleName()), () -> Files.setAttribute(f, (String) s[0], s[1]) == f);
            System.out.println("   " + Files.getLastModifiedTime(f).toMillis() / 1000000000 + " " + Files.getPosixFilePermissions(f).size() + " " + Integer.toOctalString((Integer) Files.getAttribute(f, "unix:mode"))); }
        p("times", () -> Files.getAttribute(f, "lastModifiedTime") + " " + Files.getAttribute(f, "lastAccessTime") + " " + Files.getAttribute(f, "creationTime"));
        p("user:hi", () -> Arrays.toString((byte[]) Files.getAttribute(f, "user:hi")));
        p("user all", () -> Files.readAttributes(f, "user:*").keySet());
        p("set null", () -> Files.setAttribute(f, null, 1)); p("set no", () -> { try { return Files.setAttribute(no, "lastModifiedTime", FileTime.fromMillis(1)); } catch (NoSuchFileException e) { return e.getMessage().replace(ds, "D"); } });
        BasicFileAttributeView b = Files.getFileAttributeView(f, BasicFileAttributeView.class); PosixFileAttributeView pv = Files.getFileAttributeView(f, PosixFileAttributeView.class); FileOwnerAttributeView ov = Files.getFileAttributeView(f, FileOwnerAttributeView.class); UserDefinedFileAttributeView uv = Files.getFileAttributeView(f, UserDefinedFileAttributeView.class);
        p("names", () -> b.name() + pv.name() + ov.name() + uv.name() + (ov instanceof PosixFileAttributeView) + (b instanceof PosixFileAttributeView) + Files.getFileAttributeView(f, AclFileAttributeView.class) + Files.getFileAttributeView(f, DosFileAttributeView.class));
        p("view null", () -> Files.getFileAttributeView(f, null)); p("view null p", () -> Files.getFileAttributeView(null, BasicFileAttributeView.class)); p("view other", () -> Files.getFileAttributeView(f, FileAttributeView.class)); p("view no", () -> Files.getFileAttributeView(no, BasicFileAttributeView.class) != null);
        p("b.read", () -> b.readAttributes().size()); p("b.set", () -> { b.setTimes(FileTime.fromMillis(7000), null, null); return Files.getLastModifiedTime(f); }); p("b.set0", () -> { b.setTimes(null, null, null); return Files.getLastModifiedTime(f); });
        p("b.create", () -> { b.setTimes(null, null, FileTime.fromMillis(99000)); return b.readAttributes().creationTime() + " " + b.readAttributes().lastModifiedTime(); });
        p("pv", () -> { pv.setPermissions(PosixFilePermissions.fromString("r--------")); pv.setGroup(g); pv.setOwner(me); return pv.readAttributes().permissions() + " " + pv.getOwner() + " " + pv.readAttributes().group(); });
        pv.setPermissions(PosixFilePermissions.fromString("rw-------"));
        p("uv", () -> { uv.write("n", ByteBuffer.wrap("value".getBytes())); ByteBuffer bb = ByteBuffer.allocate(20); int n = uv.read("n", bb); return uv.list().contains("n") + " " + uv.size("n") + " " + n + " " + bb; });
        p("uv small", () -> uv.read("n", ByteBuffer.allocate(2))); p("uv none", () -> uv.size("zz")); p("uv read none", () -> uv.read("zz", ByteBuffer.allocate(9))); p("uv del", () -> { uv.delete("n"); return uv.list().contains("n"); }); p("uv del2", () -> { uv.delete("n"); return uv.list(); }); p("uv direct", () -> { uv.write("q", ByteBuffer.allocateDirect(3)); return uv.size("q"); }); p("uv ro", () -> uv.read("q", ByteBuffer.allocate(5).asReadOnlyBuffer())); p("uv null", () -> uv.size(null)); p("uv long", () -> uv.write("x".repeat(200), ByteBuffer.allocate(1))); p("uv empty", () -> uv.write("", ByteBuffer.allocate(1)));
        PosixFileAttributeView lv = Files.getFileAttributeView(l, PosixFileAttributeView.class, nf);
        p("lv", () -> lv.readAttributes().isSymbolicLink() + " " + lv.getOwner()); p("lv perm", () -> { lv.setPermissions(PosixFilePermissions.fromString("rwx------")); return lv.readAttributes().permissions(); }); p("lv time", () -> { lv.setTimes(FileTime.fromMillis(8000), null, null); return lv.readAttributes().lastModifiedTime() + " " + Files.getLastModifiedTime(f); }); p("lv own", () -> { lv.setOwner(me); return ""; });
        for (String n : new String[]{"a.txt", "a.html", "a.HTML", "a.png", "a.jpg", "a.jpeg", "a.gif", "a.json", "a.js", "a.css", "a.xml", "a.pdf", "a.zip", "a.jar", "a.java", "a.class", "a.md", "a.csv", "a.mp3", "a.mp4", "a.svg", "a.tar.gz", "a", ".txt", "a.", "a.nosuch", "a.bin", "a.gz", "a.doc", "a.docx", "a.webp", "a.c", "a.sh", "a.yaml", "a.log", "a.php", "a.wasm", "a.ico", "a.7z", "a.rtf"}) p("type " + n, () -> Files.probeContentType(Path.of(n)));
        p("type null", () -> Files.probeContentType(null)); p("type /", () -> Files.probeContentType(Path.of("/")));
        FileStore fs = Files.getFileStore(f);
        p("store", () -> fs.type() + " " + fs.isReadOnly() + " " + fs.supportsFileAttributeView("posix") + fs.supportsFileAttributeView("user") + fs.supportsFileAttributeView("acl") + fs.supportsFileAttributeView("unix") + fs.supportsFileAttributeView(UserDefinedFileAttributeView.class) + fs.supportsFileAttributeView(AclFileAttributeView.class) + fs.supportsFileAttributeView(PosixFileAttributeView.class) + " " + fs.getFileStoreAttributeView(FileStoreAttributeView.class) + " " + fs.getBlockSize());
        p("store names", () -> fs + " " + fs.name() + " " + fs.equals(Files.getFileStore(d)) + (fs.hashCode() == Files.getFileStore(d).hashCode()) + fs.equals(Files.getFileStore(Path.of("/dev/null"))) + " " + Files.getFileStore(Path.of("/dev/null")) + " " + Files.getFileStore(Path.of("/")));
        for (String n : new String[]{"totalSpace", "usableSpace", "unallocatedSpace", "blockSize", "x", "basic:totalSpace", ""}) p("store " + n, () -> ((Long) fs.getAttribute(n)) > 0);
        p("store no", () -> { try { return Files.getFileStore(no); } catch (NoSuchFileException e) { return e.getMessage().replace(ds, "D"); } });
        p("store sizes", () -> (fs.getTotalSpace() == f.toFile().getTotalSpace()) + " " + (fs.getTotalSpace() > fs.getUsableSpace()) + " " + (Math.abs(fs.getUsableSpace() - f.toFile().getUsableSpace()) < 1e9) + " " + (Math.abs(fs.getUnallocatedSpace() - f.toFile().getFreeSpace()) < 1e9));
        p("File no", () -> no.toFile().getTotalSpace() + " " + no.toFile().getFreeSpace() + " " + no.toFile().getUsableSpace() + " " + new File("a\0b").getTotalSpace()); p("roots", () -> Arrays.toString(File.listRoots())); p("url", () -> new File("/a b/c").toURL() + " " + new File("/").toURL()); p("url bad", () -> new File("a\0b").toURL());
        p("stores", () -> { int n = 0; boolean root = false; for (FileStore s : FileSystems.getDefault().getFileStores()) { n++; if (s.toString().startsWith("/ ")) root = true; } return (n > 1) + " " + root; });
        BasicFileAttributeView fixed = Files.getFileAttributeView(f, BasicFileAttributeView.class, nf);
        FileTime exact = FileTime.from(java.time.Instant.ofEpochSecond(1234567, 123456789));
        p("nofollow", () -> { fixed.setTimes(exact, exact, null); return fixed.readAttributes().lastModifiedTime(); });
        p("nofollow mode", () -> Files.setAttribute(f, "posix:permissions", PosixFilePermissions.fromString("rw-rw----"), nf) == f);
        p("mode", () -> Integer.toOctalString((Integer) Files.getAttribute(f, "unix:mode")));
        acl();
    }

    static void t(Runnable r) { try { r.run(); } catch (Exception e) { System.out.println(e); } }

    static void acl() throws Exception {
  System.out.println(Arrays.toString(AclEntryType.values()) + Arrays.toString(AclEntryFlag.values()) + Arrays.toString(AclEntryPermission.values()) + AclEntryPermission.LIST_DIRECTORY + AclEntryPermission.ADD_FILE + AclEntryPermission.ADD_SUBDIRECTORY);
  UserPrincipal root = FileSystems.getDefault().getUserPrincipalLookupService().lookupPrincipalByName("root"), two = FileSystems.getDefault().getUserPrincipalLookupService().lookupPrincipalByName("daemon");
  AclEntry.Builder b = AclEntry.newBuilder(); t(() -> b.build()); b.setType(AclEntryType.ALLOW); t(() -> b.build()); b.setPrincipal(root); AclEntry e = b.build(); System.out.println(e + "|" + e.type() + e.principal() + e.permissions() + e.flags());
  System.out.println(b == b.setPermissions(AclEntryPermission.READ_DATA, AclEntryPermission.DELETE, AclEntryPermission.EXECUTE)); AclEntry f = b.build(); System.out.println(f + " " + f.equals(e) + f.equals(b.build()) + (f.hashCode() == b.build().hashCode()) + f.equals(null));
  b.setFlags(EnumSet.of(AclEntryFlag.INHERIT_ONLY, AclEntryFlag.FILE_INHERIT)); AclEntry g = b.build(); System.out.println(g + " " + g.equals(f)); System.out.println(AclEntry.newBuilder(g).setType(AclEntryType.DENY).setPrincipal(two).build());
  t(() -> b.setPermissions((Set<AclEntryPermission>) null)); t(() -> b.setPermissions((AclEntryPermission) null)); t(() -> b.setFlags((AclEntryFlag[]) null)); t(() -> b.setFlags((AclEntryFlag) null)); t(() -> b.setType(null)); t(() -> b.setPrincipal(null)); t(() -> AclEntry.newBuilder(null));
  Set<AclEntryPermission> s = g.permissions(); s.clear(); System.out.println(g.permissions().size() + " " + g.permissions().getClass() + " " + g.flags().getClass() + " " + e.permissions().getClass());
  Set<AclEntryFlag> mine = new HashSet<>(Set.of(AclEntryFlag.INHERIT_ONLY)); b.setFlags(mine); mine.clear(); System.out.println(b.build()); b.setPermissions(Set.of()); b.setFlags(); System.out.println(b.build() + " " + b.build().equals(e) + (b.build().hashCode() == e.hashCode()));
  @SuppressWarnings({"unchecked", "rawtypes"}) Set<AclEntryPermission> bad = (Set) new HashSet<>(Arrays.asList("x")); t(() -> b.setPermissions(bad)); t(() -> b.setPermissions(new HashSet<>(Arrays.asList(AclEntryPermission.DELETE, null))));
    }
}
