package dev.tikflow;

import android.app.Activity;
import android.view.ActionMode;
import android.view.KeyEvent;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.SearchEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.widget.SeekBar;

import java.lang.ref.WeakReference;

/**
 * Global UI interaction haptics via a lightweight Window.Callback wrapper.
 * Active only when both HapticEngine.isEnabled() and HapticEngine.isExtended() are true;
 * otherwise passes through in a single check with zero allocation.
 */
final class ExtendedHaptics {

    private static final int TAG = 0x54484150; // "THAP"

    private ExtendedHaptics() {}

    static void attach(Activity activity) {
        if (activity == null) return;
        try {
            Window window = activity.getWindow();
            if (window == null) return;
            View decor = window.getDecorView();
            if (decor == null || decor.getTag(TAG) != null) return;
            Window.Callback existing = window.getCallback();
            if (existing == null || existing instanceof CallbackWrapper) return;
            CallbackWrapper wrapper = new CallbackWrapper(activity, existing);
            window.setCallback(wrapper);
            decor.setTag(TAG, wrapper);
        } catch (Throwable ignored) {
        }
    }

    static void destroyed(Activity activity) {
        if (activity == null) return;
        try {
            Window window = activity.getWindow();
            if (window == null) return;
            View decor = window.getDecorView();
            Object tag = decor == null ? null : decor.getTag(TAG);
            CallbackWrapper wrapper = tag instanceof CallbackWrapper ? (CallbackWrapper) tag : null;
            if (wrapper != null) {
                wrapper.detached = true;
                wrapper.activityRef.clear();
            }
            Window.Callback existing = window.getCallback();
            if (existing instanceof CallbackWrapper && (wrapper == null || existing == wrapper)) {
                CallbackWrapper top = (CallbackWrapper) existing;
                top.detached = true;
                top.activityRef.clear();
                window.setCallback(top.base);
            } else if (wrapper != null && existing instanceof ChatFolders.TouchCallback) {
                ChatFolders.TouchCallback touch = (ChatFolders.TouchCallback) existing;
                if (touch.base == wrapper) {
                    touch.base = wrapper.base;
                }
            }
            if (decor != null) decor.setTag(TAG, null);
        } catch (Throwable ignored) {
        }
    }

    static final class CallbackWrapper implements Window.Callback {
        final WeakReference<Activity> activityRef;
        volatile Window.Callback base;
        volatile boolean detached;
        private final float density;
        private final int touchSlop;
        private final int[] loc = new int[2];

        private float downX, downY, lastStepX;
        private boolean movedBeyondSlop;
        private boolean trackingSeekBar;
        private boolean trackingBottomTab;
        private boolean trackingClickable;

        CallbackWrapper(Activity activity, Window.Callback base) {
            this.activityRef = new WeakReference<>(activity);
            this.base = base;
            this.density = Math.max(1f, activity.getResources().getDisplayMetrics().density);
            this.touchSlop = ViewConfiguration.get(activity).getScaledTouchSlop();
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent event) {
            if (!detached && event != null) {
                if (CommentDoubleTap.onTouch(activityRef.get(), event, base)) {
                    return true;
                }
                if (HapticEngine.isEnabled() && HapticEngine.isExtended()) {
                    handleTouch(event);
                }
            }
            return base.dispatchTouchEvent(event);
        }

        private void handleTouch(MotionEvent event) {
            Activity activity = activityRef.get();
            if (activity == null) return;
            Window window = activity.getWindow();
            if (window == null) return;
            View decor = window.getDecorView();
            if (decor == null) return;

            int action = event.getActionMasked();
            float x = event.getRawX();
            float y = event.getRawY();

            if (action == MotionEvent.ACTION_DOWN) {
                downX = lastStepX = x;
                downY = y;
                movedBeyondSlop = false;
                trackingSeekBar = false;
                trackingBottomTab = false;
                trackingClickable = false;

                View hit = hitTestInteractive(decor, x, y, 0);
                if (hit != null) {
                    if (hit instanceof SeekBar) {
                        trackingSeekBar = true;
                        HapticEngine.play(activity, HapticEngine.SLIDER_STEP);
                    } else if (y >= decor.getHeight() * 0.88f) {
                        trackingBottomTab = true;
                        HapticEngine.play(activity, HapticEngine.TAB_SWITCH);
                    } else {
                        trackingClickable = true;
                        HapticEngine.play(activity, HapticEngine.BUTTON_PRESS);
                    }
                }
            } else if (action == MotionEvent.ACTION_MOVE) {
                float dx = Math.abs(x - downX);
                float dy = Math.abs(y - downY);
                if (dx > touchSlop || dy > touchSlop) {
                    movedBeyondSlop = true;
                }
                if (trackingSeekBar && Math.abs(x - lastStepX) >= 6f * density) {
                    lastStepX = x;
                    HapticEngine.play(activity, HapticEngine.SLIDER_STEP);
                }
            } else if (action == MotionEvent.ACTION_UP) {
                float dx = Math.abs(x - downX);
                float dy = Math.abs(y - downY);
                if (!trackingSeekBar && dy >= 64f * density && dy > dx * 1.5f) {
                    HapticEngine.play(activity, HapticEngine.FEED_SWIPE);
                } else if (!movedBeyondSlop && trackingClickable && !trackingBottomTab) {
                    HapticEngine.play(activity, HapticEngine.RELEASE_SNAP);
                }
                trackingSeekBar = false;
                trackingBottomTab = false;
                trackingClickable = false;
            } else if (action == MotionEvent.ACTION_CANCEL) {
                trackingSeekBar = false;
                trackingBottomTab = false;
                trackingClickable = false;
            }
        }

