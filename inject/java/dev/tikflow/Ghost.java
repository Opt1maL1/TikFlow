package dev.tikflow;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

public final class Ghost {

    static final String KEY = "ghost";
    static final String ONLINE = "ghost_online", READ = "ghost_read", TYPING = "ghost_typing",
            STORIES = "ghost_stories", PROFILES = "ghost_profiles";
    static final String LONG_COMMENTS = "comments_long";

    private static GhostMode mode;
    private static boolean longCommentsApplied;
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static java.lang.ref.WeakReference<Activity> shown;
    private static final Runnable tick = new Runnable() {
        @Override
        public void run() {
            Activity current = shown == null ? null : shown.get();
            if (current == null || current.isFinishing() || current.isDestroyed() || !on(KEY)) return;
            apply();
            main.postDelayed(this, 1000L);
        }
    };

    private Ghost() {}

    private static SharedPreferences prefs() {
        Context context = TikFlow.context();
        return context == null ? null : context.getSharedPreferences(TikFlow.PREFS, Context.MODE_PRIVATE);
    }

    static boolean on(String key) {
        SharedPreferences prefs = prefs();
        return prefs != null && prefs.getBoolean(key, false);
    }

    static void set(String key, boolean value) {
        SharedPreferences prefs = prefs();
        if (prefs != null) prefs.edit().putBoolean(key, value).apply();
        if (value && (KEY.equals(key) || on(KEY))) ensureMode();
        main.post(Ghost::apply);
    }

    private static synchronized void ensureMode() {
        if (mode != null) return;
        try {
            mode = new GhostMode(Ghost::on, message -> Diary.note("ghost: " + message));
            mode.bootstrap();
        } catch (Throwable error) {
            Diary.note("ghost start: " + error);
        }
    }

    static void start() {
        if (!on(KEY)) return;
        ensureMode();
    }

    static void resumed(Activity activity) {
        shown = activity == null ? null : new java.lang.ref.WeakReference<Activity>(activity);
        main.removeCallbacks(tick);
        apply();
        // once a second only while the ghost is on: off, nothing needs keeping up
        if (on(KEY)) main.postDelayed(tick, 1000L);
    }

    static void paused(Activity activity) {
        Activity current = shown == null ? null : shown.get();
        if (current == activity) {
            shown = null;
            main.removeCallbacks(tick);
        }
    }

    static void destroyed(Activity activity) {
        paused(activity);
    }

    static void apply() {
        try {
            if (on(KEY)) {
                ensureMode();
                if (mode != null) mode.apply();
            }
        } catch (Throwable error) {
            Diary.note("ghost apply: " + error);
        }
        // nobody wants a comment cut short: always on, with no switch
        if (!longCommentsApplied) {
            longCommentsApplied = true;
            LongComments.apply(true);
        }
    }

    static String report() {
        ensureMode();
        return mode == null ? "не запущен" : mode.report();
    }
}
