package dev.tikflow;

/**
 * Offline stub for account proof: third-party backend removed.
 */
public final class Proof {

    private Proof() {}

    public interface Then {
        void then(boolean ok, String trouble);
    }

    public static boolean wantsName() { return false; }

    public static boolean proved() { return false; }

    static void heard(boolean isProved) {}

    static void lost() {}

    public static String waiting() { return ""; }

    public static void want(final Then then) { answer(then); }

    public static void check(final String name, final Then then) { answer(then); }

    public static void fresh(final Then then) { answer(then); }

    static String clean(String name) { return name == null ? "" : name.trim(); }

    private static void answer(final Then then) {
        if (then == null) return;
        new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> then.then(false, ""));
    }
}
