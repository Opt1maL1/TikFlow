package dev.tikflow;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;

import java.util.Map;
import java.util.Random;
import java.util.WeakHashMap;

/**
 * Lightweight, touch-transparent falling snow overlay rendered over the entire UI.
 * Supports Large (gentle), Fast (tiny diagonal streaks), and Customisable modes.
 */
public final class SnowOverlay {

    public static final String KEY = "ui_snow_overlay";
    public static final String KEY_MODE = "ui_snow_mode";
    public static final String KEY_COUNT = "ui_snow_count";
    public static final String KEY_SIZE = "ui_snow_size";
    public static final String KEY_SPEED = "ui_snow_speed";
    public static final String KEY_DIR = "ui_snow_dir";
    public static final String KEY_SWAY = "ui_snow_sway";
    public static final String KEY_LIFE = "ui_snow_life";

    static final int MODE_LARGE = 0;
    static final int MODE_FAST = 1;
    static final int MODE_CUSTOM = 2;

    static final int DIR_DOWN = 0;
    static final int DIR_RIGHT = 1;
    static final int DIR_LEFT = 2;

    private static final int MAX_PARTICLES = 150;
    private static final int OVERLAY_TAG = 0x54534E57; // "TSNW"

    private static volatile Boolean cachedEnabled;
    private static volatile Integer cachedMode;
    private static volatile Integer cachedCount;
    private static volatile Integer cachedSize;
    private static volatile Integer cachedSpeed;
    private static volatile Integer cachedDir;
    private static volatile Boolean cachedSway;
    private static volatile Integer cachedLife;
    private static volatile int configVersion;

    private static final Map<Activity, java.lang.ref.WeakReference<SnowView>> VIEWS = new WeakHashMap<Activity, java.lang.ref.WeakReference<SnowView>>();

    private SnowOverlay() {}

    static void reloadSettings() {
        cachedEnabled = null;
        cachedMode = null;
        cachedCount = null;
        cachedSize = null;
        cachedSpeed = null;
        cachedDir = null;
        cachedSway = null;
        cachedLife = null;
        configVersion++;
        notifyConfigChanged();
    }

