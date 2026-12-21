package dev.tikflow;

import android.app.Activity;
import android.content.Context;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Double-tap on a comment body to like that comment.
 * Single taps on a comment body are briefly held (180ms) and replayed if no second tap
 * arrives, so reply/scroll/long-press continue to work naturally.
 */
final class CommentDoubleTap {

    static final String KEY = "comment_double_tap_like";

    private static final int COMMENT_WINDOW_ID = 0x7f0a1911;
    private static final int KEYBOARD_OVERLAY_ID = 0x7f0a1903;
    private static final int COMMENT_ROW_ID = 0x7f0a1b88;
    private static final int COMMENT_TAG = 0x5454434D;
    private static final int LIKE_CONTAINER_ID = 0x7f0a47ef;
    private static final int LIKE_COUNT_ID = 0x7f0a923f;
    private static final int LIKE_BAR_ID = 0x7f0a218f;
    private static final int REPLY_BTN_ID = 0x7f0a1959;
    private static final long DOUBLE_TAP_WINDOW_MS = 180L;
    private static final long SINGLE_TAP_MAX_DOWN_MS = 250L;

    private static volatile Boolean cachedEnabled;

    private static boolean trackingCommentTap;
    private static boolean movedBeyondSlop;
    private static boolean secondTapActive;
    private static boolean replaying;

    private static float downX;
    private static float downY;
    private static long downAtMs;

    private static WeakReference<View> trackedRow = new WeakReference<>(null);
    private static WeakReference<View> trackedLikeBtn = new WeakReference<>(null);

    private static long pendingUpAtMs;
    private static float pendingX;
    private static float pendingY;
    private static float pendingRawX;
    private static float pendingRawY;
    private static long pendingDownTime;
    private static int pendingMetaState;
    private static int pendingSource;
    private static WeakReference<View> pendingRow = new WeakReference<>(null);
    private static WeakReference<View> pendingDecor = new WeakReference<>(null);
    private static WeakReference<Window.Callback> pendingCallback = new WeakReference<>(null);

    private static final int[] TMP_LOC = new int[2];
    private static final int[] TMP_DECOR_LOC = new int[2];

    private static final Runnable replaySingleTap = () -> {
        View decor = pendingDecor.get();
        Window.Callback cb = pendingCallback.get();
        float x = pendingX;
        float y = pendingY;
        long downTime = pendingDownTime;
        int meta = pendingMetaState;
        int source = pendingSource;
        clearPending();
        if (decor == null || cb == null || !decor.isAttachedToWindow()) return;

        long now = SystemClock.uptimeMillis();
        MotionEvent downEv = null;
        MotionEvent upEv = null;
        replaying = true;
        try {
            downEv = MotionEvent.obtain(downTime, now, MotionEvent.ACTION_DOWN, x, y, meta);
            downEv.setSource(source);
            cb.dispatchTouchEvent(downEv);

            upEv = MotionEvent.obtain(downTime, now + 12L, MotionEvent.ACTION_UP, x, y, meta);
            upEv.setSource(source);
            cb.dispatchTouchEvent(upEv);
        } catch (Throwable ignored) {
        } finally {
            replaying = false;
            if (downEv != null) downEv.recycle();
            if (upEv != null) upEv.recycle();
        }
    };

    private CommentDoubleTap() {}

    static boolean isEnabled() {
        Boolean known = cachedEnabled;
        if (known != null) return known;
        Context context = TikFlow.context();
        if (context == null) return false;
        boolean value = context.getSharedPreferences(TikFlow.PREFS, 0).getBoolean(KEY, false);
        cachedEnabled = value;
        return value;
    }

    static void setEnabled(boolean value) {
        cachedEnabled = value;
        Context context = TikFlow.context();
        if (context != null) {
            context.getSharedPreferences(TikFlow.PREFS, 0).edit().putBoolean(KEY, value).apply();
        }
    }

