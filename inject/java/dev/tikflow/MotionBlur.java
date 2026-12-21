package dev.tikflow;

import android.app.Activity;
import android.content.Context;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.WeakHashMap;

/**
 * Lightweight motion blur: whatever scrolls is blurred along the way it moves,
 * using zero-reflection delta tracking, quantized 1D RenderEffect passes, and
 * frame-rate independent decay. Android 12 and later (RenderEffect).
 */
public final class MotionBlur {

    private MotionBlur() {}

    static final String KEY = "motion_blur", STRENGTH = "motion_blur_strength";
    private static final int TAG = 0x7e0d0442;

    private static Boolean on;
    private static int strength = -1;

    static boolean on() {
        if (on == null) {
            Context c = TikFlow.context();
            if (c == null) return false;
            on = c.getSharedPreferences(TikFlow.PREFS, Context.MODE_PRIVATE).getBoolean(KEY, false);
        }
        return on && android.os.Build.VERSION.SDK_INT >= 31;
    }

    static void set(boolean value) {
        on = value;
        Context c = TikFlow.context();
        if (c != null) c.getSharedPreferences(TikFlow.PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, value).apply();
    }

    /** 0 to 100: how much blur a given speed makes. */
    static int strength() {
        if (strength < 0) {
            Context c = TikFlow.context();
            strength = c == null ? 50 : c.getSharedPreferences(TikFlow.PREFS, Context.MODE_PRIVATE).getInt(STRENGTH, 50);
        }
        return strength;
    }

    static void setStrength(int value) {
        strength = Math.max(0, Math.min(100, value));
        Context c = TikFlow.context();
        if (c != null) c.getSharedPreferences(TikFlow.PREFS, Context.MODE_PRIVATE).edit().putInt(STRENGTH, strength).apply();
    }

    /**
     * Asked by TikTok's player settings (PlayerSettingService.isUseSurfaceView) when a player
     * is made: with the blur on, the answer is no, and the video comes in a TextureView.
     */
    public static boolean textureVideo() {
        try {
            return on();
        } catch (Throwable ignored) {
            return false;
        }
    }

    // --------------------------------------------------------------- the screens

    static void attach(Activity activity) {
        if (!on()) return;
        try {
            View decor = activity.getWindow().getDecorView();
            if (decor.getTag(TAG) instanceof Watcher) return;
            ViewTreeObserver tree = decor.getViewTreeObserver();
            if (!tree.isAlive()) return;
            Watcher watcher = new Watcher(decor);
            decor.setTag(TAG, watcher);
            tree.addOnGlobalLayoutListener(watcher);
            tree.addOnPreDrawListener(watcher);
            decor.addOnAttachStateChangeListener(watcher);
        } catch (Throwable error) {
            Diary.note("motion blur: " + error);
        }
    }

    private static RenderEffect blur1D(float rx, float ry) {
        try {
            return RenderEffect.createBlurEffect(rx, ry, Shader.TileMode.CLAMP);
        } catch (Throwable ignored) {
            return RenderEffect.createBlurEffect(Math.max(0.01f, rx), Math.max(0.01f, ry), Shader.TileMode.CLAMP);
        }
    }

    /** One thing that scrolls, and where it was on the last frame. */
    private static final class Mover {
        final WeakReference<View> viewRef;
        WeakReference<View> childRef = new WeakReference<>(null);
        int scrollX, scrollY;
        int childLeft, childTop;
        float blurX, blurY, shownX = -1f, shownY = -1f;
        boolean known;

        Mover(View view) {
            this.viewRef = new WeakReference<>(view);
        }
    }

    private static final java.util.HashMap<Class<?>, Boolean> SCROLL_TYPES = new java.util.HashMap<>();

    private static final class Watcher implements ViewTreeObserver.OnGlobalLayoutListener,
            ViewTreeObserver.OnPreDrawListener, View.OnAttachStateChangeListener {
        final WeakReference<View> root;
        final WeakHashMap<View, Mover> map = new WeakHashMap<>();
        final ArrayList<Mover> list = new ArrayList<>();
        final int[] budget = new int[1];
        final float density;
        long found;
        long lastFrameMs;

        Watcher(View root) {
            this.root = new WeakReference<>(root);
            this.density = root.getResources().getDisplayMetrics().density;
        }

        @Override public void onViewAttachedToWindow(View view) {}

        private void detach(View view) {
            if (view != null) {
                ViewTreeObserver tree = view.getViewTreeObserver();
                if (tree.isAlive()) {
                    tree.removeOnGlobalLayoutListener(this);
                    tree.removeOnPreDrawListener(this);
                }
                view.removeOnAttachStateChangeListener(this);
                if (view.getTag(TAG) == this) view.setTag(TAG, null);
            }
            for (int i = list.size() - 1; i >= 0; i--) {
                View v = list.get(i).viewRef.get();
                if (v != null) v.setRenderEffect(null);
            }
            map.clear();
            list.clear();
        }

        @Override
        public void onViewDetachedFromWindow(View view) {
            detach(view);
        }

        @Override
        public void onGlobalLayout() {
            if (!on()) {
                detach(root.get());
                return;
            }
            long now = SystemClock.uptimeMillis();
            if (now - found < 1500L) return;
            found = now;
            View top = root.get();
            if (top != null) {
                budget[0] = 4000;
                find(top, budget, Math.round(120f * density));
            }
        }

        private void find(View view, int[] budget, int minSize) {
            if (budget[0]-- <= 0 || view.getVisibility() != View.VISIBLE) return;
            if (view.getWidth() >= minSize && view.getHeight() >= minSize && scrolls(view)) {
                if (!map.containsKey(view)) {
                    Mover m = new Mover(view);
                    map.put(view, m);
                    list.add(m);
                }
                return; // skip nested scrollables inside already-tracked scrollables
            }
            if (view instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) view;
                int n = group.getChildCount();
                for (int i = 0; i < n; i++) find(group.getChildAt(i), budget, minSize);
            }
        }

