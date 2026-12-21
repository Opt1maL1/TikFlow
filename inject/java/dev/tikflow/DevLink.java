package dev.tikflow;

import android.content.Context;

/**
 * Offline stub: local DevLink socket server and TikFlowCode pairing removed.
 */
public final class DevLink {

    private DevLink() {}

    static final String TIKFLOWCODE = "";

    static boolean linked(Context context) { return false; }

    static void start(Context context) {}

    static boolean genuine(Context context, String caller) { return false; }

    static Object[] pair(Context context) throws Exception {
        throw new IllegalStateException("DevLink disabled");
    }

    static void unlink(Context context) {}

    static void heard(String line) {}
}