        private View hitTestInteractive(View view, float rawX, float rawY, int depth) {
            if (view == null || depth > 20 || view.getVisibility() != View.VISIBLE) return null;
            view.getLocationOnScreen(loc);
            int left = loc[0], top = loc[1];
            int right = left + view.getWidth(), bottom = top + view.getHeight();
            if (rawX < left || rawX > right || rawY < top || rawY > bottom) return null;

            if (view instanceof SeekBar) return view;
            if (view instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) view;
                for (int i = group.getChildCount() - 1; i >= 0; i--) {
                    View hit = hitTestInteractive(group.getChildAt(i), rawX, rawY, depth + 1);
                    if (hit != null) return hit;
                }
            }
            if (view.isClickable() && view.isEnabled()) return view;
            return null;
        }

        @Override public boolean dispatchKeyEvent(KeyEvent event) { return base.dispatchKeyEvent(event); }
        @Override public boolean dispatchKeyShortcutEvent(KeyEvent event) { return base.dispatchKeyShortcutEvent(event); }
        @Override public boolean dispatchTrackballEvent(MotionEvent event) { return base.dispatchTrackballEvent(event); }
        @Override public boolean dispatchGenericMotionEvent(MotionEvent event) { return base.dispatchGenericMotionEvent(event); }
        @Override public boolean dispatchPopulateAccessibilityEvent(AccessibilityEvent event) { return base.dispatchPopulateAccessibilityEvent(event); }
        @Override public View onCreatePanelView(int featureId) { return base.onCreatePanelView(featureId); }
        @Override public boolean onCreatePanelMenu(int featureId, Menu menu) { return base.onCreatePanelMenu(featureId, menu); }
        @Override public boolean onPreparePanel(int featureId, View view, Menu menu) { return base.onPreparePanel(featureId, view, menu); }
        @Override public boolean onMenuOpened(int featureId, Menu menu) { return base.onMenuOpened(featureId, menu); }
        @Override public boolean onMenuItemSelected(int featureId, MenuItem item) { return base.onMenuItemSelected(featureId, item); }
        @Override public void onWindowAttributesChanged(WindowManager.LayoutParams attrs) { base.onWindowAttributesChanged(attrs); }
        @Override public void onContentChanged() { base.onContentChanged(); }
        @Override public void onWindowFocusChanged(boolean hasFocus) { base.onWindowFocusChanged(hasFocus); }
        @Override public void onAttachedToWindow() { base.onAttachedToWindow(); }
        @Override public void onDetachedFromWindow() { base.onDetachedFromWindow(); }
        @Override public void onPanelClosed(int featureId, Menu menu) { base.onPanelClosed(featureId, menu); }
        @Override public boolean onSearchRequested() { return base.onSearchRequested(); }
        @Override public boolean onSearchRequested(SearchEvent searchEvent) { return base.onSearchRequested(searchEvent); }
        @Override public ActionMode onWindowStartingActionMode(ActionMode.Callback callback) { return base.onWindowStartingActionMode(callback); }
        @Override public ActionMode onWindowStartingActionMode(ActionMode.Callback callback, int type) { return base.onWindowStartingActionMode(callback, type); }
        @Override public void onActionModeStarted(ActionMode mode) { base.onActionModeStarted(mode); }
        @Override public void onActionModeFinished(ActionMode mode) { base.onActionModeFinished(mode); }
    }
}
