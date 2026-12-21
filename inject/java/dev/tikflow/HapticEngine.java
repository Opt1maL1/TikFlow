package dev.tikflow;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.HapticFeedbackConstants;
import android.view.View;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.Locale;

/**
 * Premium multi-vendor haptic engine for TikFlow.
 *
 * Supports Oplus/Oppo/OnePlus/Realme LinearmotorVibrator (including multi-beat
 * patterns), Vivo/iQOO linear haptics, Samsung OneUI haptics, Android 11+
 * VibrationEffect.Composition primitives, and sculpted amplitude waveforms.
 * All reflection handles are probed once and cached for zero-overhead playback.
 */
public final class HapticEngine {

    public static final String KEY_ENABLED = "premium_haptics_on";
    public static final String KEY_INTENSITY = "premium_haptics_intensity";
    public static final String KEY_EXTENDED = "premium_haptics_extended";
    static final String KEY_RESTORE_POWER_HAPTICS = "premium_haptics_restore_power";

    public static final int INTENSITY_SOFT = 0;
    public static final int INTENSITY_BALANCED = 1;
    public static final int INTENSITY_DEEP = 2;

    public static final int TAP_LIGHT = 0;
    public static final int TAP_CRISP = 1;
    public static final int SWITCH_ON = 2;
    public static final int SWITCH_OFF = 3;
    public static final int HEART_LIKE = 4;
    public static final int LONG_PRESS = 5;
    public static final int SUCCESS = 6;
    public static final int ERROR = 7;
    public static final int TICK_SCROLL = 8;
    public static final int FEED_SWIPE = 9;
    public static final int TAB_SWITCH = 10;
    public static final int BUTTON_PRESS = 11;
    public static final int SLIDER_STEP = 12;
    public static final int SHEET_OPEN = 13;
    public static final int RELEASE_SNAP = 14;

    // Android VibrationEffect.Composition primitive IDs (API 30+)
    private static final int PRIMITIVE_CLICK = 1;
    private static final int PRIMITIVE_THUD = 2;
    private static final int PRIMITIVE_QUICK_RISE = 4;
    private static final int PRIMITIVE_QUICK_FALL = 6;
    private static final int PRIMITIVE_TICK = 7;
    private static final int PRIMITIVE_LOW_TICK = 8;

    private static volatile Boolean cachedEnabled;
    private static volatile Integer cachedIntensity;
    private static volatile Boolean cachedExtended;
    private static volatile long lastPlayedAt;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    // Cached Oplus handles
    private static volatile boolean oplusProbed;
    private static volatile Object oplusService;
    private static volatile Method oplusVibrateMethod;
    private static volatile Constructor<?> oplusBuilderCtor;
    private static volatile Method oplusEffectTypeMethod;
    private static volatile Method oplusStrengthMethod;
    private static volatile Method oplusStrengthEnabledMethod;
    private static volatile Method oplusAsyncMethod;
    private static volatile Method oplusBuildMethod;

    // Cached Vivo handle
    private static volatile boolean vivoProbed;
    private static volatile Method vivoVibrateIntMethod;

    // Cached Samsung handles
    private static volatile boolean samsungProbed;
    private static volatile Method samsungIdxMethod;
    private static volatile Method samsungCreateMethod;
    private static volatile Object samsungMagTouch;

    // Cached Android 11+ Composition handles
    private static volatile boolean primitivesProbed;
    private static volatile boolean[] primitiveSupport;
    private static volatile Method primStartComp;
    private static volatile Method primAdd;
    private static volatile Method primCompose;

    // Cached VibrationAttributes (API 33+) and AudioAttributes (API 26+)
    private static volatile boolean vibAttrProbed;
    private static volatile Object vibAttrTouch;
    private static volatile Method vibVibrateWithAttr;
    private static volatile AudioAttributes audioAttrTouch;

    private HapticEngine() {}

