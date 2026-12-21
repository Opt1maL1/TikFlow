package dev.tikflow;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.lang.ref.WeakReference;

/** The crash-report question first, then five short steps: once on a foreground home screen, always in settings. */
final class Tutorial {
    private static final String DONE = "tutorial_done_v1";
    private static WeakReference<Dialog> open = new WeakReference<Dialog>(null);
    private static WeakReference<Activity> owner = new WeakReference<Activity>(null);
    private static final String[] TITLES = Text.TUTORIAL_TITLES;
    private static final String[] WORDS = Text.TUTORIAL_WORDS;
    private Tutorial() {}

    static void maybeShow(Activity activity) {}

    private static boolean finished(Activity activity) {
        return activity.getSharedPreferences(TikFlow.PREFS,Context.MODE_PRIVATE).getBoolean(DONE,false);
    }

    /** The question is answered; the walkthrough follows unless it was seen before. */
    private static void afterConsent(Activity activity) {
        if (finished(activity) || activity.isFinishing() || activity.isDestroyed()) return;
        show(activity);
    }

    static void show(Activity activity) {}

    /** One mark per step, the current one filled. */
    private static String dots(int step) {
        StringBuilder marks=new StringBuilder();
        for (int i=0;i<TITLES.length;i++) marks.append(i==step ? "●" : "○").append(i==TITLES.length-1 ? "" : "  ");
        return marks.toString();
    }

    private static void finish(Activity activity) {
        activity.getSharedPreferences(TikFlow.PREFS,Context.MODE_PRIVATE).edit().putBoolean(DONE,true).apply();
    }

    static void paused(Activity activity) {
        if (owner.get()!=activity) return;
        Dialog dialog=open.get(); open.clear(); owner.clear();
        if (dialog!=null) dialog.dismiss();
    }
}
