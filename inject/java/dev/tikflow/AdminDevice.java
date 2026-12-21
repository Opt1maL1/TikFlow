package dev.tikflow;

import org.json.JSONObject;

/**
 * Offline stub: third-party admin device registration removed.
 */
final class AdminDevice {
    private AdminDevice() {}

    static final class Refused extends Exception {
        final String why;
        Refused(String why) { super(why); this.why = why; }
    }

    static String id() throws Exception { return ""; }

    static String register() throws Exception { throw new Refused("disabled"); }

    static JSONObject act(String op, JSONObject args) throws Exception { throw new Refused("disabled"); }
}