    static void reloadSettings() {
        cachedEnabled = null;
        cachedIntensity = null;
        cachedExtended = null;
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

    public static boolean isEnabled() {
        Boolean cached = cachedEnabled;
        if (cached != null) return cached.booleanValue();
        SharedPreferences p = prefs();
        boolean value = p != null && p.getBoolean(KEY_ENABLED, false);
        if (p != null) cachedEnabled = Boolean.valueOf(value);
        return value;
    }

    public static void setEnabled(boolean on) {
        SharedPreferences p = prefs();
        if (on) {
            boolean wasPowerDisabled = PowerSaver.isDisableHaptics();
            if (p != null) {
                p.edit()
                        .putBoolean(KEY_RESTORE_POWER_HAPTICS, wasPowerDisabled)
                        .putBoolean(KEY_ENABLED, true)
                        .apply();
            }
            if (wasPowerDisabled) {
                PowerSaver.setDisableHapticsInternal(false);
            }
            cachedEnabled = Boolean.TRUE;
        } else {
            cachedEnabled = Boolean.FALSE;
            boolean shouldRestore = p != null && p.getBoolean(KEY_RESTORE_POWER_HAPTICS, false);
            if (p != null) {
                p.edit()
                        .putBoolean(KEY_ENABLED, false)
                        .putBoolean(KEY_RESTORE_POWER_HAPTICS, false)
                        .apply();
            }
            if (shouldRestore) {
                PowerSaver.setDisableHapticsInternal(true);
            }
        }
    }

    public static boolean isExtended() {
        Boolean cached = cachedExtended;
        if (cached != null) return cached.booleanValue();
        SharedPreferences p = prefs();
        boolean value = p != null && p.getBoolean(KEY_EXTENDED, false);
        if (p != null) cachedExtended = Boolean.valueOf(value);
        return value;
    }

    public static void setExtended(boolean on) {
        cachedExtended = Boolean.valueOf(on);
        SharedPreferences p = prefs();
        if (p != null) p.edit().putBoolean(KEY_EXTENDED, on).apply();
    }

    /** Called when the user explicitly toggles PowerSaver's disable-haptics switch. */
    static void onPowerSaverHapticsChanged(boolean disabled) {
        SharedPreferences p = prefs();
        if (p != null) {
            SharedPreferences.Editor ed = p.edit().putBoolean(KEY_RESTORE_POWER_HAPTICS, false);
            if (disabled && isEnabled()) {
                ed.putBoolean(KEY_ENABLED, false);
                cachedEnabled = Boolean.FALSE;
            }
            ed.apply();
        } else if (disabled) {
            cachedEnabled = Boolean.FALSE;
        }
    }

    public static int intensity() {
        Integer cached = cachedIntensity;
        if (cached != null) return cached.intValue();
        SharedPreferences p = prefs();
        int value = p == null ? INTENSITY_BALANCED : clampIntensity(p.getInt(KEY_INTENSITY, INTENSITY_BALANCED));
        if (p != null) cachedIntensity = Integer.valueOf(value);
        return value;
    }

    public static void setIntensity(int level) {
        int clamped = clampIntensity(level);
        cachedIntensity = Integer.valueOf(clamped);
        SharedPreferences p = prefs();
        if (p != null) p.edit().putInt(KEY_INTENSITY, clamped).apply();
    }

    private static int clampIntensity(int level) {
        if (level < INTENSITY_SOFT) return INTENSITY_SOFT;
        if (level > INTENSITY_DEEP) return INTENSITY_DEEP;
        return level;
    }

    private static float intensityScale() {
        int level = intensity();
        if (level == INTENSITY_SOFT) return 0.65f;
        if (level == INTENSITY_DEEP) return 1.30f;
        return 1.0f;
    }

    public static String backendName(Context context) {
        Context ctx = context != null ? context : TikFlow.context();
        if (ctx != null && ensureOplus(ctx)) {
            return "Oplus LinearMotor (Oppo / OnePlus / Realme)";
        }
        String mfg = Build.MANUFACTURER == null ? "" : Build.MANUFACTURER.toLowerCase(Locale.ROOT);
        String brand = Build.BRAND == null ? "" : Build.BRAND.toLowerCase(Locale.ROOT);
        Vibrator vib = vibrator(ctx);
        if (vib == null || !vib.hasVibrator()) {
            return Local.of("Вибромотор не обнаружен");
        }
        if (mfg.contains("vivo") || brand.contains("vivo") || brand.contains("iqoo")) {
            return hasPrimitives(vib) ? "Vivo / iQOO Linear HD" : "Vivo HD Amplitude";
        }
        if (mfg.contains("samsung") || brand.contains("samsung")) {
            return "Samsung OneUI Haptics";
        }
        if (hasPrimitives(vib)) {
            return "Android HD Primitives";
        }
        if (Build.VERSION.SDK_INT >= 26 && vib.hasAmplitudeControl()) {
            return "HD Amplitude Waveform";
        }
        return "Standard Vibrator";
    }

    public static boolean playExtended(View view, int effect) {
        if (view == null || !isExtended()) return false;
        return play(view.getContext(), effect);
    }

    public static boolean playExtended(Context context, int effect) {
        if (!isExtended()) return false;
        return play(context, effect);
    }

    public static boolean play(View view, int effect) {
        if (view == null) return false;
        return play(view.getContext(), effect);
    }

    private static long cooldownFor(int effect) {
        switch (effect) {
            case SLIDER_STEP:
            case TICK_SCROLL:
                return 12L;
            case BUTTON_PRESS:
            case TAP_LIGHT:
            case RELEASE_SNAP:
                return 22L;
            case FEED_SWIPE:
            case TAB_SWITCH:
            case SHEET_OPEN:
                return 45L;
            case HEART_LIKE:
            case SUCCESS:
            case ERROR:
            case LONG_PRESS:
                return 30L;
            default:
                return 16L;
        }
    }

    public static boolean play(Context context, int effect) {
        if (!isEnabled() || PowerSaver.isDisableHaptics()) return false;
        long now = SystemClock.uptimeMillis();
        if (now - lastPlayedAt < cooldownFor(effect)) return true;
        lastPlayedAt = now;

        Context ctx = context != null ? context : TikFlow.context();
        if (ctx == null) return false;

        if (playOplus(ctx, effect)) return true;

        Vibrator vib = vibrator(ctx);
        if (vib == null || !vib.hasVibrator()) return false;

        if (playVivo(vib, effect)) return true;
        if (playSamsung(vib, effect)) return true;
        if (playPrimitives(vib, effect)) return true;
        if (playAmplitudeWaveform(vib, effect)) return true;
        if (playPredefined(vib, effect)) return true;
        return playLegacy(vib, effect);
    }

    public static boolean fromAndroidConstant(View view, int feedbackConstant) {
        if (!isEnabled() || view == null) return false;
        int mapped;
        switch (feedbackConstant) {
            case HapticFeedbackConstants.LONG_PRESS:
                mapped = LONG_PRESS;
                break;
            case HapticFeedbackConstants.CLOCK_TICK:
                mapped = TICK_SCROLL;
                break;
            case HapticFeedbackConstants.VIRTUAL_KEY:
            case HapticFeedbackConstants.KEYBOARD_TAP:
            case HapticFeedbackConstants.CONTEXT_CLICK:
                mapped = TAP_CRISP;
                break;
            case 16: // CONFIRM (API 30)
                mapped = SUCCESS;
                break;
            case 17: // REJECT (API 30)
                mapped = ERROR;
                break;
            case 21: // TOGGLE_ON (API 34)
                mapped = SWITCH_ON;
                break;
            case 22: // TOGGLE_OFF (API 34)
                mapped = SWITCH_OFF;
                break;
            case 12: // GESTURE_START (API 30)
            case 13: // GESTURE_END (API 30)
            case 25: // SEGMENT_TICK (API 34)
            case 26: // SEGMENT_FREQUENT_TICK (API 34)
                mapped = TAP_LIGHT;
                break;
            default:
                mapped = TAP_LIGHT;
                break;
        }
        return play(view.getContext(), mapped);
    }

    public static boolean fromDuration(Vibrator vibrator, long ms) {
        if (!isEnabled() || vibrator == null || ms <= 0 || ms > 60L) return false;
        int mapped = ms <= 12L ? TAP_LIGHT : (ms <= 28L ? TAP_CRISP : LONG_PRESS);
        return play(TikFlow.context(), mapped);
    }

    // --------------------------------------------------------- Oplus / Oppo / OnePlus / Realme

    private static boolean ensureOplus(Context ctx) {
        if (oplusProbed) return oplusService != null;
        oplusProbed = true;
        try {
            Object svc = ctx.getApplicationContext().getSystemService("linearmotor");
            if (svc == null) svc = ctx.getSystemService("linearmotor");
            if (svc == null) return false;
            Class<?> lmCls = Class.forName("com.oplus.os.LinearmotorVibrator");
            if (!lmCls.isInstance(svc)) return false;
            Class<?> wfCls = Class.forName("com.oplus.os.WaveformEffect");
            Class<?> builderCls = Class.forName("com.oplus.os.WaveformEffect$Builder");
            oplusVibrateMethod = lmCls.getMethod("vibrate", wfCls);
            oplusBuilderCtor = builderCls.getConstructor();
            oplusEffectTypeMethod = builderCls.getMethod("setEffectType", int.class);
            oplusStrengthMethod = builderCls.getMethod("setEffectStrength", int.class);
            try {
                oplusStrengthEnabledMethod = builderCls.getMethod("setStrengthSettingEnabled", boolean.class);
            } catch (Throwable ignored) {
                oplusStrengthEnabledMethod = null;
            }
            oplusAsyncMethod = builderCls.getMethod("setAsynchronous", boolean.class);
            oplusBuildMethod = builderCls.getMethod("build");
            oplusService = svc;
            return true;
        } catch (Throwable ignored) {
            oplusService = null;
            return false;
        }
    }

    private static int scaleOplus(int baseStrength) {
        return Math.max(400, Math.min(2800, Math.round(baseStrength * intensityScale())));
    }

    private static boolean playOplus(Context ctx, int effect) {
        if (!ensureOplus(ctx)) return false;
        try {
            switch (effect) {
                case HEART_LIKE: {
                    boolean ok = triggerOplus(0, scaleOplus(1150));
                    final int s2 = scaleOplus(2350);
                    MAIN.postDelayed(() -> triggerOplus(1, s2), 38L);
                    return ok;
                }
                case SUCCESS: {
                    boolean ok = triggerOplus(0, scaleOplus(1200));
                    final int s2 = scaleOplus(2100);
                    MAIN.postDelayed(() -> triggerOplus(2, s2), 46L);
                    return ok;
                }
                case SWITCH_ON: {
                    boolean ok = triggerOplus(0, scaleOplus(950));
                    final int s2 = scaleOplus(1900);
                    MAIN.postDelayed(() -> triggerOplus(1, s2), 18L);
                    return ok;
                }
                case ERROR: {
                    boolean ok = triggerOplus(4, scaleOplus(2200));
                    final int s2 = scaleOplus(2200);
                    MAIN.postDelayed(() -> triggerOplus(4, s2), 44L);
                    return ok;
                }
                case SWITCH_OFF:
                    return triggerOplus(0, scaleOplus(1150));
                case LONG_PRESS:
                    return triggerOplus(3, scaleOplus(2400));
                case FEED_SWIPE:
                    return triggerOplus(2, scaleOplus(1350));
                case TAB_SWITCH:
                    return triggerOplus(1, scaleOplus(1500));
                case SHEET_OPEN:
                    return triggerOplus(2, scaleOplus(1650));
                case TAP_CRISP:
                    return triggerOplus(1, scaleOplus(1600));
                case BUTTON_PRESS:
                    return triggerOplus(0, scaleOplus(1250));
                case RELEASE_SNAP:
                    return triggerOplus(0, scaleOplus(850));
                case SLIDER_STEP:
                    return triggerOplus(0, scaleOplus(720));
                case TICK_SCROLL:
                case TAP_LIGHT:
                default:
                    return triggerOplus(0, scaleOplus(950));
            }
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean triggerOplus(int type, int strength) {
        try {
            Object builder = oplusBuilderCtor.newInstance();
            oplusEffectTypeMethod.invoke(builder, Integer.valueOf(type));
            if (oplusStrengthEnabledMethod != null) {
                oplusStrengthEnabledMethod.invoke(builder, Boolean.FALSE);
            }
            oplusStrengthMethod.invoke(builder, Integer.valueOf(strength));
            oplusAsyncMethod.invoke(builder, Boolean.TRUE);
            Object wf = oplusBuildMethod.invoke(builder);
            oplusVibrateMethod.invoke(oplusService, wf);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    static void playCustomTap(View view, float ratio) {
        if (PowerSaver.isDisableHaptics()) return;
        float clamped = Math.max(0f, Math.min(1f, ratio));
        Context ctx = view != null ? view.getContext() : TikFlow.context();
        if (ensureOplus(ctx)) {
            int type = clamped < 0.55f ? 0 : (clamped < 0.85f ? 1 : 3);
            int strength = Math.max(800, Math.min(2400, 1100 + Math.round(clamped * 1300f)));
            if (triggerOplus(type, strength)) return;
        }
        Vibrator vib = vibrator(ctx);
        if (vib != null && vib.hasVibrator()) {
            try {
                if (Build.VERSION.SDK_INT >= 26) {
                    int ms = 12 + Math.round(clamped * 14f);
                    int amp = vib.hasAmplitudeControl()
                            ? Math.min(255, 95 + Math.round(clamped * 160f))
                            : VibrationEffect.DEFAULT_AMPLITUDE;
                    vibrateEffect(vib, VibrationEffect.createOneShot(ms, amp));
                } else {
                    vib.vibrate(12L + Math.round(clamped * 14f));
                }
                return;
            } catch (Throwable ignored) {
            }
        }
        if (view != null) {
            try {
                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP,
                        HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
            } catch (Throwable ignored) {
            }
        }
    }

    static void playCustomExplosion(View view) {
        if (PowerSaver.isDisableHaptics()) return;
        Context ctx = view != null ? view.getContext() : TikFlow.context();
        Vibrator vib = vibrator(ctx);
        if (vib != null && vib.hasVibrator()) {
            try {
                if (Build.VERSION.SDK_INT >= 26) {
                    VibrationEffect ve = vib.hasAmplitudeControl()
                            ? VibrationEffect.createWaveform(
                                    new long[]{0, 44, 18, 34, 22, 22, 24, 14},
                                    new int[]{0, 255, 0, 240, 0, 185, 0, 110}, -1)
                            : VibrationEffect.createWaveform(new long[]{0, 48, 22, 34, 24, 20}, -1);
                    vibrateEffect(vib, ve);
                } else {
                    vib.vibrate(new long[]{0, 48, 22, 34, 24, 20}, -1);
                }
                return;
            } catch (Throwable ignored) {
            }
        }
        if (ensureOplus(ctx) && triggerOplus(4, 2400)) return;
        if (view != null) {
            try {
                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS,
                        HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
            } catch (Throwable ignored) {
            }
        }
    }

    // --------------------------------------------------------- Vivo / iQOO

    private static boolean isVivo() {
        String mfg = Build.MANUFACTURER == null ? "" : Build.MANUFACTURER.toLowerCase(Locale.ROOT);
        String brand = Build.BRAND == null ? "" : Build.BRAND.toLowerCase(Locale.ROOT);
        return mfg.contains("vivo") || brand.contains("vivo") || brand.contains("iqoo");
    }

    private static boolean playVivo(Vibrator vib, int effect) {
        if (!isVivo()) return false;
        try {
            if (!vivoProbed) {
                vivoProbed = true;
                try {
                    vivoVibrateIntMethod = vib.getClass().getMethod("vibrate", int.class);
                } catch (Throwable ignored) {
                    vivoVibrateIntMethod = null;
                }
            }
            if (vivoVibrateIntMethod == null) return false;
            int scene;
            switch (effect) {
                case HEART_LIKE: scene = 132; break;
                case SWITCH_ON: scene = 105; break;
                case SWITCH_OFF: scene = 106; break;
                case LONG_PRESS: scene = 112; break;
                case SUCCESS: scene = 115; break;
                case ERROR: scene = 116; break;
                case TAP_CRISP:
                case TAB_SWITCH: scene = 101; break;
                case FEED_SWIPE:
                case SHEET_OPEN: scene = 103; break;
                case SLIDER_STEP:
                case RELEASE_SNAP:
                case TICK_SCROLL:
                case TAP_LIGHT:
                case BUTTON_PRESS:
                default: scene = 100; break;
            }
            vivoVibrateIntMethod.invoke(vib, Integer.valueOf(scene));
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    // --------------------------------------------------------- Samsung OneUI

    private static boolean isSamsung() {
        String mfg = Build.MANUFACTURER == null ? "" : Build.MANUFACTURER.toLowerCase(Locale.ROOT);
        String brand = Build.BRAND == null ? "" : Build.BRAND.toLowerCase(Locale.ROOT);
        return mfg.contains("samsung") || brand.contains("samsung");
    }

    private static boolean playSamsung(Vibrator vib, int effect) {
        if (!isSamsung() || Build.VERSION.SDK_INT < 26) return false;
        try {
            if (!samsungProbed) {
                samsungProbed = true;
                try {
                    samsungIdxMethod = HapticFeedbackConstants.class.getMethod("semGetVibrationIndex", int.class);
                    Class<?> magClass = Class.forName("android.os.VibrationEffect$SemMagnitudeType");
                    samsungMagTouch = Enum.valueOf(magClass.asSubclass(Enum.class), "TYPE_TOUCH");
                    samsungCreateMethod = VibrationEffect.class.getMethod("semCreateWaveform", int.class, int.class, magClass);
                } catch (Throwable ignored) {
                    samsungIdxMethod = null;
                    samsungCreateMethod = null;
                }
            }
            if (samsungIdxMethod == null || samsungCreateMethod == null) return false;
            int semIndex;
            switch (effect) {
                case HEART_LIKE: semIndex = 101; break;
                case SWITCH_ON: semIndex = 108; break;
                case SWITCH_OFF: semIndex = 109; break;
                case LONG_PRESS: semIndex = 1; break;
                case SUCCESS: semIndex = 100; break;
                case ERROR: semIndex = 102; break;
                case TAP_CRISP:
                case TAB_SWITCH: semIndex = 0; break;
                case FEED_SWIPE:
                case SHEET_OPEN:
                case BUTTON_PRESS:
                case SLIDER_STEP:
                case RELEASE_SNAP:
                case TICK_SCROLL:
                case TAP_LIGHT:
                default: semIndex = 107; break;
            }
            Object mapped = samsungIdxMethod.invoke(null, Integer.valueOf(semIndex));
            if (!(mapped instanceof Integer)) return false;
            Object ve = samsungCreateMethod.invoke(null, mapped, Integer.valueOf(-1), samsungMagTouch);
            if (ve instanceof VibrationEffect) {
                vibrateEffect(vib, (VibrationEffect) ve);
                return true;
            }
            return false;
        } catch (Throwable ignored) {
            return false;
        }
    }

    // --------------------------------------------------------- Android 11+ Primitives

    private static boolean hasPrimitives(Vibrator vib) {
        if (vib == null || Build.VERSION.SDK_INT < 30) return false;
        if (primitivesProbed && primitiveSupport != null) {
            return primitiveSupport[0];
        }
        primitivesProbed = true;
        try {
            Method areSupported = Vibrator.class.getMethod("areAllPrimitivesSupported", int[].class);
            boolean click = Boolean.TRUE.equals(areSupported.invoke(vib, new int[]{PRIMITIVE_CLICK}));
            boolean thud = Boolean.TRUE.equals(areSupported.invoke(vib, new int[]{PRIMITIVE_THUD}));
            boolean rise = Boolean.TRUE.equals(areSupported.invoke(vib, new int[]{PRIMITIVE_QUICK_RISE}));
            boolean tick = Boolean.TRUE.equals(areSupported.invoke(vib, new int[]{PRIMITIVE_TICK}));
            boolean lowTick = Boolean.TRUE.equals(areSupported.invoke(vib, new int[]{PRIMITIVE_LOW_TICK}));
            boolean fall = Boolean.TRUE.equals(areSupported.invoke(vib, new int[]{PRIMITIVE_QUICK_FALL}));
            primStartComp = VibrationEffect.class.getMethod("startComposition");
            Class<?> compClass = primStartComp.getReturnType();
            primAdd = compClass.getMethod("addPrimitive", int.class, float.class, int.class);
            primCompose = compClass.getMethod("compose");
            primitiveSupport = new boolean[]{click || tick || lowTick, click, thud, rise, tick, lowTick, fall};
            return primitiveSupport[0];
        } catch (Throwable ignored) {
            primitiveSupport = new boolean[]{false, false, false, false, false, false, false};
            return false;
        }
    }

    private static boolean playPrimitives(Vibrator vib, int effect) {
        if (!hasPrimitives(vib) || primStartComp == null) return false;
        try {
            boolean[] sup = primitiveSupport;
            float scale = intensityScale();
            Object comp = primStartComp.invoke(null);

            switch (effect) {
                case HEART_LIKE:
                    if (sup[3] && sup[2]) {
                        primAdd.invoke(comp, PRIMITIVE_QUICK_RISE, clamp01(0.55f * scale), 0);
                        primAdd.invoke(comp, PRIMITIVE_THUD, clamp01(0.95f * scale), 42);
                    } else if (sup[1]) {
                        primAdd.invoke(comp, PRIMITIVE_CLICK, clamp01(0.50f * scale), 0);
                        primAdd.invoke(comp, PRIMITIVE_CLICK, clamp01(0.90f * scale), 42);
                    } else {
                        return false;
                    }
                    break;
                case SWITCH_ON:
                    if (sup[5] && sup[1]) {
                        primAdd.invoke(comp, PRIMITIVE_LOW_TICK, clamp01(0.45f * scale), 0);
                        primAdd.invoke(comp, PRIMITIVE_CLICK, clamp01(0.85f * scale), 16);
                    } else if (sup[1]) {
                        primAdd.invoke(comp, PRIMITIVE_CLICK, clamp01(0.80f * scale), 0);
                    } else {
                        return false;
                    }
                    break;
                case SWITCH_OFF:
                    if (sup[1] && sup[5]) {
                        primAdd.invoke(comp, PRIMITIVE_CLICK, clamp01(0.60f * scale), 0);
                        primAdd.invoke(comp, PRIMITIVE_LOW_TICK, clamp01(0.35f * scale), 14);
                    } else if (sup[5]) {
                        primAdd.invoke(comp, PRIMITIVE_LOW_TICK, clamp01(0.50f * scale), 0);
                    } else {
                        return false;
                    }
                    break;
                case SUCCESS:
                    if (sup[4] && sup[1]) {
                        primAdd.invoke(comp, PRIMITIVE_TICK, clamp01(0.60f * scale), 0);
                        primAdd.invoke(comp, PRIMITIVE_CLICK, clamp01(0.90f * scale), 48);
                    } else if (sup[1]) {
                        primAdd.invoke(comp, PRIMITIVE_CLICK, clamp01(0.65f * scale), 0);
                        primAdd.invoke(comp, PRIMITIVE_CLICK, clamp01(0.95f * scale), 48);
                    } else {
                        return false;
                    }
                    break;
                case ERROR:
                    if (sup[2]) {
                        primAdd.invoke(comp, PRIMITIVE_THUD, clamp01(0.75f * scale), 0);
                        primAdd.invoke(comp, PRIMITIVE_THUD, clamp01(0.75f * scale), 45);
                        primAdd.invoke(comp, sup[5] ? PRIMITIVE_LOW_TICK : PRIMITIVE_THUD, clamp01(0.55f * scale), 45);
                    } else if (sup[1]) {
                        primAdd.invoke(comp, PRIMITIVE_CLICK, clamp01(0.75f * scale), 0);
                        primAdd.invoke(comp, PRIMITIVE_CLICK, clamp01(0.75f * scale), 45);
                    } else {
                        return false;
                    }
                    break;
                case LONG_PRESS:
                    if (sup[2]) {
                        primAdd.invoke(comp, PRIMITIVE_THUD, clamp01(0.85f * scale), 0);
                    } else if (sup[1]) {
                        primAdd.invoke(comp, PRIMITIVE_CLICK, clamp01(0.85f * scale), 0);
                    } else {
                        return false;
                    }
                    break;
                case FEED_SWIPE:
                    if (sup[6]) {
                        primAdd.invoke(comp, PRIMITIVE_QUICK_FALL, clamp01(0.45f * scale), 0);
                    } else if (sup[5]) {
                        primAdd.invoke(comp, PRIMITIVE_LOW_TICK, clamp01(0.50f * scale), 0);
                    } else if (sup[1]) {
                        primAdd.invoke(comp, PRIMITIVE_CLICK, clamp01(0.45f * scale), 0);
                    } else {
                        return false;
                    }
                    break;
                case SHEET_OPEN:
                    if (sup[3]) {
                        primAdd.invoke(comp, PRIMITIVE_QUICK_RISE, clamp01(0.55f * scale), 0);
                    } else if (sup[2]) {
                        primAdd.invoke(comp, PRIMITIVE_THUD, clamp01(0.55f * scale), 0);
                    } else if (sup[1]) {
                        primAdd.invoke(comp, PRIMITIVE_CLICK, clamp01(0.55f * scale), 0);
                    } else {
                        return false;
                    }
                    break;
                case TAB_SWITCH:
                case TAP_CRISP:
                    if (sup[1]) {
                        primAdd.invoke(comp, PRIMITIVE_CLICK, clamp01(0.70f * scale), 0);
                    } else if (sup[4]) {
                        primAdd.invoke(comp, PRIMITIVE_TICK, clamp01(0.70f * scale), 0);
                    } else {
                        return false;
                    }
                    break;
                case BUTTON_PRESS:
                    if (sup[4]) {
                        primAdd.invoke(comp, PRIMITIVE_TICK, clamp01(0.55f * scale), 0);
                    } else if (sup[1]) {
                        primAdd.invoke(comp, PRIMITIVE_CLICK, clamp01(0.55f * scale), 0);
                    } else {
                        return false;
                    }
                    break;
                case SLIDER_STEP:
                case RELEASE_SNAP:
                case TICK_SCROLL:
                    if (sup[4]) {
                        primAdd.invoke(comp, PRIMITIVE_TICK, clamp01(0.35f * scale), 0);
                    } else if (sup[5]) {
                        primAdd.invoke(comp, PRIMITIVE_LOW_TICK, clamp01(0.35f * scale), 0);
                    } else {
                        return false;
                    }
                    break;
                case TAP_LIGHT:
                default:
                    if (sup[5]) {
                        primAdd.invoke(comp, PRIMITIVE_LOW_TICK, clamp01(0.45f * scale), 0);
                    } else if (sup[4]) {
                        primAdd.invoke(comp, PRIMITIVE_TICK, clamp01(0.45f * scale), 0);
                    } else if (sup[1]) {
                        primAdd.invoke(comp, PRIMITIVE_CLICK, clamp01(0.40f * scale), 0);
                    } else {
                        return false;
                    }
                    break;
            }
            VibrationEffect ve = (VibrationEffect) primCompose.invoke(comp);
            vibrateEffect(vib, ve);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    // --------------------------------------------------------- Amplitude Waveform (API 26+)

    private static boolean playAmplitudeWaveform(Vibrator vib, int effect) {
        if (Build.VERSION.SDK_INT < 26) return false;
        try {
            if (!vib.hasAmplitudeControl()) return false;
            long[] timings;
            int[] amps;
            switch (effect) {
                case HEART_LIKE:
                    timings = new long[]{8, 36, 14};
                    amps = new int[]{115, 0, 235};
                    break;
                case SWITCH_ON:
                    timings = new long[]{6, 14, 10};
                    amps = new int[]{90, 0, 195};
                    break;
                case SWITCH_OFF:
                    timings = new long[]{8, 12, 6};
                    amps = new int[]{145, 0, 75};
                    break;
                case SUCCESS:
                    timings = new long[]{8, 42, 12};
                    amps = new int[]{120, 0, 220};
                    break;
                case ERROR:
                    timings = new long[]{14, 40, 14, 40, 10};
                    amps = new int[]{185, 0, 185, 0, 130};
                    break;
                case LONG_PRESS:
                    timings = new long[]{16};
                    amps = new int[]{210};
                    break;
                case FEED_SWIPE:
                    timings = new long[]{10};
                    amps = new int[]{110};
                    break;
                case SHEET_OPEN:
                    timings = new long[]{12};
                    amps = new int[]{140};
                    break;
                case TAB_SWITCH:
                case TAP_CRISP:
                    timings = new long[]{10};
                    amps = new int[]{170};
                    break;
                case BUTTON_PRESS:
                    timings = new long[]{8};
                    amps = new int[]{120};
                    break;
                case SLIDER_STEP:
                    timings = new long[]{5};
                    amps = new int[]{75};
                    break;
                case RELEASE_SNAP:
                case TICK_SCROLL:
                    timings = new long[]{6};
                    amps = new int[]{85};
                    break;
                case TAP_LIGHT:
                default:
                    timings = new long[]{7};
                    amps = new int[]{95};
                    break;
            }
            float scale = intensityScale();
            int[] scaled = new int[amps.length];
            for (int i = 0; i < amps.length; i++) {
                scaled[i] = amps[i] == 0 ? 0 : Math.max(1, Math.min(255, Math.round(amps[i] * scale)));
            }
            vibrateEffect(vib, VibrationEffect.createWaveform(timings, scaled, -1));
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    // --------------------------------------------------------- Predefined / Legacy Fallbacks

    private static boolean playPredefined(Vibrator vib, int effect) {
        if (Build.VERSION.SDK_INT < 29) return false;
        try {
            int pre;
            switch (effect) {
                case HEART_LIKE:
                case LONG_PRESS:
                    pre = VibrationEffect.EFFECT_HEAVY_CLICK;
                    break;
                case SWITCH_ON:
                case TAP_CRISP:
                case TAB_SWITCH:
                case SHEET_OPEN:
                case SUCCESS:
                    pre = VibrationEffect.EFFECT_CLICK;
                    break;
                case ERROR:
                    pre = VibrationEffect.EFFECT_DOUBLE_CLICK;
                    break;
                case SWITCH_OFF:
                case FEED_SWIPE:
                case BUTTON_PRESS:
                case SLIDER_STEP:
                case RELEASE_SNAP:
                case TICK_SCROLL:
                case TAP_LIGHT:
                default:
                    pre = VibrationEffect.EFFECT_TICK;
                    break;
            }
            vibrateEffect(vib, VibrationEffect.createPredefined(pre));
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean playLegacy(Vibrator vib, int effect) {
        try {
            long ms;
            switch (effect) {
                case HEART_LIKE:
                case LONG_PRESS:
                    ms = 18L;
                    break;
                case SWITCH_ON:
                case TAP_CRISP:
                case TAB_SWITCH:
                case SUCCESS:
                case ERROR:
                    ms = 12L;
                    break;
                case SLIDER_STEP:
                case RELEASE_SNAP:
                    ms = 5L;
                    break;
                default:
                    ms = 7L;
                    break;
            }
            ms = Math.max(4L, Math.round(ms * intensityScale()));
            if (Build.VERSION.SDK_INT >= 26) {
                vibrateEffect(vib, VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE));
            } else {
                vib.vibrate(ms);
            }
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void vibrateEffect(Vibrator vib, VibrationEffect effect) {
        if (Build.VERSION.SDK_INT >= 33) {
            if (!vibAttrProbed) {
                vibAttrProbed = true;
                try {
                    Class<?> attrCls = Class.forName("android.os.VibrationAttributes");
                    vibAttrTouch = attrCls.getMethod("createForUsage", int.class).invoke(null, 18); // USAGE_TOUCH
                    vibVibrateWithAttr = Vibrator.class.getMethod("vibrate", VibrationEffect.class, attrCls);
                } catch (Throwable ignored) {
                    vibAttrTouch = null;
                    vibVibrateWithAttr = null;
                }
            }
            if (vibAttrTouch != null && vibVibrateWithAttr != null) {
                try {
                    vibVibrateWithAttr.invoke(vib, effect, vibAttrTouch);
                    return;
                } catch (Throwable ignored) {
                }
            }
        }
        if (Build.VERSION.SDK_INT >= 26) {
            if (audioAttrTouch == null) {
                audioAttrTouch = new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build();
            }
            vib.vibrate(effect, audioAttrTouch);
        }
    }

    private static Vibrator vibrator(Context ctx) {
        if (ctx == null) return null;
        try {
            return (Vibrator) ctx.getSystemService(Context.VIBRATOR_SERVICE);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static float clamp01(float v) {
        if (v < 0.15f) return 0.15f;
        if (v > 1.0f) return 1.0f;
        return v;
    }
}
