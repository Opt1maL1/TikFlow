package dev.tikflow;

import android.content.Context;
import android.content.SharedPreferences;
import android.hardware.Sensor;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.Handler;
import android.os.PowerManager;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.View;

/**
 * Real power-saving and lightweight-operation controls for TikFlow,
 * targeting the heaviest native, ML, GPU, network, sensor, and wake subsystems.
 */
public final class PowerSaver {

    public static final String EXTRA_OPEN = "tikflow_open_power";

    public static final String KEY_DISABLE_ML = "power_disable_ml";
    public static final String KEY_DISABLE_SR = "power_disable_sr";
    public static final String KEY_FORCE_HW_DECODE = "power_force_hw_decode";
    public static final String KEY_DISABLE_SW_CODEC = "power_disable_sw_codec";
    public static final String KEY_GPU_RENDER_OPT = "power_gpu_render_opt";
    public static final String KEY_CPU_CODEC_REUSE = "power_cpu_codec_reuse";
    public static final String KEY_DISABLE_PRERENDER = "power_disable_prerender";
    public static final String KEY_NETWORK_OPT = "power_network_opt";
    public static final String KEY_DISABLE_P2P = "power_disable_p2p";
    public static final String KEY_DISABLE_PRELOAD = "power_disable_preload";
    public static final String KEY_DATA_SAVER = "power_data_saver";
    public static final String KEY_DISABLE_TELEMETRY = "power_disable_telemetry";
    public static final String KEY_DISABLE_SENSORS = "power_disable_sensors";
    public static final String KEY_DISABLE_WAKELOCKS = "power_disable_wakelocks";
    public static final String KEY_DISABLE_HAPTICS = "power_disable_haptics";
    public static final String KEY_DISABLE_ANIMATIONS = "power_disable_animations";

    private static volatile Boolean disableMl;
    private static volatile Boolean disableSr;
    private static volatile Boolean forceHwDecode;
    private static volatile Boolean disableSwCodec;
    private static volatile Boolean gpuRenderOpt;
    private static volatile Boolean cpuCodecReuse;
    private static volatile Boolean disablePrerender;
    private static volatile Boolean networkOpt;
    private static volatile Boolean disableP2p;
    private static volatile Boolean disablePreload;
    private static volatile Boolean dataSaver;
    private static volatile Boolean disableTelemetry;
    private static volatile Boolean disableSensors;
    private static volatile Boolean disableWakeLocks;
    private static volatile Boolean disableHaptics;
    private static volatile Boolean disableAnimations;

    private PowerSaver() {}

