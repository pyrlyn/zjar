package com.example;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.CookieStore;
import java.net.HttpCookie;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

/** HttpCookie, CookieManager and what they decide. */
public final class Main {
    interface Work {
        Object run() throws Exception;
    }

    private static void show(String what, Work work) {
        String result;
        try {
            result = String.valueOf(work.run());
        } catch (Exception e) {
            result = e.toString();
        }
        System.out.println(what + ": " + result);
    }

    private static String all(HttpCookie one) {
        return one.getName() + "|" + one.getValue() + "|" + one.getDomain() + "|" + one.getPath() + "|" + one.getMaxAge() + "|" + one.getVersion() + "|" + one.getSecure() + "|" + one.isHttpOnly() + "|" + one.getDiscard() + "|" + one.getPortlist() + "|" + one.getComment() + "|" + one.getCommentURL() + "|" + one.hasExpired() + "|" + one;
    }

    private static String all(List<HttpCookie> cookies) {
        StringBuilder all = new StringBuilder();
        for (HttpCookie one : cookies) all.append("\n  ").append(all(one));
        return all.toString();
    }

    private static void parse() {
        for (String text : new String[] {
            "a=b", "Set-Cookie: a=b", "set-cookie:a=b", "Set-Cookie2: a=b", "Set-Cookie2: a=\"b\"; Version=1, c=d;Path=/x;Port=\"80,81\"; Discard; Comment=hi; CommentURL=\"http://x\"; Domain=.x.y; Max-Age=5", "a=b; Path=/x; Domain=x.y; Secure; HttpOnly", "a = b ; path = /x ; domain = .x.y ; secure ; httponly",
            "a=b; Max-Age=10", "a=b; Max-Age=0", "a=b; Max-Age=-1", "a=b; Max-Age=x", "a=b; max-age=\"7\"", "a=\"b c\"", "a='b'", "a=", "a", "=b", "", ";", "a=b=c", "a=b;c=d", "a=b,c=d", "a b=c", "$a=b", "a=b; Version=1", "a=b; Version=2", "a=b; Version=x", "a=b; Expires=Thu, 01 Jan 1970 00:00:01 GMT", "a=b; expires=nonsense", "a=b; Expires=Thu, 01 Jan 1970 00:00:01 GMT; Max-Age=20",
            "a=b; Path=/x; Path=/y", "a=b; Unknown=c", "Path=/x", "Domain=x", "a=b; Comment=c; CommentURL=d; Discard; Port=1", "a=\"b;c\"", "a=b; Secure=false", "a=b; HttpOnly=x", "a=b; path=\"/q\"", "\u00e9=b", "a=\u00e9", "a\t=b", "Set-Cookie2: a=b,", "Set-Cookie2: a=\"x,y\",c=d", "Set-Cookie:", "a=\"", "a=\"\"", "a=\"b", "a=b;;Path=/z", "a=b; samesite=Lax",
            "a=b; Version=0", "a=b; Version=0; Max-Age=5", "a=b; Port", "a=b; Domain; Path; Comment; CommentURL", "a=b; Max-Age", "a=b; Max-Age=20; Expires=Thu, 01 Jan 1970 00:00:01 GMT", "a=b; Domain=X.Y", "a=b; Domain=", "a=b; Path=", "a=b; Path=''", "a=b; Max-Age=1.5", "a=b; Max-Age=5; Max-Age=6", "a=b; Max-Age= 5 ", "a=b; Expires", "a=b; Version", "Set-Cookie2: a=b; Port=\"1,2\", c='d,e'", "Set-Cookie2: a=b; Expires=Thu, 01 Jan 1970 00:00:01 GMT", "Set-Cookie3: a=b", " Set-Cookie: a=b", "Set-Cookie: Set-Cookie: a=b", " ; a=b", "a=b; =c", "a=' b '", "a=' ", "version=5", "version=1", "a=b; Discard=x; Discard",
        }) {
            show("[" + text + "]", () -> all(HttpCookie.parse(text)));
        }
        show("null", () -> HttpCookie.parse(null));
        for (String date : new String[] {"Fri, 31-Dec-9999 23:59:59 GMT", "Fri, 31 Dec 9999 23:59:59 GMT", "Fri Dec 31 23:59:59 9999", "Friday, 31-Dec-99 23:59:59 GMT", "Fri, 31-Dec-69 23:59:59 GMT", "Fri, 31-Dec-70 23:59:59 GMT", "Fri, 31 Dec 9999 23:59:59", "Fri, 31 Dec 9999 23:59:59 +0100", "31 Dec 9999 23:59:59 GMT", "Fri, 31 Dec 9999 23:59 GMT", "fri, 31 dec 9999 23:59:59 GMT", "Mon, 31 Dec 9999 23:59:59 GMT", "Fri, 32 Dec 9999 23:59:59 GMT", "Fri, 1 Jan 9999 1:2:3 GMT", "Fri, 31-December-9999 23:59:59 GMT", "9999", "Tue, 31-Dec-69 23:59:59 GMT", "Tue, 31 Dec 69 23:59:59 GMT", "Tuesday, 31-Dec-69 23:59:59 GMT", "Sat, 31-Dec-50 23:59:59 GMT", "Wed, 31-Dec-70 23:59:59 GMT", "Fri Dec 31 9999 23:59:59 GMT+0000", "Fri Dec 31 9999 23:59:59 GMT", "Fri Dec 31 23:59:59 GMT 9999", "Tue Dec 31 69 23:59:59 GMT+0000", "Fri, 31 Dec 9999 23:59:59 UTC", "Fri, 31 Dec 9999 23:59:59 GMT and more", " Fri, 31 Dec 9999 23:59:59 GMT", "Fri,31 Dec 9999 23:59:59 GMT", "\"Fri, 31 Dec 9999 23:59:59 GMT\"", "Fri, 31 Dec 9999 24:00:00 GMT", "Tue, 31 Dec 2069 23:59:59 GMT", "Tue, 31-Dec-2069 23:59:59 GMT", "Tue, 31-Dec-069 23:59:59 GMT"}) {
            show(date, () -> {
                long age = HttpCookie.parse("a=b; Expires=" + date).get(0).getMaxAge();
                return age <= 0 ? "" + age : age > 200_000_000_000L ? "far" : "later";
            });
        }
    }

