package dev.tikflow;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.view.View;
import android.widget.EditText;

import dev.tikflow.textanim.Main;

/**
 * Typing animation: «Анимация текста» 12.8 by @mihailkotovski and @mishabotov, which was a
 * ttcuz plugin, built into TikFlow. The preference key stays `typing_anim`; everything else
 * is the animation's own settings screen.
 *
 * Fields are picked up when the focus comes to them, never by walking the screen.
 */
final class TextAnim {

    private static final String KEY_ON = "typing_anim";

    private TextAnim() {}

    private static Main main;

    static boolean on() {
        return false;
    }

    private static Main main() {
        if (main == null) {
            main = new Main();
            main.onStart();
        }
        return main;
    }

    static void resumed(Activity activity) {}

    static void destroyed(Activity activity) {
        if (main == null) return;
        try { main.onActivityDestroyed(activity); } catch (Throwable ignored) {}
    }

    /** The switch in the settings: off lets go of every field at once. */
    static void set(boolean on) {
        Context context = TikFlow.context();
        if (context != null) {
            SharedPreferences prefs = context.getSharedPreferences(TikFlow.PREFS, Context.MODE_PRIVATE);
            if (prefs != null) prefs.edit().putBoolean(KEY_ON, on).apply();
        }
        Main.enabled = on;
        if (main == null) return;
        // the same instance throughout: the focus watchers already on screens belong to it
        try { if (on) main.onStart(); else main.onStop(); } catch (Throwable ignored) {}
    }

    static boolean openSettings(Activity activity) {
        try {
            return main().onOpenSettings(activity);
        } catch (Throwable error) {
            Diary.note("text animation settings: " + error);
            return false;
        }
    }
}
