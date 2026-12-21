package dev.tikflow;

import android.graphics.Color;

import java.util.ArrayList;
import java.util.List;

/**
 * Offline stub for server-backed nickname gradients: third-party backend removed.
 */
public final class Gradient {

    public static final int FEWEST = 2;
    public static final int MOST = 5;
    private static final int[] SUGGESTED = {0xFFFF6FA5, 0xFF7B61FF};

    private Gradient() {}

    public interface Said {
        void said(boolean ok, String trouble);
    }

    public static int[] mine() { return null; }

    public static List<Integer> starting() {
        List<Integer> out = new ArrayList<Integer>();
        for (int colour : SUGGESTED) out.add(colour);
        return out;
    }

    public static void save(final List<Integer> colours, final Said then) {
        if (then != null) {
            new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> then.said(false, ""));
        }
    }

    public static void drop(final Said then) {
        if (then != null) {
            new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> then.said(false, ""));
        }
    }

    static String hex(int colour) {
        return String.format("%06X", colour & 0xFFFFFF);
    }

    public static int from(int hue, int saturation, int value) {
        return Color.HSVToColor(new float[]{hue % 360, saturation / 100f, value / 100f});
    }

    public static int[] hsv(int colour) {
        float[] out = new float[3];
        Color.colorToHSV(colour, out);
        return new int[]{(int) out[0], Math.round(out[1] * 100), Math.round(out[2] * 100)};
    }
}