    /** A year of two digits is one of 1970 to 2069. */
    private static void years() {
        for (int year = 0; year < 100; year++) {
            java.time.DayOfWeek day = java.time.LocalDate.of(year < 70 ? 2000 + year : 1900 + year, 6, 1).getDayOfWeek();
            String text = day.toString().substring(0, 3) + ", 01-Jun-" + (year < 10 ? "0" : "") + year + " 00:00:00 GMT";
            if (year < 30 || HttpCookie.parse("a=b; Expires=" + text).get(0).getMaxAge() > 0 == year < 70) continue;
            System.out.println("not " + text);
        }
    }

    private static void make() {
        for (String name : new String[] {"a", "", " ", " a ", "a b", "a;", "a,", "a=", "$a", "a$", "\u00e9", "a\t", "\"a\"", "(a)", "a\tb", "a\u007f", "a\u0001", "Path", "domain", "Expires", null}) show("name " + name, () -> new HttpCookie(name, "v"));
        HttpCookie one = new HttpCookie("a", "b");
        show("new", () -> all(one));
        one.setValue("c d");
        one.setPath("/p");
        one.setDomain("X.Y");
        one.setPortlist("80");
        one.setComment("why");
        one.setCommentURL("where");
        one.setDiscard(true);
        one.setSecure(true);
        one.setHttpOnly(true);
        one.setMaxAge(100);
        show("full", () -> all(one));
        show("version", () -> {
            one.setVersion(2);
            return "set";
        });
        one.setVersion(0);
        show("old", () -> all(one));
        one.setVersion(1);
        one.setValue(null);
        show("no value", () -> one);
        one.setValue("\"q\"");
        show("quoted", () -> one);
        one.setDomain(null);
        one.setPath(null);
        one.setPortlist(null);
        show("less", () -> one);
        HttpCookie copy = (HttpCookie) one.clone();
        show("copy", () -> copy.equals(one) + " " + (copy.hashCode() == one.hashCode()) + " " + copy);
        copy.setPath("/P");
        show("path", () -> copy.equals(one));
        HttpCookie upper = new HttpCookie("A", "other");
        HttpCookie lower = new HttpCookie("a", "x");
        show("names", () -> upper.equals(lower) + " " + (upper.hashCode() == lower.hashCode()) + " " + upper.equals("A") + " " + upper.hashCode());
        upper.setDomain("X");
        lower.setDomain("x");
        show("domains", () -> upper.equals(lower) + " " + (upper.hashCode() == lower.hashCode()) + " " + upper.hashCode());
        lower.setPath("/Q");
        show("hash", lower::hashCode);
        one.setMaxAge(0);
        show("expired", one::hasExpired);
        one.setMaxAge(-1);
        show("expired", one::hasExpired);
        String[] domains = {null, "", ".", "x", ".x", "x.y", ".x.y", "X.Y", ".local", "local", "a.x.y", ".y", "x.y.", "127.0.0.1", ".0.0.1", "x.", ".x.", ".LOCAL", "x.local", "a..y"};
        String[] hosts = {null, "", "x", "x.local", "x.y", "a.x.y", "b.a.x.y", "ax.y", "A.X.Y", "y", "127.0.0.1", "x.y.", "x.", "a.x.", "a.b.local", "A.LOCAL", ".x.y", "a..y"};
        for (String domain : domains) {
            StringBuilder line = new StringBuilder("in " + domain + ":");
            for (String host : hosts) if (HttpCookie.domainMatches(domain, host)) line.append(' ').append(host);
            System.out.println(line);
        }
    }