    static void reloadSettings() {
        disableMl = null;
        disableSr = null;
        forceHwDecode = null;
        disableSwCodec = null;
        gpuRenderOpt = null;
        cpuCodecReuse = null;
        disablePrerender = null;
        networkOpt = null;
        disableP2p = null;
        disablePreload = null;
        dataSaver = null;
        disableTelemetry = null;
        disableSensors = null;
        disableWakeLocks = null;
        disableHaptics = null;
        disableAnimations = null;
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

    private static boolean readFlag(String key) {
        SharedPreferences prefs = prefs();
        return prefs != null && prefs.getBoolean(key, false);
    }

    private static void writeFlag(String key, boolean enabled) {
        SharedPreferences prefs = prefs();
        if (prefs != null) prefs.edit().putBoolean(key, enabled).apply();
    }

    public static boolean isDisableMl() {
        Boolean cached = disableMl;
        if (cached != null) return cached.booleanValue();
        boolean value = readFlag(KEY_DISABLE_ML);
        if (prefs() != null) disableMl = Boolean.valueOf(value);
        return value;
    }

    public static void setDisableMl(boolean enabled) {
        disableMl = Boolean.valueOf(enabled);
        writeFlag(KEY_DISABLE_ML, enabled);
        Flags.resetCache();
    }

    public static boolean isDisableSr() {
        Boolean cached = disableSr;
        if (cached != null) return cached.booleanValue();
        boolean value = readFlag(KEY_DISABLE_SR);
        if (prefs() != null) disableSr = Boolean.valueOf(value);
        return value;
    }

    public static void setDisableSr(boolean enabled) {
        disableSr = Boolean.valueOf(enabled);
        writeFlag(KEY_DISABLE_SR, enabled);
        Flags.resetCache();
    }

    public static boolean isForceHwDecode() {
        Boolean cached = forceHwDecode;
        if (cached != null) return cached.booleanValue();
        boolean value = readFlag(KEY_FORCE_HW_DECODE);
        if (prefs() != null) forceHwDecode = Boolean.valueOf(value);
        return value;
    }

    public static void setForceHwDecode(boolean enabled) {
        forceHwDecode = Boolean.valueOf(enabled);
        writeFlag(KEY_FORCE_HW_DECODE, enabled);
        Flags.resetCache();
    }

    public static boolean isDisableSwCodec() {
        Boolean cached = disableSwCodec;
        if (cached != null) return cached.booleanValue();
        boolean value = readFlag(KEY_DISABLE_SW_CODEC);
        if (prefs() != null) disableSwCodec = Boolean.valueOf(value);
        return value;
    }

    public static void setDisableSwCodec(boolean enabled) {
        disableSwCodec = Boolean.valueOf(enabled);
        writeFlag(KEY_DISABLE_SW_CODEC, enabled);
        Flags.resetCache();
    }

    public static boolean isGpuRenderOpt() {
        Boolean cached = gpuRenderOpt;
        if (cached != null) return cached.booleanValue();
        boolean value = readFlag(KEY_GPU_RENDER_OPT);
        if (prefs() != null) gpuRenderOpt = Boolean.valueOf(value);
        return value;
    }

    public static void setGpuRenderOpt(boolean enabled) {
        gpuRenderOpt = Boolean.valueOf(enabled);
        writeFlag(KEY_GPU_RENDER_OPT, enabled);
        Flags.resetCache();
    }

    public static boolean isCpuCodecReuse() {
        Boolean cached = cpuCodecReuse;
        if (cached != null) return cached.booleanValue();
        boolean value = readFlag(KEY_CPU_CODEC_REUSE);
        if (prefs() != null) cpuCodecReuse = Boolean.valueOf(value);
        return value;
    }

    public static void setCpuCodecReuse(boolean enabled) {
        cpuCodecReuse = Boolean.valueOf(enabled);
        writeFlag(KEY_CPU_CODEC_REUSE, enabled);
        Flags.resetCache();
    }

    public static boolean isNetworkOpt() {
        Boolean cached = networkOpt;
        if (cached != null) return cached.booleanValue();
        boolean value = readFlag(KEY_NETWORK_OPT);
        if (prefs() != null) networkOpt = Boolean.valueOf(value);
        return value;
    }

    public static void setNetworkOpt(boolean enabled) {
        networkOpt = Boolean.valueOf(enabled);
        writeFlag(KEY_NETWORK_OPT, enabled);
        Flags.resetCache();
    }

    public static boolean isDisablePrerender() {
        Boolean cached = disablePrerender;
        if (cached != null) return cached.booleanValue();
        boolean value = readFlag(KEY_DISABLE_PRERENDER);
        if (prefs() != null) disablePrerender = Boolean.valueOf(value);
        return value;
    }

    public static void setDisablePrerender(boolean enabled) {
        disablePrerender = Boolean.valueOf(enabled);
        writeFlag(KEY_DISABLE_PRERENDER, enabled);
        Flags.resetCache();
    }

    public static boolean isDisableP2p() {
        Boolean cached = disableP2p;
        if (cached != null) return cached.booleanValue();
        boolean value = readFlag(KEY_DISABLE_P2P);
        if (prefs() != null) disableP2p = Boolean.valueOf(value);
        return value;
    }

    public static void setDisableP2p(boolean enabled) {
        disableP2p = Boolean.valueOf(enabled);
        writeFlag(KEY_DISABLE_P2P, enabled);
        Flags.resetCache();
    }

    public static boolean isDisablePreload() {
        Boolean cached = disablePreload;
        if (cached != null) return cached.booleanValue();
        boolean value = readFlag(KEY_DISABLE_PRELOAD);
        if (prefs() != null) disablePreload = Boolean.valueOf(value);
        return value;
    }

    public static void setDisablePreload(boolean enabled) {
        disablePreload = Boolean.valueOf(enabled);
        writeFlag(KEY_DISABLE_PRELOAD, enabled);
        Flags.resetCache();
    }

    public static boolean isDataSaver() {
        Boolean cached = dataSaver;
        if (cached != null) return cached.booleanValue();
        boolean value = readFlag(KEY_DATA_SAVER);
        if (prefs() != null) dataSaver = Boolean.valueOf(value);
        return value;
    }

    public static void setDataSaver(boolean enabled) {
        dataSaver = Boolean.valueOf(enabled);
        writeFlag(KEY_DATA_SAVER, enabled);
        Flags.resetCache();
    }

    public static boolean isDisableTelemetry() {
        Boolean cached = disableTelemetry;
        if (cached != null) return cached.booleanValue();
        boolean value = readFlag(KEY_DISABLE_TELEMETRY);
        if (prefs() != null) disableTelemetry = Boolean.valueOf(value);
        return value;
    }

    public static void setDisableTelemetry(boolean enabled) {
        disableTelemetry = Boolean.valueOf(enabled);
        writeFlag(KEY_DISABLE_TELEMETRY, enabled);
        Flags.resetCache();
    }

    public static boolean isDisableSensors() {
        Boolean cached = disableSensors;
        if (cached != null) return cached.booleanValue();
        boolean value = readFlag(KEY_DISABLE_SENSORS);
        if (prefs() != null) disableSensors = Boolean.valueOf(value);
        return value;
    }

    public static void setDisableSensors(boolean enabled) {
        disableSensors = Boolean.valueOf(enabled);
        writeFlag(KEY_DISABLE_SENSORS, enabled);
    }

    public static boolean isDisableWakeLocks() {
        Boolean cached = disableWakeLocks;
        if (cached != null) return cached.booleanValue();
        boolean value = readFlag(KEY_DISABLE_WAKELOCKS);
        if (prefs() != null) disableWakeLocks = Boolean.valueOf(value);
        return value;
    }

    public static void setDisableWakeLocks(boolean enabled) {
        disableWakeLocks = Boolean.valueOf(enabled);
        writeFlag(KEY_DISABLE_WAKELOCKS, enabled);
    }

    public static boolean isDisableHaptics() {
        Boolean cached = disableHaptics;
        if (cached != null) return cached.booleanValue();
        boolean value = readFlag(KEY_DISABLE_HAPTICS);
        if (prefs() != null) disableHaptics = Boolean.valueOf(value);
        return value;
    }

    public static void setDisableHaptics(boolean enabled) {
        setDisableHapticsInternal(enabled);
        HapticEngine.onPowerSaverHapticsChanged(enabled);
    }

    static void setDisableHapticsInternal(boolean enabled) {
        disableHaptics = Boolean.valueOf(enabled);
        writeFlag(KEY_DISABLE_HAPTICS, enabled);
    }

    public static boolean isDisableAnimations() {
        Boolean cached = disableAnimations;
        if (cached != null) return cached.booleanValue();
        boolean value = readFlag(KEY_DISABLE_ANIMATIONS);
        if (prefs() != null) disableAnimations = Boolean.valueOf(value);
        return value;
    }

    public static void setDisableAnimations(boolean enabled) {
        disableAnimations = Boolean.valueOf(enabled);
        writeFlag(KEY_DISABLE_ANIMATIONS, enabled);
        if (enabled) MotionBlur.set(false);
    }

    public static boolean isMaxPowerSaving() {
        return isDisableMl()
                && isDisableSr()
                && isForceHwDecode()
                && isDisableSwCodec()
                && isGpuRenderOpt()
                && isCpuCodecReuse()
                && isDisablePrerender()
                && isNetworkOpt()
                && isDisableP2p()
                && isDisablePreload()
                && isDataSaver()
                && isDisableTelemetry()
                && isDisableSensors()
                && isDisableWakeLocks()
                && isDisableHaptics()
                && isDisableAnimations()
                && Feed.hides(Feed.KEY_LIVE);
    }

    public static boolean isAnyActive() {
        return isDisableMl()
                || isDisableSr()
                || isForceHwDecode()
                || isDisableSwCodec()
                || isGpuRenderOpt()
                || isCpuCodecReuse()
                || isDisablePrerender()
                || isNetworkOpt()
                || isDisableP2p()
                || isDisablePreload()
                || isDataSaver()
                || isDisableTelemetry()
                || isDisableSensors()
                || isDisableWakeLocks()
                || isDisableHaptics()
                || isDisableAnimations();
    }

    public static void applyMaxPowerSaving(boolean enable) {
        setDisableMl(enable);
        setDisableSr(enable);
        setForceHwDecode(enable);
        setDisableSwCodec(enable);
        setGpuRenderOpt(enable);
        setCpuCodecReuse(enable);
        setDisablePrerender(enable);
        setNetworkOpt(enable);
        setDisableP2p(enable);
        setDisablePreload(enable);
        setDataSaver(enable);
        setDisableTelemetry(enable);
        setDisableSensors(enable);
        setDisableWakeLocks(enable);
        setDisableHaptics(enable);
        setDisableAnimations(enable);
        if (enable) MotionBlur.set(false);
        Feed.setHides(Feed.KEY_LIVE, enable);
    }

    public static boolean forceFileIoOpt() {
        return isCpuCodecReuse();
    }

    public static boolean blockPrefetch() {
        return isDisablePreload();
    }

    public static boolean blockPerfEvents() {
        return isDisableTelemetry();
    }

    public static boolean performHapticFeedback(View view, int feedbackConstant) {
        if (view == null || isDisableHaptics()) return false;
        if (HapticEngine.isEnabled() && HapticEngine.fromAndroidConstant(view, feedbackConstant)) {
            return true;
        }
        return view.performHapticFeedback(feedbackConstant);
    }

    public static boolean performHapticFeedback(View view, int feedbackConstant, int flags) {
        if (view == null || isDisableHaptics()) return false;
        if (HapticEngine.isEnabled() && HapticEngine.fromAndroidConstant(view, feedbackConstant)) {
            return true;
        }
        return view.performHapticFeedback(feedbackConstant, flags);
    }

    public static void vibrate(Vibrator vibrator, long milliseconds) {
        if (vibrator == null || isDisableHaptics()) return;
        if (HapticEngine.isEnabled() && milliseconds > 0 && milliseconds <= 60L
                && HapticEngine.fromDuration(vibrator, milliseconds)) {
            return;
        }
        vibrator.vibrate(milliseconds);
    }

    public static void vibrate(Vibrator vibrator, VibrationEffect effect) {
        if (vibrator == null || isDisableHaptics()) return;
        if (Build.VERSION.SDK_INT >= 26) {
            vibrator.vibrate(effect);
        }
    }

    public static boolean registerListener(SensorManager sm, SensorEventListener listener,
                                           Sensor sensor, int samplingPeriodUs) {
        if (sm == null || isDisableSensors()) return false;
        return sm.registerListener(listener, sensor, samplingPeriodUs);
    }

    public static boolean registerListener(SensorManager sm, SensorEventListener listener,
                                           Sensor sensor, int samplingPeriodUs, int maxReportLatencyUs) {
        if (sm == null || isDisableSensors()) return false;
        return sm.registerListener(listener, sensor, samplingPeriodUs, maxReportLatencyUs);
    }

    public static boolean registerListener(SensorManager sm, SensorEventListener listener,
                                           Sensor sensor, int samplingPeriodUs, Handler handler) {
        if (sm == null || isDisableSensors()) return false;
        return sm.registerListener(listener, sensor, samplingPeriodUs, handler);
    }

    public static boolean registerListener(SensorManager sm, SensorEventListener listener,
                                           Sensor sensor, int samplingPeriodUs,
                                           int maxReportLatencyUs, Handler handler) {
        if (sm == null || isDisableSensors()) return false;
        return sm.registerListener(listener, sensor, samplingPeriodUs, maxReportLatencyUs, handler);
    }

    public static void acquireWakeLock(PowerManager.WakeLock wakeLock) {
        if (wakeLock == null || isDisableWakeLocks()) return;
        wakeLock.acquire();
    }

    public static void acquireWakeLock(PowerManager.WakeLock wakeLock, long timeout) {
        if (wakeLock == null || isDisableWakeLocks()) return;
        wakeLock.acquire(timeout);
    }
}
