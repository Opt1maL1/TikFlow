package dev.tikflow;

import android.view.View;
import android.widget.LinearLayout;

import com.ss.android.ugc.aweme.base.model.UrlModel;

import org.json.JSONObject;

import java.util.Collections;
import java.util.List;

/**
 * Offline stub for profile avatar frames: third-party server removed.
 */
public final class Frames {

    private Frames() {}

    public static final class Frame {
        public final String id, image, title, text;
        public final float scale, dy;

        Frame(String id, String image, float scale, float dy, String title, String text) {
            this.id = id; this.image = image; this.scale = scale; this.dy = dy; this.title = title; this.text = text;
        }
    }

    static void learn(JSONObject root) {}

    public static Frame of(String uid) { return null; }

    static Frame byId(String id) { return null; }

    static void readMine(JSONObject answer) {}

    static List<String> mine() { return Collections.emptyList(); }

    static String mineWorn() { return ""; }

    static void wear(final String id, final Mine.Said then) {
        if (then != null) {
            new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> then.said(false, ""));
        }
    }

    static void saw(String uid, UrlModel url) {}

    public static UrlModel contact(Object model) {
        Object url = NativeRead.get(model, "getAvatarThumb");
        return url instanceof UrlModel ? (UrlModel) url : null;
    }

    public static void display(Object request) {}

    static void profile(LinearLayout block, String uid, int ink) {}

    static boolean isPlate(View view) { return false; }
}