    private static Map<String, List<String>> fields(String name, String... values) {
        return Map.of(name, List.of(values));
    }

    /** They are sorted by the time too, so no two of them are of the same millisecond. */
    private static void put(CookieManager manager, String place, String... values) throws Exception {
        for (String one : values) {
            manager.put(new URI(place), fields("Set-Cookie", one));
            Thread.sleep(3);
        }
    }

    private static final class Log extends Handler {
        public void publish(LogRecord record) {
            System.out.println("  log: " + record.getLevel() + " " + record.getLoggerName() + " " + record.getSourceClassName() + " " + record.getSourceMethodName() + " " + record.getMessage());
        }

        public void flush() {}

        public void close() {}
    }

    private static void ask(CookieManager manager, String... places) {
        for (String place : places) show("  for " + place, () -> manager.get(new URI(place), Map.of()));
    }

    private static List<String> sorted(List<?> all) {
        List<String> sorted = new ArrayList<>();
        for (Object one : all) sorted.add(String.valueOf(one));
        sorted.sort(null);
        return sorted;
    }

    private static void manage() throws Exception {
        Logger logger = Logger.getLogger("java.net.CookieManager");
        logger.setUseParentHandlers(false);
        logger.addHandler(new Log());
        CookieManager manager = new CookieManager();
        URI place = new URI("http://www.x.example/dir/file?q");
        String[] all = {"plain=1", "path=2; Path=/dir", "root=3; Path=/", "deep=4; Path=/dir/file", "far=5; Path=/else", "secure=6; Secure", "only=7; HttpOnly", "domain=8; Domain=.x.example", "bare=9; Domain=x.example", "other=10; Domain=y.example", "top=11; Domain=example", "old=12; Max-Age=0", "long=13; Max-Age=1000", "exact=14; Domain=www.x.example", "slash=15; Path=/dir/"};
        for (String one : all) {
            put(manager, place.toString(), one);
            show(one, () -> sorted(manager.getCookieStore().getCookies()));
        }
        ask(manager, "http://www.x.example/dir/file", "http://www.x.example/dir/", "http://www.x.example/dir", "http://www.x.example/directory", "http://www.x.example/", "http://www.x.example", "https://www.x.example/dir/x", "http://x.example/dir/", "http://a.x.example/dir/", "http://a.www.x.example/dir/", "http://y.example/", "http://WWW.X.EXAMPLE/dir/", "http://www.x.example:81/dir/", "ftp://www.x.example/dir/", "javascript://www.x.example/dir/");
        show("addresses", () -> sorted(manager.getCookieStore().getURIs()));
        show("of", () -> sorted(manager.getCookieStore().get(place)));
        show("again", () -> {
            manager.put(place, fields("Set-Cookie", "plain=changed"));
            return sorted(manager.getCookieStore().get(place));
        });
        show("gone", () -> {
            manager.put(place, fields("Set-Cookie", "plain=changed; Max-Age=0"));
            return sorted(manager.getCookieStore().get(place));
        });
        show("null uri", () -> manager.get(null, Map.of()));
        show("null map", () -> manager.get(place, null));
        show("null put", () -> {
            manager.put(null, Map.of());
            return "done";
        });
        show("nothing", () -> {
            manager.put(place, Map.of("X", List.of("a=b"), "Set-Cookie", List.of("", "bad", "=x")));
            return sorted(manager.getCookieStore().get(place)).size();
        });
        CookieStore store = manager.getCookieStore();
        show("remove all", store::removeAll);
        show("remove all", store::removeAll);
        put(manager, "http://www.x.example/dir/", "one=1; Version=1; Path=/else", "two=2; Version=1; Domain=x.example", "three=3; Version=1; Domain=.example", "four=4; Version=0", "ten=5; Port=80", "six=6; Port=81", "seven=7; Port", "eight=8; Domain=.WWW.x.example", "nine=9; Path=dir");
        for (HttpCookie one : store.getCookies()) System.out.println("  " + all(one));
        ask(manager, "http://www.x.example/dir/", "http://www.x.example:81/dir/", "http://www.x.example/else", "http://a.www.x.example/dir/");
        show("remove all", store::removeAll);
        manager.put(place, fields("Set-Cookie2", "a=\"b\"; Version=1; Path=\"/dir\"; Port", "c=d; Version=1; Port=\"80,82\"", "e=f; Port=\"82\"; Version=1", "g=h;Version=1;Port=x"));
        ask(manager, "http://www.x.example/dir/file", "http://www.x.example:82/dir/file", "http://www.x.example:80/dir/file");
        show("remove all", store::removeAll);
        for (Map.Entry<String, CookiePolicy> policy : new TreeMap<>(Map.of("all", CookiePolicy.ACCEPT_ALL, "none", CookiePolicy.ACCEPT_NONE, "original", CookiePolicy.ACCEPT_ORIGINAL_SERVER)).entrySet()) {
            HttpCookie other = new HttpCookie("a", "b");
            other.setDomain(".y.example");
            HttpCookie own = new HttpCookie("a", "b");
            own.setDomain(".x.example");
            HttpCookie none = new HttpCookie("a", "b");
            show(policy.getKey(), () -> policy.getValue().shouldAccept(place, other) + " " + policy.getValue().shouldAccept(place, own) + " " + policy.getValue().shouldAccept(place, none) + " " + policy.getValue().shouldAccept(null, own) + " " + policy.getValue().shouldAccept(place, null));
            CookieManager with = new CookieManager(null, policy.getValue());
            with.put(place, fields("Set-Cookie", "a=b; Domain=y.example"));
            with.put(place, fields("Set-Cookie", "c=d"));
            show("kept", () -> sorted(with.getCookieStore().getCookies()));
            ask(with, "http://y.example/dir/", "http://www.x.example/dir/");
        }
        put(manager, "http://y.example/", "other=1; Domain=x.example");
        manager.setCookiePolicy(null);
        put(manager, "http://y.example/", "other=2; Domain=x.example");
        show("no policy", store::getCookies);
        manager.setCookiePolicy((uri, cookie) -> {
            throw new IllegalStateException("no");
        });
        put(manager, "http://y.example/", "other=3");
        show("bad policy", store::getCookies);
        manager.setCookiePolicy((uri, cookie) -> cookie.getName().startsWith("y"));
        put(manager, place.toString(), "yes=1", "no=2", "yet=3; Path=/", "y=4; Path=/dir/file", "young=5; Path=/dir");
        put(manager, "http://single/", "yard=6", "yarn=7; Domain=single.local", "yell=8; Domain=.local");
        put(manager, "http://127.0.0.1/a/b", "year=9", "yellow=10; Domain=127.0.0.1");
        put(manager, "http://www.x.example", "yolk=11");
        put(manager, "http://x.example/", "you=12; Domain=x.example", "your=13; Domain=.x.example; Version=1");
        put(manager, "https://safe.example/a/", "yacht=14", "yam=15; Secure", "yarrow=16; Port");
        manager.put(new URI("http://Case.Example/"), fields("SET-COOKIE", "yoga=17"));
        Thread.sleep(3);
        manager.put(new URI("http://Case.Example/"), fields("set-cookie2", "yoke=18; Version=1", "yogi=19;Port=\" 81 , 80 \"", "yo=20;Port=\"80,x\"", "yob=21;Port=\"x,80\""));
        ask(manager, "http://www.x.example/dir/file", "http://single/", "http://single.local/", "http://127.0.0.1/a/", "http://127.0.0.1/", "http://www.x.example", "http://ax.example", "http://a.b.x.example", "https://safe.example/a/", "http://safe.example/a/", "https://safe.example:444/a/", "http://case.example/", "http://CASE.EXAMPLE/", "mailto:a@b", "file:/x", "/x");
        for (HttpCookie one : store.getCookies()) System.out.println("  " + all(one));
        show("addresses", () -> sorted(store.getURIs()));
        show("no address", () -> {
            manager.put(new URI("/x"), fields("Set-Cookie", "yy=1"));
            return store.getCookies().size();
        });
        show("null name", () -> {
            Map<String, List<String>> none = new TreeMap<>(java.util.Comparator.nullsFirst(java.util.Comparator.naturalOrder()));
            none.put(null, List.of("HTTP/1.1 200 OK"));
            none.put("Set-Cookie", List.of("yy=2"));
            manager.put(new URI("http://null.example/"), none);
            return manager.get(new URI("http://null.example/"), Map.of("Cookie", List.of("own")));
        });
        store();
    }

