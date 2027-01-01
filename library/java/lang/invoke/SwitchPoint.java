package java.lang.invoke;

import java.util.Objects;

public class SwitchPoint {
    private volatile boolean isInvalid;

    public SwitchPoint() {
    }

    public boolean hasBeenInvalidated() {
        return isInvalid;
    }

    public MethodHandle guardWithTest(MethodHandle target, MethodHandle fallback) {
        if (isInvalid) return fallback;
        MethodHandle test = new Adapter(MethodType.methodType(boolean.class), args -> !isInvalid);
        return MethodHandles.guardWithTest(test, target, fallback);
    }

    public static void invalidateAll(SwitchPoint[] switchPoints) {
        for (int i = 0; i < switchPoints.length; i++) Objects.requireNonNull(switchPoints[i]).isInvalid = true;
    }
}
