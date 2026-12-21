package dev.tikflow;

import android.app.Activity;
import android.app.Application;

/** Thin compatibility facade delegating to WindowCoordinator. */
public final class Watch {
    private Watch() {}

    public static Activity here() {
        return WindowCoordinator.currentActivity();
    }

    public static void start(Application application) {
        WindowCoordinator.start(application);
    }
}