    private static void store() throws Exception {
        CookieStore store = new CookieManager().getCookieStore();
        HttpCookie one = new HttpCookie("a", "b");
        show("add null", () -> {
            store.add(null, null);
            return "done";
        });
        store.add(null, one);
        store.add(new URI("http://x:80/y?z"), one);
        HttpCookie dead = new HttpCookie("c", "d");
        dead.setMaxAge(0);
        store.add(new URI("http://x/"), dead);
        show("cookies", store::getCookies);
        show("addresses", store::getURIs);
        show("get", () -> store.get(new URI("http://x/")));
        store.add(new URI("https://s:1/y"), new HttpCookie("s", "t"));
        HttpCookie wide = new HttpCookie("w", "x");
        wide.setDomain(".wide.example");
        store.add(new URI("http://a.wide.example/"), wide);
        HttpCookie old = new HttpCookie("o", "p");
        old.setDomain("wide.example");
        old.setVersion(0);
        store.add(null, old);
        show("addresses", () -> sorted(store.getURIs()));
        for (String place : new String[] {"http://s/", "https://s/", "http://a.wide.example/", "http://b.wide.example/", "http://wide.example/", "http://a.b.wide.example", "http://awide.example"}) show("get " + place, () -> store.get(new URI(place)));
        show("remove", () -> store.remove(new URI("http://a.wide.example/"), wide) + " " + store.remove(null, old) + " " + store.remove(null, new HttpCookie("S", "")));
        show("addresses", () -> sorted(store.getURIs()));
        show("get", () -> store.get(new URI("http://s/")));
        show("addresses", () -> sorted(store.getURIs()));
        store.add(new URI("http://one/"), new HttpCookie("same", "1"));
        store.add(new URI("http://two/"), new HttpCookie("same", "2"));
        show("two", () -> store.getCookies() + " " + store.get(new URI("http://one/")) + " " + store.get(new URI("http://two/")));
        show("take", () -> store.remove(new URI("http://one/"), new HttpCookie("same", "")) + " " + store.getCookies() + " " + store.get(new URI("http://two/")));
        show("get null", () -> store.get(null));
        show("get other", () -> store.get(new URI("http://z/")));
        show("change", () -> store.getCookies().add(one));
        show("change", () -> store.get(new URI("http://x/")).add(one));
        show("remove null", () -> store.remove(null, null));
        show("remove", () -> store.remove(null, new HttpCookie("a", "x")));
        show("remove", () -> store.remove(null, one));
        show("cookies", store::getCookies);
        show("get", () -> store.get(new URI("http://x/")));
        HttpCookie brief = new HttpCookie("brief", "b");
        brief.setMaxAge(1);
        store.add(new URI("http://x/"), brief);
        show("brief", store::getCookies);
        Thread.sleep(2100);
        show("brief", store::getCookies);
        show("brief", () -> store.get(new URI("http://x/")));
    }

    public static void main(String[] args) throws Exception {
        parse();
        years();
        make();
        manage();
    }
}