        private boolean scrolls(View view) {
            Class<?> cls = view.getClass();
            Boolean cached = SCROLL_TYPES.get(cls);
            if (cached != null) return cached;
            boolean result = view instanceof android.widget.ScrollView
                    || view instanceof android.widget.HorizontalScrollView
                    || view instanceof android.widget.AbsListView;
            if (!result) {
                for (Class<?> c = cls; c != null && c != View.class; c = c.getSuperclass()) {
                    String name = c.getName();
                    if (name.equals("androidx.recyclerview.widget.RecyclerView")
                            || name.equals("androidx.viewpager.widget.ViewPager")
                            || name.endsWith(".VerticalViewPager")
                            || name.equals("androidx.core.widget.NestedScrollView")) {
                        result = true;
                        break;
                    }
                }
            }
            SCROLL_TYPES.put(cls, result);
            return result;
        }

        @Override
        public boolean onPreDraw() {
            if (!on()) {
                detach(root.get());
                return true;
            }
            if (list.isEmpty()) return true;

            long now = SystemClock.uptimeMillis();
            float dt = lastFrameMs > 0L ? Math.min(64f, Math.max(4f, now - lastFrameMs)) : 16.6f;
            lastFrameMs = now;
            float decay = (float) Math.pow(0.70, dt / 16.6f);

            float gain = 0.14f + 0.36f * strength() / 100f;
            float most = 16f * density;
            float step = 1.5f * density;
            float cutoff = 1.0f * density;

            for (int i = list.size() - 1; i >= 0; i--) {
                Mover m = list.get(i);
                View view = m.viewRef.get();
                if (view == null) {
                    list.remove(i);
                    continue;
                }
                if (!view.isAttachedToWindow() || !view.isShown()) {
                    m.known = false;
                    clear(view, m);
                    continue;
                }

                int sx = view.getScrollX();
                int sy = view.getScrollY();
                View first = view instanceof ViewGroup && ((ViewGroup) view).getChildCount() > 0
                        ? ((ViewGroup) view).getChildAt(0) : null;

                if (!m.known) {
                    m.scrollX = sx;
                    m.scrollY = sy;
                    if (first != null) {
                        m.childRef = new WeakReference<>(first);
                        m.childLeft = first.getLeft();
                        m.childTop = first.getTop();
                    }
                    m.known = true;
                    continue;
                }

                float dx = Math.abs(sx - m.scrollX);
                float dy = Math.abs(sy - m.scrollY);
                m.scrollX = sx;
                m.scrollY = sy;

                if (dx == 0f && dy == 0f && first != null) {
                    View prevChild = m.childRef.get();
                    if (prevChild == first) {
                        dx = Math.abs(first.getLeft() - m.childLeft);
                        dy = Math.abs(first.getTop() - m.childTop);
                    } else if (prevChild != null && prevChild.getParent() == view) {
                        dx = Math.abs(prevChild.getLeft() - m.childLeft);
                        dy = Math.abs(prevChild.getTop() - m.childTop);
                    }
                }
                if (first != null) {
                    if (m.childRef.get() != first) m.childRef = new WeakReference<>(first);
                    m.childLeft = first.getLeft();
                    m.childTop = first.getTop();
                } else {
                    m.childRef.clear();
                }

                m.blurX = Math.max(Math.min(most, dx * gain), m.blurX * decay);
                m.blurY = Math.max(Math.min(most, dy * gain), m.blurY * decay);
                if (m.blurX < cutoff) m.blurX = 0f;
                if (m.blurY < cutoff) m.blurY = 0f;

                float qx = m.blurX == 0f ? 0f : Math.round(m.blurX / step) * step;
                float qy = m.blurY == 0f ? 0f : Math.round(m.blurY / step) * step;
                if (qx != m.shownX || qy != m.shownY) {
                    m.shownX = qx;
                    m.shownY = qy;
                    if (qx == 0f && qy == 0f) {
                        view.setRenderEffect(null);
                    } else if (qy >= qx) {
                        view.setRenderEffect(blur1D(0f, qy));
                    } else {
                        view.setRenderEffect(blur1D(qx, 0f));
                    }
                }
                if (m.blurX > 0f || m.blurY > 0f) view.postInvalidateOnAnimation();
            }
            return true;
        }

        private void clear(View view, Mover m) {
            if (m.shownX != 0f || m.shownY != 0f) {
                view.setRenderEffect(null);
                m.shownX = m.shownY = 0f;
                m.blurX = m.blurY = 0f;
            }
        }
    }
}
