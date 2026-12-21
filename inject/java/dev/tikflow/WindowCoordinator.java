package dev.tikflow;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;
import android.view.View;

import java.lang.ref.WeakReference;

/**
 * Single ActivityLifecycleCallbacks coordinator for the entire mod.
 * Combines activity tracking, decor-attach hooks, and SettingsRow/PowerStats/SnowOverlay
 * lifecycle dispatch so only one callback is registered on Application.
 */
public final class WindowCoordinator implements Application.ActivityLifecycleCallbacks {

    private static volatile boolean started;
    private static volatile WeakReference<Activity> current = new WeakReference<>(null);
    private final SettingsRow settingsRow = new SettingsRow();

    private WindowCoordinator() {}

    public static Activity currentActivity() {
        return current.get();
    }

    public static void start(Application application) {
        if (application == null || started) return;
        started = true;
        try {
            application.registerActivityLifecycleCallbacks(new WindowCoordinator());
        } catch (Throwable error) {
            started = false;
            Diary.note("window coordinator: " + error);
        }
    }

    @Override
    public void onActivityCreated(Activity activity, Bundle state) {
        FullLogger.activityEvent("created", activity);
        LiteLogin.created(activity);
        settingsRow.onActivityCreated(activity, state);
    }

    @Override
    public void onActivityStarted(Activity activity) {
        FullLogger.activityEvent("started", activity);
        settingsRow.onActivityStarted(activity);
    }

    @Override
    public void onActivityResumed(Activity activity) {
        current = new WeakReference<>(activity);
        FullLogger.activityEvent("resumed", activity);
        settingsRow.onActivityResumed(activity);
        try {
            Rate.apply(activity);
        } catch (Throwable ignored) {
        }
        try {
            Brightness.apply(activity);
        } catch (Throwable ignored) {
        }
        ExtendedHaptics.attach(activity);
        if (!Version.LITE && !activity.getClass().getName().startsWith("dev.tikflow.")) {
            try {
                Streaks.onAppResumed(activity.getApplicationContext());
            } catch (Throwable ignored) {
            }
            View decor = activity.getWindow() == null ? null : activity.getWindow().getDecorView();
            final java.lang.ref.WeakReference<Activity> ref = new java.lang.ref.WeakReference<Activity>(activity);
            Runnable attach = () -> {
                Activity a = ref.get();
                if (a == null || a.isFinishing() || a.isDestroyed()) return;
                TabBadges.attach(a);
                NavBar.attach(a);
                CommentStyle.attach(a);
                ChatFolders.attach(a);
                InboxClean.attach(a);
                ViewEditor.attach(a);
                Ghost.resumed(a);
                TextAnim.resumed(a);
                MotionBlur.attach(a);
            };
            if (decor != null) decor.post(attach);
            else attach.run();
        }
    }

    @Override
    public void onActivityPaused(Activity activity) {
        FullLogger.activityEvent("paused", activity);
        settingsRow.onActivityPaused(activity);
        if (!Version.LITE) Ghost.paused(activity);
        if (current.get() == activity) {
            current = new WeakReference<>(null);
        }
    }

    @Override
    public void onActivityStopped(Activity activity) {
        FullLogger.activityEvent("stopped", activity);
        settingsRow.onActivityStopped(activity);
    }

    @Override
    public void onActivitySaveInstanceState(Activity activity, Bundle out) {
        settingsRow.onActivitySaveInstanceState(activity, out);
    }

    @Override
    public void onActivityDestroyed(Activity activity) {
        FullLogger.activityEvent("destroyed", activity);
        settingsRow.onActivityDestroyed(activity);
        if (!Version.LITE) {
            ChatFolders.destroyed(activity);
            Ghost.destroyed(activity);
            NavBar.destroyed(activity);
            TabBadges.destroyed(activity);
        }
        ExtendedHaptics.destroyed(activity);
        TextAnim.destroyed(activity);
    }
}
