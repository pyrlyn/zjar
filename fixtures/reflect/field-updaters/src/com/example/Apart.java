package com.example;
import com.other.Base;
import java.util.concurrent.atomic.*;

/** Protected fields of a class in another package. */
class Apart extends Base {
    static class R extends Apart {}
    static void t(String what, Main.Body b) { try { System.out.println(what + ": " + b.run()); } catch (Throwable e) { System.out.println(what + ": " + e + " / " + e.getCause()); } }
    @SuppressWarnings({"unchecked", "rawtypes"})
    static void run() {
        AtomicIntegerFieldUpdater<Base> u = AtomicIntegerFieldUpdater.newUpdater(Base.class, "f");
        AtomicLongFieldUpdater<Base> l = AtomicLongFieldUpdater.newUpdater(Base.class, "l");
        AtomicReferenceFieldUpdater<Base, String> r = AtomicReferenceFieldUpdater.newUpdater(Base.class, String.class, "s");
        t("q", () -> u.incrementAndGet(new Apart())); t("r", () -> u.incrementAndGet(new R())); t("p", () -> u.incrementAndGet(new Base()));
        t("lp", () -> l.get(new Base())); t("rp", () -> r.get(new Base())); t("null", () -> u.get(null)); t("null", () -> l.get(null)); t("null", () -> r.get(null));
        t("lq", () -> l.addAndGet(new Apart(), 4)); t("rq", () -> r.getAndSet(new Apart(), "t")); t("rs", () -> { r.set(new Base(), "t"); return 1; });
        AtomicIntegerFieldUpdater ru = u; t("text", () -> ru.get("text"));
        t("pack", () -> AtomicIntegerFieldUpdater.newUpdater(Base.class, "pack")); t("pub", () -> AtomicIntegerFieldUpdater.newUpdater(Base.class, "pub").get(new Base()));
        t("other", () -> Stranger.make());
    }
}
class Stranger { static Object make() { return AtomicIntegerFieldUpdater.newUpdater(Base.class, "f"); } }
