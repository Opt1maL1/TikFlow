package dev.tikflow;

import android.widget.TextView;

import org.json.JSONObject;

/**
 * Offline stub for server-backed nickname gradients: third-party backend removed.
 */
public final class Looks {

    static final int MOST = 64;

    private Looks() {}

    static void learn(JSONObject root) {}

    public static int[] of(String uid) { return null; }

    public static String mark(String uid) { return ""; }

    public static boolean isMark(char c) { return false; }

    public static int[] colours(char c) { return null; }

    public static void paint(TextView view, int[] colours) {}

    public static void paint(TextView view, int[] colours, CharSequence text) {}

    public static void clear(TextView view) {}
}