    static boolean onTouch(Activity activity, MotionEvent event, Window.Callback base) {
        if (replaying || !isEnabled() || activity == null || event == null || base == null) {
            return false;
        }
        if (activity.getClass().getName().startsWith("dev.tikflow.")) {
            return false;
        }
        Window window = activity.getWindow();
        if (window == null) return false;
        View decor = window.getDecorView();
        if (decor == null) return false;

        int action = event.getActionMasked();
        float rawX = event.getRawX();
        float rawY = event.getRawY();
        float density = Math.max(1f, activity.getResources().getDisplayMetrics().density);
        int touchSlop = ViewConfiguration.get(activity).getScaledTouchSlop();

        if (action == MotionEvent.ACTION_DOWN) {
            trackingCommentTap = false;
            movedBeyondSlop = false;
            secondTapActive = false;
            trackedRow.clear();
            trackedLikeBtn.clear();

            View row = findCommentRow(decor, rawX, rawY);
            if (row == null) {
                cancelPendingAndReplayNow();
                return false;
            }
            if (isControlHit(row, rawX, rawY, density)) {
                cancelPendingAndReplayNow();
                return false;
            }
            View likeBtn = findLikeButton(row);
            if (likeBtn == null) {
                cancelPendingAndReplayNow();
                return false;
            }

            long now = SystemClock.uptimeMillis();
            View prevRow = pendingRow.get();
            float maxDist = 64f * density;
            if (prevRow == row
                    && now - pendingUpAtMs <= DOUBLE_TAP_WINDOW_MS
                    && Math.hypot(rawX - pendingRawX, rawY - pendingRawY) <= maxDist) {
                decor.removeCallbacks(replaySingleTap);
                clearPending();
                secondTapActive = true;
                tapView(decor, base, likeBtn, event.getSource());
                HapticEngine.play(activity, HapticEngine.HEART_LIKE);
                return true;
            }

            cancelPendingAndReplayNow();
            trackingCommentTap = true;
            downX = rawX;
            downY = rawY;
            downAtMs = now;
            trackedRow = new WeakReference<>(row);
            trackedLikeBtn = new WeakReference<>(likeBtn);
            return false;
        }

        if (action == MotionEvent.ACTION_MOVE) {
            if (secondTapActive) return true;
            if (trackingCommentTap) {
                if (Math.abs(rawX - downX) > touchSlop || Math.abs(rawY - downY) > touchSlop) {
                    movedBeyondSlop = true;
                    trackingCommentTap = false;
                    trackedRow.clear();
                    trackedLikeBtn.clear();
                }
            }
            return false;
        }

        if (action == MotionEvent.ACTION_UP) {
            if (secondTapActive) {
                secondTapActive = false;
                return true;
            }
            if (trackingCommentTap) {
                View row = trackedRow.get();
                View likeBtn = trackedLikeBtn.get();
                boolean wasMoved = movedBeyondSlop;
                long elapsed = SystemClock.uptimeMillis() - downAtMs;
                trackingCommentTap = false;
                trackedRow.clear();
                trackedLikeBtn.clear();

                if (!wasMoved && elapsed <= SINGLE_TAP_MAX_DOWN_MS && row != null && likeBtn != null && row.isAttachedToWindow()) {
                    sendCancel(base, event);
                    pendingUpAtMs = SystemClock.uptimeMillis();
                    pendingX = event.getX();
                    pendingY = event.getY();
                    pendingRawX = rawX;
                    pendingRawY = rawY;
                    pendingDownTime = event.getDownTime();
                    pendingMetaState = event.getMetaState();
                    pendingSource = event.getSource();
                    pendingRow = new WeakReference<>(row);
                    pendingDecor = new WeakReference<>(decor);
                    pendingCallback = new WeakReference<>(base);
                    decor.removeCallbacks(replaySingleTap);
                    decor.postDelayed(replaySingleTap, DOUBLE_TAP_WINDOW_MS);
                    return true;
                }
            }
            return false;
        }

        if (action == MotionEvent.ACTION_CANCEL) {
            trackingCommentTap = false;
            movedBeyondSlop = false;
            secondTapActive = false;
            trackedRow.clear();
            trackedLikeBtn.clear();
            return false;
        }

        return false;
    }

