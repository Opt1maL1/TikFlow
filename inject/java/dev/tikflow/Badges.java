package dev.tikflow;

import android.content.Context;
import android.graphics.Bitmap;

/**
 * Offline stub for badges: third-party badge server has been detached.
 */
public final class Badges {

    private Badges() {}

    public static final String SERVER = "";
    public static final String KEY = "badges_on";

    public static final class Badge {
        public final String id;
        public final String image;
        public final int colour;
        public final String title;
        public final String text;
        public final String button;

        Badge(String id, String image, int colour, String title, String text, String button) {
            this.id = id;
            this.image = image;
            this.colour = colour;
            this.title = title;
            this.text = text;
            this.button = button;
        }
    }

    static final class Verdict {
        final boolean good;
        final String reason;
        Verdict(boolean good, String reason) { this.good = good; this.reason = reason; }
    }

    public static boolean isEnabled() { return false; }

    public static void setEnabled(boolean enabled) {}

    static Verdict verdict(String uid) { return null; }

    static char looksFirst() { return '\uE040'; }

    public static boolean isPrivate(char c) {
        return c >= '\uE000' && c <= '\uF8FF';
    }

    public static Bitmap note() { return null; }

    public static Badge byId(String id) { return null; }

    static Badge[] all() { return new Badge[0]; }

    public static Badge[] of(String uid) { return null; }

    public static String marksFor(String uid) { return ""; }

    public static boolean isMark(char c) { return false; }

    public static Badge byMark(char c) { return null; }

    public static void start(Context context) {}

    static void refresh() {}

    public static void tell(Runnable then) {}

    public static void stopTelling(Runnable then) {}

    public static boolean freeStillOpen() { return false; }

    public static Bitmap picture(Context context, String path) { return null; }
}
