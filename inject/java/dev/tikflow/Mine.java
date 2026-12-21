package dev.tikflow;

import org.json.JSONObject;

import java.util.Collections;
import java.util.List;

/**
 * Offline stub for account badge claims: third-party backend removed.
 */
public final class Mine {

    private Mine() {}

    public static final class Held {
        public final String id;
        public boolean shown;

        Held(String id, boolean shown) {
            this.id = id;
            this.shown = shown;
        }
    }

    public static final String PROVE = "prove";

    public interface Said {
        void said(boolean ok, String trouble);
    }

    public static boolean tookFresh() { return false; }

    public static List<Held> held() { return Collections.emptyList(); }

    public static boolean holds(String id) { return false; }

    public static boolean anything() { return false; }

    static String token() { return ""; }

    static void gotKey(String uid, String token) {}

    public static void ask(final Runnable then) {
        if (then != null) {
            new android.os.Handler(android.os.Looper.getMainLooper()).post(then);
        }
    }

    public static boolean everAsked() { return true; }

    static void read(JSONObject answer) {}

    public static void save(final List<Held> order, final Said then) {
        answer(then, false, "");
    }

    static boolean asksForProof(Net.Said said) { return false; }

    public static void takeFree(final Said then) {
        answer(then, false, "");
    }

    public static void takeChatBadge(final String code, final Said then) {
        answer(then, false, "");
    }

    public static boolean hasFree() { return false; }

    private static void answer(final Said then, final boolean ok, final String trouble) {
        if (then == null) return;
        new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> then.said(ok, trouble));
    }
}