    private static void tapView(View decor, Window.Callback base, View target, int source) {
        if (decor == null || base == null || target == null || !target.isAttachedToWindow()) return;
        target.getLocationOnScreen(TMP_LOC);
        decor.getLocationOnScreen(TMP_DECOR_LOC);
        float winX = (TMP_LOC[0] + target.getWidth() * 0.5f) - TMP_DECOR_LOC[0];
        float winY = (TMP_LOC[1] + target.getHeight() * 0.5f) - TMP_DECOR_LOC[1];
        long downTime = SystemClock.uptimeMillis();
        MotionEvent downEv = null;
        MotionEvent upEv = null;
        replaying = true;
        try {
            downEv = MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, winX, winY, 0);
            downEv.setSource(source);
            base.dispatchTouchEvent(downEv);

            upEv = MotionEvent.obtain(downTime, downTime + 12L, MotionEvent.ACTION_UP, winX, winY, 0);
            upEv.setSource(source);
            base.dispatchTouchEvent(upEv);
        } catch (Throwable ignored) {
        } finally {
            replaying = false;
            if (downEv != null) downEv.recycle();
            if (upEv != null) upEv.recycle();
        }
    }

    private static void cancelPendingAndReplayNow() {
        View decor = pendingDecor.get();
        if (decor != null) {
            decor.removeCallbacks(replaySingleTap);
            if (pendingCallback.get() != null) {
                replaySingleTap.run();
                return;
            }
        }
        clearPending();
    }

    private static void clearPending() {
        pendingUpAtMs = 0L;
        pendingRow.clear();
        pendingDecor.clear();
        pendingCallback.clear();
    }

    private static void sendCancel(Window.Callback base, MotionEvent source) {
        MotionEvent cancel = null;
        replaying = true;
        try {
            cancel = MotionEvent.obtain(source);
            cancel.setAction(MotionEvent.ACTION_CANCEL);
            base.dispatchTouchEvent(cancel);
        } catch (Throwable ignored) {
        } finally {
            replaying = false;
            if (cancel != null) cancel.recycle();
        }
    }

    private static View findCommentRow(View decor, float rawX, float rawY) {
        int decorW = decor.getWidth();
        int decorH = decor.getHeight();
        if (decorW <= 0 || decorH <= 0) return null;

        View kb = decor.findViewById(KEYBOARD_OVERLAY_ID);
        if (kb instanceof ViewGroup && kb.isShown()) {
            ViewGroup kbGroup = (ViewGroup) kb;
            for (int i = 0; i < kbGroup.getChildCount(); i++) {
                View child = kbGroup.getChildAt(i);
                if (child != null && child.getVisibility() == View.VISIBLE
                        && child.getWidth() > 0 && child.getHeight() > 0
                        && hitView(child, rawX, rawY)) {
                    return null;
                }
            }
        }

        View commentWindow = decor.findViewById(COMMENT_WINDOW_ID);
        if (commentWindow == null || !commentWindow.isShown()) return null;

        return findRowAt(commentWindow, rawX, rawY, decorW, decorH, 0);
    }

    private static View findRowAt(View view, float rawX, float rawY, int decorW, int decorH, int depth) {
        if (depth > 28 || view == null || view.getVisibility() != View.VISIBLE
                || !view.isShown() || view.getAlpha() < 0.02f) {
            return null;
        }
        if (!hitView(view, rawX, rawY)) {
            return null;
        }
        if (view instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) view;
            for (int i = vg.getChildCount() - 1; i >= 0; i--) {
                View nested = findRowAt(vg.getChildAt(i), rawX, rawY, decorW, decorH, depth + 1);
                if (nested != null) return nested;
            }
            int id = view.getId();
            boolean tagged = Boolean.TRUE.equals(view.getTag(COMMENT_TAG));
            if ((id == COMMENT_ROW_ID || tagged)
                    && view.getWidth() > decorW * 0.55f
                    && view.getHeight() < decorH * 0.75f) {
                return view;
            }
        }
        return null;
    }

    private static View findDeepestView(View view, float rawX, float rawY, int depth) {
        if (depth > 30 || view == null || view.getVisibility() != View.VISIBLE || view.getAlpha() < 0.02f) {
            return null;
        }
        if (!hitView(view, rawX, rawY)) {
            return null;
        }
        if (view instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) view;
            for (int i = vg.getChildCount() - 1; i >= 0; i--) {
                View hit = findDeepestView(vg.getChildAt(i), rawX, rawY, depth + 1);
                if (hit != null) return hit;
            }
        }
        return view;
    }

    private static boolean hitView(View view, float rawX, float rawY) {
        if (view.getWidth() <= 0 || view.getHeight() <= 0) return false;
        view.getLocationOnScreen(TMP_LOC);
        return rawX >= TMP_LOC[0] && rawX < TMP_LOC[0] + view.getWidth()
                && rawY >= TMP_LOC[1] && rawY < TMP_LOC[1] + view.getHeight();
    }

    private static boolean isControlHit(View row, float rawX, float rawY, float density) {
        View likeBar = row.findViewById(LIKE_BAR_ID);
        if (likeBar != null && likeBar.getVisibility() == View.VISIBLE && hitView(likeBar, rawX, rawY)) {
            return true;
        }
        View replyBtn = row.findViewById(REPLY_BTN_ID);
        if (replyBtn != null && replyBtn.getVisibility() == View.VISIBLE && hitView(replyBtn, rawX, rawY)) {
            return true;
        }

        row.getLocationOnScreen(TMP_LOC);
        float rowLeft = TMP_LOC[0];
        float rowTop = TMP_LOC[1];
        float rowW = row.getWidth();
        if (rowW > 0f) {
            // Top-left 52dp x 52dp hosts the user avatar
            if (rawX <= rowLeft + 52f * density && rawY <= rowTop + 52f * density) return true;
        }

        View hit = findDeepestView(row, rawX, rawY, 0);
        View cursor = hit;
        while (cursor != null && cursor != row) {
            if (cursor instanceof TextView) {
                CharSequence cs = ((TextView) cursor).getText();
                if (cs != null) {
                    String s = cs.toString().trim().toLowerCase(Locale.ROOT);
                    if (s.contains("http://") || s.contains("https://") || s.contains("www.") || s.contains("t.me/")) {
                        return true;
                    }
                    if (isActionText(s)) {
                        return true;
                    }
                }
            }
            cursor = cursor.getParent() instanceof View ? (View) cursor.getParent() : null;
        }
        return false;
    }

    private static boolean isActionText(String s) {
        if (s.isEmpty() || s.length() > 42) return false;
        return s.equals("ответить") || s.equals("reply")
                || s.startsWith("посмотреть ") || s.startsWith("view ")
                || s.equals("скрыть") || s.equals("hide")
                || s.contains("перевести") || s.contains("translate")
                || s.contains("показать оригинал") || s.contains("see original");
    }

    private static View findLikeButton(View row) {
        View direct = row.findViewById(LIKE_CONTAINER_ID);
        if (isUsableTarget(direct)) return direct;

        View count = row.findViewById(LIKE_COUNT_ID);
        if (isUsableTarget(count)) {
            View parent = count.getParent() instanceof View ? (View) count.getParent() : null;
            float rowW = row.getWidth();
            if (parent != null && parent != row && isUsableTarget(parent) && (rowW <= 0f || parent.getWidth() < rowW * 0.45f)) {
                return parent;
            }
            return count;
        }

        List<View> allViews = new ArrayList<>();
        collectVisible(row, allViews, 0);
        for (View v : allViews) {
            if (v == row) continue;
            if (isNamedLikeButton(v)) {
                return v;
            }
        }
        return null;
    }

    private static boolean isUsableTarget(View v) {
        return v != null && v.getVisibility() == View.VISIBLE && v.isShown()
                && v.getWidth() > 0 && v.getHeight() > 0;
    }

    private static void collectVisible(View view, List<View> out, int depth) {
        if (depth > 16 || view == null || view.getVisibility() != View.VISIBLE || !view.isShown()) return;
        out.add(view);
        if (view instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) view;
            for (int i = 0; i < vg.getChildCount(); i++) {
                collectVisible(vg.getChildAt(i), out, depth + 1);
            }
        }
    }

    private static boolean isNamedLikeButton(View v) {
        String name = entryName(v);
        CharSequence cd = v.getContentDescription();
        String desc = cd == null ? "" : cd.toString().toLowerCase(Locale.ROOT);
        if (containsAny(name, "dislike", "hate", "bury")
                || containsAny(desc, "dislike", "не нравится", "дизлайк")) {
            return false;
        }
        return containsAny(name, "digg", "like", "heart")
                || containsAny(desc, "like", "лайк", "нравится", "подобається");
    }

    private static String entryName(View v) {
        int id = v.getId();
        if (id == View.NO_ID) return "";
        try {
            return v.getResources().getResourceEntryName(id).toLowerCase(Locale.ROOT);
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static boolean containsAny(String hay, String... needles) {
        if (hay == null || hay.isEmpty()) return false;
        for (String n : needles) {
            if (hay.contains(n)) return true;
        }
        return false;
    }
}
