package com.example;

import java.util.concurrent.atomic.*;
import java.lang.reflect.Modifier;
/** Updaters of fields: what they do, which fields they take, and who may have one. */
public final class Main {
    static class Base { volatile int count; volatile long total; volatile String name = "n"; volatile Object any; int plain; private volatile int hidden; static volatile int shared; final int fixed = 3; volatile Integer boxed = 1; volatile int[] array; private volatile Object own; volatile short small; protected volatile int shielded; }
    static class Sub extends Base { volatile int more; }
    interface Body { Object run() throws Throwable; }
    static void t(String what, Body b) {
        try { System.out.println(what + ": " + b.run()); }
        catch (Throwable e) { System.out.println(what + ": " + e + " / " + e.getCause() + " / " + (e.getStackTrace().length > 0 ? "" : "none")); }
    }
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void main(String[] args) {
        Base b = new Base(); Sub s = new Sub();
        AtomicIntegerFieldUpdater<Base> i = AtomicIntegerFieldUpdater.newUpdater(Base.class, "count");
        t("get", () -> i.get(b)); i.set(b, 5); i.lazySet(s, 7);
        t("cas", () -> i.compareAndSet(b, 5, 6) + " " + i.compareAndSet(b, 5, 8) + " " + i.weakCompareAndSet(b, 6, 9) + " " + b.count);
        t("gs", () -> i.getAndSet(b, 1) + " " + i.getAndIncrement(b) + " " + i.getAndDecrement(b) + " " + i.getAndAdd(b, 4) + " " + i.incrementAndGet(b) + " " + i.decrementAndGet(b) + " " + i.addAndGet(b, -9) + " " + b.count);
        t("up", () -> i.getAndUpdate(s, x -> x * 2) + " " + i.updateAndGet(s, x -> x * 3) + " " + i.getAndAccumulate(s, 5, (x, y) -> x - y) + " " + i.accumulateAndGet(s, 5, Math::max) + " " + s.count);
        t("wrap", () -> { b.count = Integer.MAX_VALUE; return i.incrementAndGet(b); });
        AtomicLongFieldUpdater<Base> l = AtomicLongFieldUpdater.newUpdater(Base.class, "total");
        t("long", () -> l.getAndSet(b, 1) + " " + l.getAndIncrement(b) + " " + l.getAndDecrement(b) + " " + l.getAndAdd(b, 1L << 40) + " " + l.incrementAndGet(b) + " " + l.decrementAndGet(b) + " " + l.addAndGet(b, -9) + " " + b.total);
        t("lcas", () -> { l.set(b, 2); l.lazySet(b, 3); return l.compareAndSet(b, 3, 6) + " " + l.compareAndSet(b, 5, 8) + " " + l.weakCompareAndSet(b, 6, 9) + " " + l.get(b); });
        t("lup", () -> l.getAndUpdate(s, x -> x * 2) + " " + l.updateAndGet(s, x -> x + 3) + " " + l.getAndAccumulate(s, 5, (x, y) -> x - y) + " " + l.accumulateAndGet(s, 5, Math::max) + " " + s.total);
        AtomicReferenceFieldUpdater<Base, String> r = AtomicReferenceFieldUpdater.newUpdater(Base.class, String.class, "name");
        t("ref", () -> r.get(b) + " " + r.getAndSet(b, "a") + " " + r.compareAndSet(b, "a", "b") + " " + r.compareAndSet(b, "x", "c") + " " + r.weakCompareAndSet(b, "b", "d") + " " + b.name);
        t("rup", () -> { r.set(s, "q"); r.lazySet(s, "z"); return r.getAndUpdate(s, x -> x + "1") + " " + r.updateAndGet(s, x -> x + "2") + " " + r.getAndAccumulate(s, "3", String::concat) + " " + r.accumulateAndGet(s, "4", String::concat) + " " + s.name; });
        t("no field", () -> AtomicIntegerFieldUpdater.newUpdater(Base.class, "nothing"));
        t("no fieldL", () -> AtomicLongFieldUpdater.newUpdater(Base.class, "nothing"));
        t("no fieldR", () -> AtomicReferenceFieldUpdater.newUpdater(Base.class, String.class, "nothing"));
        t("inherited", () -> AtomicIntegerFieldUpdater.newUpdater(Sub.class, "count"));
        t("long as int", () -> AtomicIntegerFieldUpdater.newUpdater(Base.class, "total"));
        t("int as long", () -> AtomicLongFieldUpdater.newUpdater(Base.class, "count"));
        t("short", () -> AtomicIntegerFieldUpdater.newUpdater(Base.class, "small"));
        t("plain", () -> AtomicIntegerFieldUpdater.newUpdater(Base.class, "plain"));
        t("fixed", () -> AtomicIntegerFieldUpdater.newUpdater(Base.class, "fixed"));
        t("boxed", () -> AtomicIntegerFieldUpdater.newUpdater(Base.class, "boxed"));
        t("nullname", () -> AtomicIntegerFieldUpdater.newUpdater(Base.class, null));
        t("nullclass", () -> AtomicIntegerFieldUpdater.newUpdater(null, "count"));
        t("nullnameR", () -> AtomicReferenceFieldUpdater.newUpdater(Base.class, String.class, null));
        t("nullclassR", () -> AtomicReferenceFieldUpdater.newUpdater(null, String.class, "name"));
        t("nulltypeR", () -> AtomicReferenceFieldUpdater.newUpdater(Base.class, null, "name"));
        t("nulltypeL", () -> AtomicLongFieldUpdater.newUpdater(null, "name"));
        t("static", () -> AtomicIntegerFieldUpdater.newUpdater(Base.class, "shared"));
        t("hidden", () -> { var u = AtomicIntegerFieldUpdater.newUpdater(Base.class, "hidden"); u.set(b, 3); return u.incrementAndGet(b); });
        t("ref type", () -> AtomicReferenceFieldUpdater.newUpdater(Base.class, Object.class, "name"));
        t("ref type2", () -> AtomicReferenceFieldUpdater.newUpdater(Base.class, String.class, "any"));
        t("ref int", () -> AtomicReferenceFieldUpdater.newUpdater(Base.class, int.class, "count"));
        t("ref Integer", () -> AtomicReferenceFieldUpdater.newUpdater(Base.class, Integer.class, "count"));
        t("ref array", () -> { var u = AtomicReferenceFieldUpdater.newUpdater(Base.class, int[].class, "array"); u.set(b, new int[] {1, 2}); return u.get(b).length + " " + b.array[1]; });
        t("ref boxed", () -> { var u = AtomicReferenceFieldUpdater.newUpdater(Base.class, Integer.class, "boxed"); return u.getAndUpdate(b, x -> x + 1) + " " + b.boxed; });
        t("ref own", () -> { var u = AtomicReferenceFieldUpdater.newUpdater(Base.class, Object.class, "own"); u.set(b, "me"); return u.get(b); });
        t("null object", () -> i.get(null)); t("null object2", () -> { i.set(null, 2); return 0; }); t("null object3", () -> l.incrementAndGet(null)); t("null object4", () -> r.get(null)); t("null5", () -> r.compareAndSet(null, "", ""));
        AtomicIntegerFieldUpdater ri = i; AtomicLongFieldUpdater rl = l; AtomicReferenceFieldUpdater rr = r;
        t("wrong", () -> ri.get("text")); t("wrong2", () -> rl.getAndAdd("text", 2)); t("wrong3", () -> rr.get("text"));
        t("wrong value", () -> { rr.set(b, 5); return b.name; }); t("wrong value2", () -> rr.compareAndSet(b, null, 5)); t("wrong value3", () -> rr.getAndSet(b, 5)); t("wrong4", () -> rr.compareAndSet(b, 5, "k"));
        t("null value", () -> { r.set(b, null); return r.get(b) + " " + r.compareAndSet(b, null, "w") + b.name; });
        AtomicIntegerFieldUpdater<Sub> m = AtomicIntegerFieldUpdater.newUpdater(Sub.class, "more");
        AtomicIntegerFieldUpdater rm = m;
        t("super", () -> rm.get(b)); t("sub", () -> m.incrementAndGet(s));
        t("arr", () -> AtomicIntegerFieldUpdater.newUpdater(int[].class, "length"));
        t("prim", () -> AtomicIntegerFieldUpdater.newUpdater(int.class, "x"));
        t("other2", () -> AtomicIntegerFieldUpdater.newUpdater(Other.class, "mine"));
        t("other3", () -> AtomicReferenceFieldUpdater.newUpdater(Other.class, String.class, "text"));
        t("other4", () -> AtomicLongFieldUpdater.newUpdater(Other.class, "big"));
        t("other5", () -> { Other o = new Other(); return AtomicIntegerFieldUpdater.newUpdater(Other.class, "open").incrementAndGet(o) + " " + Other.make().get(o) + " " + o.sum(); });
        class Own extends AtomicIntegerFieldUpdater<Base> {
            public boolean compareAndSet(Base o, int e, int n) { if (o.plain != e) return false; o.plain = n; return true; }
            public boolean weakCompareAndSet(Base o, int e, int n) { return compareAndSet(o, e, n); }
            public void set(Base o, int n) { o.plain = n; } public void lazySet(Base o, int n) { o.plain = n; } public int get(Base o) { return o.plain; }
        }
        t("own class", () -> { Own o = new Own(); return o.incrementAndGet(b) + " " + o.getAndAdd(b, 3) + " " + o.updateAndGet(b, x -> -x) + " " + o.getAndSet(b, 9) + " " + o.get(b); });
        Apart.run();
        t("mods", () -> Modifier.toString(AtomicIntegerFieldUpdater.class.getModifiers()) + " " + AtomicIntegerFieldUpdater.class.getSuperclass());
    }
}
class Other { private volatile int mine; private volatile String text; private volatile long big; volatile int open; static AtomicIntegerFieldUpdater<Other> make() { return AtomicIntegerFieldUpdater.newUpdater(Other.class, "mine"); } long sum() { return mine + big + (text == null ? 0 : 1); } }
