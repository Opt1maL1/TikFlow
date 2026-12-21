package dev.tikflow;

/**
 * Offline stub for automated bio proof: third-party backend removed.
 */
final class BioProof {

    private BioProof() {}

    interface Done {
        void done(boolean proved, String said);
    }

    static boolean available() { return false; }

    static boolean pending(String uid) { return false; }

    static String temporary(String original, String code) { return original; }

    static void start(final Done done) {
        if (done != null) {
            new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> done.done(false, ""));
        }
    }

    static void recover() {}
}