    private static SharedPreferences prefs() {
        Context context = TikFlow.context();
        if (context == null) return null;
        try {
            return context.getSharedPreferences(TikFlow.PREFS, Context.MODE_PRIVATE);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void notifyConfigChanged() {
        for (java.lang.ref.WeakReference<SnowView> ref : new java.util.ArrayList<java.lang.ref.WeakReference<SnowView>>(VIEWS.values())) {
            SnowView view = ref == null ? null : ref.get();
            if (view != null) view.postInvalidateOnAnimation();
        }
    }

    public static boolean isEnabled() {
        Boolean cached = cachedEnabled;
        if (cached != null) return cached.booleanValue();
        SharedPreferences p = prefs();
        boolean value = p != null && p.getBoolean(KEY, false);
        if (p != null) cachedEnabled = Boolean.valueOf(value);
        return value;
    }

    public static void setEnabled(Activity current, boolean on) {
        cachedEnabled = Boolean.valueOf(on);
        SharedPreferences p = prefs();
        if (p != null) p.edit().putBoolean(KEY, on).apply();
        if (on) {
            if (current != null) resumed(current);
        } else {
            detachAll();
        }
    }

    static int mode() {
        Integer v = cachedMode;
        if (v != null) return v.intValue();
        SharedPreferences p = prefs();
        int value = p == null ? MODE_LARGE : Math.max(MODE_LARGE, Math.min(MODE_CUSTOM, p.getInt(KEY_MODE, MODE_LARGE)));
        if (p != null) cachedMode = Integer.valueOf(value);
        return value;
    }

    static void setMode(int value) {
        int clamped = Math.max(MODE_LARGE, Math.min(MODE_CUSTOM, value));
        cachedMode = Integer.valueOf(clamped);
        SharedPreferences p = prefs();
        if (p != null) p.edit().putInt(KEY_MODE, clamped).apply();
        configVersion++;
        notifyConfigChanged();
    }

    static int count() {
        Integer v = cachedCount;
        if (v != null) return v.intValue();
        SharedPreferences p = prefs();
        int value = p == null ? 48 : Math.max(10, Math.min(MAX_PARTICLES, p.getInt(KEY_COUNT, 48)));
        if (p != null) cachedCount = Integer.valueOf(value);
        return value;
    }

    static void setCount(int value) {
        int clamped = Math.max(10, Math.min(MAX_PARTICLES, value));
        cachedCount = Integer.valueOf(clamped);
        SharedPreferences p = prefs();
        if (p != null) p.edit().putInt(KEY_COUNT, clamped).apply();
        configVersion++;
        notifyConfigChanged();
    }

    static int size() {
        Integer v = cachedSize;
        if (v != null) return v.intValue();
        SharedPreferences p = prefs();
        int value = p == null ? 100 : Math.max(30, Math.min(200, p.getInt(KEY_SIZE, 100)));
        if (p != null) cachedSize = Integer.valueOf(value);
        return value;
    }

    static void setSize(int value) {
        int clamped = Math.max(30, Math.min(200, value));
        cachedSize = Integer.valueOf(clamped);
        SharedPreferences p = prefs();
        if (p != null) p.edit().putInt(KEY_SIZE, clamped).apply();
        configVersion++;
        notifyConfigChanged();
    }

    static int speed() {
        Integer v = cachedSpeed;
        if (v != null) return v.intValue();
        SharedPreferences p = prefs();
        int value = p == null ? 100 : Math.max(20, Math.min(300, p.getInt(KEY_SPEED, 100)));
        if (p != null) cachedSpeed = Integer.valueOf(value);
        return value;
    }

    static void setSpeed(int value) {
        int clamped = Math.max(20, Math.min(300, value));
        cachedSpeed = Integer.valueOf(clamped);
        SharedPreferences p = prefs();
        if (p != null) p.edit().putInt(KEY_SPEED, clamped).apply();
        configVersion++;
        notifyConfigChanged();
    }

    static int direction() {
        Integer v = cachedDir;
        if (v != null) return v.intValue();
        SharedPreferences p = prefs();
        int value = p == null ? DIR_DOWN : Math.max(DIR_DOWN, Math.min(DIR_LEFT, p.getInt(KEY_DIR, DIR_DOWN)));
        if (p != null) cachedDir = Integer.valueOf(value);
        return value;
    }

    static void setDirection(int value) {
        int clamped = Math.max(DIR_DOWN, Math.min(DIR_LEFT, value));
        cachedDir = Integer.valueOf(clamped);
        SharedPreferences p = prefs();
        if (p != null) p.edit().putInt(KEY_DIR, clamped).apply();
        configVersion++;
        notifyConfigChanged();
    }

    static boolean sway() {
        Boolean v = cachedSway;
        if (v != null) return v.booleanValue();
        SharedPreferences p = prefs();
        boolean value = p == null || p.getBoolean(KEY_SWAY, true);
        if (p != null) cachedSway = Boolean.valueOf(value);
        return value;
    }

    static void setSway(boolean value) {
        cachedSway = Boolean.valueOf(value);
        SharedPreferences p = prefs();
        if (p != null) p.edit().putBoolean(KEY_SWAY, value).apply();
        configVersion++;
        notifyConfigChanged();
    }

    static int lifetime() {
        Integer v = cachedLife;
        if (v != null) return v.intValue();
        SharedPreferences p = prefs();
        int value = p == null ? 3 : Math.max(1, Math.min(12, p.getInt(KEY_LIFE, 3)));
        if (p != null) cachedLife = Integer.valueOf(value);
        return value;
    }

    static void setLifetime(int value) {
        int clamped = Math.max(1, Math.min(12, value));
        cachedLife = Integer.valueOf(clamped);
        SharedPreferences p = prefs();
        if (p != null) p.edit().putInt(KEY_LIFE, clamped).apply();
        configVersion++;
        notifyConfigChanged();
    }

    static void resumed(Activity activity) {
        if (activity == null) return;
        if (!isEnabled()) {
            detach(activity);
            return;
        }
        try {
            Window window = activity.getWindow();
            if (window == null) return;
            View decor = window.getDecorView();
            if (!(decor instanceof ViewGroup)) return;
            ViewGroup root = (ViewGroup) decor;

            java.lang.ref.WeakReference<SnowView> ref = VIEWS.get(activity);
            SnowView view = ref == null ? null : ref.get();
            if (view == null) {
                Object tagged = root.findViewWithTag(OVERLAY_TAG);
                if (tagged instanceof SnowView) {
                    view = (SnowView) tagged;
                } else {
                    view = new SnowView(activity);
                    view.setTag(OVERLAY_TAG);
                }
                VIEWS.put(activity, new java.lang.ref.WeakReference<SnowView>(view));
            }
            if (view.getParent() != root) {
                if (view.getParent() instanceof ViewGroup) {
                    ((ViewGroup) view.getParent()).removeView(view);
                }
                root.addView(view, new ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT));
            }
            view.bringToFront();
            view.setRunning(true);
        } catch (Throwable ignored) {
        }
    }

    static void paused(Activity activity) {
        if (activity == null) return;
        java.lang.ref.WeakReference<SnowView> ref = VIEWS.get(activity);
        SnowView view = ref == null ? null : ref.get();
        if (view != null) {
            view.setRunning(false);
        }
    }

    static void destroyed(Activity activity) {
        detach(activity);
    }

    private static void detach(Activity activity) {
        if (activity == null) return;
        java.lang.ref.WeakReference<SnowView> ref = VIEWS.remove(activity);
        SnowView view = ref == null ? null : ref.get();
        if (view != null) {
            view.setRunning(false);
            if (view.getParent() instanceof ViewGroup) {
                ((ViewGroup) view.getParent()).removeView(view);
            }
        }
    }

    private static void detachAll() {
        for (java.lang.ref.WeakReference<SnowView> ref : new java.util.ArrayList<java.lang.ref.WeakReference<SnowView>>(VIEWS.values())) {
            SnowView view = ref == null ? null : ref.get();
            if (view == null) continue;
            view.setRunning(false);
            if (view.getParent() instanceof ViewGroup) {
                ((ViewGroup) view.getParent()).removeView(view);
            }
        }
        VIEWS.clear();
    }

    private static final class SnowView extends View {

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Random rng = new Random();

        private final float[] x = new float[MAX_PARTICLES];
        private final float[] y = new float[MAX_PARTICLES];
        private final float[] vx = new float[MAX_PARTICLES];
        private final float[] vy = new float[MAX_PARTICLES];
        private final float[] driftAmp = new float[MAX_PARTICLES];
        private final float[] driftFreq = new float[MAX_PARTICLES];
        private final float[] phase = new float[MAX_PARTICLES];
        private final float[] radius = new float[MAX_PARTICLES];
        private final float[] age = new float[MAX_PARTICLES];
        private final float[] life = new float[MAX_PARTICLES];
        private final float[] baseAlpha = new float[MAX_PARTICLES];

        private final float density;
        private boolean initialized;
        private boolean running;
        private long lastFrameMs;

        private int appliedVersion = -1;
        private int activeCount = 42;
        private int activeMode = MODE_LARGE;
        private float speedScale = 1f;
        private float sizeScale = 1f;
        private int dir = DIR_DOWN;
        private boolean swayOn = true;
        private float baseLife = 3f;

        SnowView(Context context) {
            super(context);
            this.density = Math.max(1f, context.getResources().getDisplayMetrics().density);
            paint.setColor(0xFFFFFFFF);
            paint.setStyle(Paint.Style.FILL);
            setClickable(false);
            setFocusable(false);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            return false;
        }

        void setRunning(boolean run) {
            if (this.running == run) return;
            this.running = run;
            if (run) {
                lastFrameMs = SystemClock.uptimeMillis();
                postInvalidateOnAnimation();
            }
        }

        private void syncConfig(int w, int h) {
            int ver = configVersion;
            if (appliedVersion == ver && initialized) return;
            appliedVersion = ver;
            activeMode = SnowOverlay.mode();
            if (activeMode == MODE_LARGE) {
                activeCount = 42;
                swayOn = true;
            } else if (activeMode == MODE_FAST) {
                activeCount = 78;
                swayOn = false;
            } else {
                activeCount = SnowOverlay.count();
                sizeScale = SnowOverlay.size() / 100f;
                speedScale = SnowOverlay.speed() / 100f;
                dir = SnowOverlay.direction();
                swayOn = SnowOverlay.sway();
                baseLife = SnowOverlay.lifetime();
            }
            if (w > 0 && h > 0) {
                initialized = true;
                for (int i = 0; i < activeCount; i++) {
                    spawn(i, w, h, true);
                }
            }
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            if (w > 0 && h > 0 && !initialized) {
                syncConfig(w, h);
            }
        }

        private void spawn(int i, int w, int h, boolean initial) {
            x[i] = rng.nextFloat() * w;
            y[i] = initial ? rng.nextFloat() * h : (rng.nextFloat() * h * 0.85f);

            if (activeMode == MODE_LARGE) {
                vy[i] = (26f + rng.nextFloat() * 38f) * density;
                vx[i] = 0f;
                driftAmp[i] = (6f + rng.nextFloat() * 14f) * density;
                driftFreq[i] = 1.2f + rng.nextFloat() * 1.8f;
                radius[i] = (1.1f + rng.nextFloat() * 1.7f) * density;
                life[i] = 2.0f + rng.nextFloat() * 2.2f;
                baseAlpha[i] = 0.45f + rng.nextFloat() * 0.45f;
            } else if (activeMode == MODE_FAST) {
                vy[i] = (155f + rng.nextFloat() * 110f) * density;
                vx[i] = vy[i] * (0.48f + rng.nextFloat() * 0.20f);
                driftAmp[i] = 0f;
                driftFreq[i] = 0f;
                radius[i] = (0.55f + rng.nextFloat() * 0.70f) * density;
                life[i] = 1.4f + rng.nextFloat() * 1.2f;
                baseAlpha[i] = 0.50f + rng.nextFloat() * 0.45f;
            } else {
                vy[i] = (28f + rng.nextFloat() * 42f) * density * speedScale;
                if (dir == DIR_RIGHT) {
                    vx[i] = vy[i] * (0.45f + rng.nextFloat() * 0.25f);
                } else if (dir == DIR_LEFT) {
                    vx[i] = -vy[i] * (0.45f + rng.nextFloat() * 0.25f);
                } else {
                    vx[i] = 0f;
                }
                if (swayOn) {
                    driftAmp[i] = (6f + rng.nextFloat() * 14f) * density;
                    driftFreq[i] = 1.2f + rng.nextFloat() * 1.8f;
                } else {
                    driftAmp[i] = 0f;
                    driftFreq[i] = 0f;
                }
                radius[i] = (1.0f + rng.nextFloat() * 1.5f) * density * sizeScale;
                life[i] = Math.max(0.6f, baseLife * (0.7f + rng.nextFloat() * 0.6f));
                baseAlpha[i] = 0.45f + rng.nextFloat() * 0.45f;
            }
            phase[i] = rng.nextFloat() * 6.283185f;
            age[i] = initial ? rng.nextFloat() * life[i] : 0f;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            syncConfig(w, h);

            long now = SystemClock.uptimeMillis();
            float dt = lastFrameMs > 0L ? (now - lastFrameMs) / 1000f : 0.016f;
            lastFrameMs = now;
            if (dt < 0f) dt = 0f;
            if (dt > 0.05f) dt = 0.05f;

            for (int i = 0; i < activeCount; i++) {
                age[i] += dt;
                if (age[i] >= life[i]) {
                    spawn(i, w, h, false);
                }

                x[i] += vx[i] * dt;
                y[i] += vy[i] * dt;

                float r = radius[i];
                if (x[i] < -r * 2f) x[i] += w + r * 4f;
                else if (x[i] > w + r * 2f) x[i] -= w + r * 4f;

                if (y[i] > h + r * 2f) {
                    spawn(i, w, h, false);
                }

                float t = age[i] / life[i];
                float fade;
                if (t < 0.15f) {
                    fade = t / 0.15f;
                } else if (t > 0.75f) {
                    fade = (1f - t) / 0.25f;
                } else {
                    fade = 1f;
                }
                if (fade < 0f) fade = 0f;
                if (fade > 1f) fade = 1f;

                int alpha = Math.round(255f * baseAlpha[i] * fade);
                if (alpha <= 1) continue;

                float sway = swayOn ? (float) Math.sin(phase[i] + age[i] * driftFreq[i]) * driftAmp[i] : 0f;
                paint.setAlpha(alpha);
                canvas.drawCircle(x[i] + sway, y[i], r, paint);
            }

            if (running && isAttachedToWindow() && getVisibility() == VISIBLE && SnowOverlay.isEnabled()) {
                postInvalidateOnAnimation();
            }
        }
    }
}
