package dev.tikflow;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.net.TrafficStats;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.os.SystemClock;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Foreground-only battery, SoT, traffic, and hourly/weekly usage telemetry for TikFlow.
 * Automatically rolls over daily counters at local midnight (00:00) like Android Battery Settings.
 */
public final class PowerStats {

    public static final String EXTRA_OPEN = "tikflow_open_energy_stats";
    private static final String PREFS = "tikflow_power_stats";
    private static final long SAMPLE_MS = 10_000L;
    private static final long MAX_DT_MS = 30_000L;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Object LOCK = new Object();

    private static boolean loaded;
    private static int startedCount;
    private static long lastSampleElapsed;

    private static String activeDay = "";
    private static long fgMs;
    private static long dischargingFgMs;
    private static double mah;
    private static double mwh;
    private static double capacityMah = 5000.0;

    private static long rxBytes;
    private static long lastRxBytes = -1L;
    private static int watchedVideos;
    private static final Set<String> seenAids = new LinkedHashSet<>();

    private static boolean isCharging;
    private static double liveCurrentMa;
    private static long lastChargeCounterUah;
    private static final Map<String, Float> pendingMahBuckets = new HashMap<>();
    private static final Map<String, Long> pendingSotBuckets = new HashMap<>();

    private static final Runnable TICK = new Runnable() {
        @Override
        public void run() {
            synchronized (LOCK) {
                if (startedCount <= 0) return;
                sampleLocked(true);
            }
        }
    };

    private PowerStats() {}

    public static final class Snapshot {
        public final long fgMs;
        public final long dischargingFgMs;
        public final double mah;
        public final double equivPct;
        public final double capacityMah;
        public final double avgMa;
        public final double avgWatts;
        public final double pctPerHour;
        public final long rxBytes;
        public final int watchedVideos;
        public final double mbPerVideo;
        public final float[] hourlyMah;
        public final long[] hourlySotMs;
        public final float[] weeklyMah;
        public final long[] weeklySotMs;
        public final String[] weeklyLabels;
        public final String[] weeklyFullLabels;
        public final boolean isCharging;
        public final double liveCurrentMa;

        Snapshot(long fgMs, long dischargingFgMs, double mah, double equivPct,
                 double capacityMah, double avgMa, double avgWatts, double pctPerHour,
                 long rxBytes, int watchedVideos, double mbPerVideo,
                 float[] hourlyMah, long[] hourlySotMs,
                 float[] weeklyMah, long[] weeklySotMs,
                 String[] weeklyLabels, String[] weeklyFullLabels,
                 boolean isCharging, double liveCurrentMa) {
            this.fgMs = fgMs;
            this.dischargingFgMs = dischargingFgMs;
            this.mah = mah;
            this.equivPct = equivPct;
            this.capacityMah = capacityMah;
            this.avgMa = avgMa;
            this.avgWatts = avgWatts;
            this.pctPerHour = pctPerHour;
            this.rxBytes = rxBytes;
            this.watchedVideos = watchedVideos;
            this.mbPerVideo = mbPerVideo;
            this.hourlyMah = hourlyMah;
            this.hourlySotMs = hourlySotMs;
            this.weeklyMah = weeklyMah;
            this.weeklySotMs = weeklySotMs;
            this.weeklyLabels = weeklyLabels;
            this.weeklyFullLabels = weeklyFullLabels;
            this.isCharging = isCharging;
            this.liveCurrentMa = liveCurrentMa;
        }
    }

    static void onActivityStarted(Activity activity) {
        if (activity == null) return;
        synchronized (LOCK) {
            ensureLoadedLocked();
            long now = SystemClock.elapsedRealtime();
            if (startedCount == 0) {
                lastSampleElapsed = now;
                sampleLocked(true);
            }
            startedCount++;
        }
    }

    static void onActivityResumed(Activity activity) {
        if (activity == null) return;
        synchronized (LOCK) {
            if (startedCount == 0) {
                onActivityStarted(activity);
            }
        }
    }

    static void onActivityStopped(Activity activity) {
        synchronized (LOCK) {
            ensureLoadedLocked();
            if (startedCount > 0) startedCount--;
            if (startedCount == 0) {
                sampleLocked(false);
                MAIN.removeCallbacks(TICK);
                persistLocked();
            }
        }
    }

    static void onVideoPlayed(String aid) {
        if (aid == null || aid.isEmpty()) return;
        synchronized (LOCK) {
            ensureLoadedLocked();
            rolloverIfNewDayLocked(prefs());
            if (seenAids.add(aid)) {
                watchedVideos++;
                if (seenAids.size() > 500) {
                    String first = seenAids.iterator().next();
                    seenAids.remove(first);
                }
            }
        }
    }

    public static Snapshot snapshot() {
        synchronized (LOCK) {
            ensureLoadedLocked();
            if (startedCount > 0) {
                sampleLocked(false);
            } else {
                rolloverIfNewDayLocked(prefs());
            }
            return buildSnapshotLocked();
        }
    }

    public static void resetSession() {
        synchronized (LOCK) {
            ensureLoadedLocked();
            Calendar cal = Calendar.getInstance();
            String today = formatDay(cal);
            activeDay = today;
            fgMs = 0L;
            dischargingFgMs = 0L;
            mah = 0.0;
            mwh = 0.0;
            rxBytes = 0L;
            long currentRx = TrafficStats.getUidRxBytes(Process.myUid());
            lastRxBytes = currentRx >= 0L ? currentRx : -1L;
            watchedVideos = 0;
            seenAids.clear();
            pendingMahBuckets.clear();
            pendingSotBuckets.clear();

            SharedPreferences sp = prefs();
            if (sp != null) {
                SharedPreferences.Editor ed = sp.edit();
                for (int h = 0; h < 24; h++) {
                    ed.remove("h_" + today + "_" + h);
                    ed.remove("h_" + today + "_" + h + "_sot");
                }
                ed.remove("d_" + today + "_mah");
                ed.remove("d_" + today + "_sot");
                ed.apply();
            }

            lastSampleElapsed = SystemClock.elapsedRealtime();
            sampleLocked(startedCount > 0);
            persistLocked();
        }
    }

    private static SharedPreferences prefs() {
        Context context = TikFlow.context();
        if (context == null) return null;
        try {
            return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String formatDay(Calendar cal) {
        return new SimpleDateFormat("yyyyMMdd", Locale.US).format(cal.getTime());
    }

    private static void rolloverIfNewDayLocked(SharedPreferences sp) {
        String today = formatDay(Calendar.getInstance());
        if (activeDay == null || activeDay.isEmpty()) {
            activeDay = today;
            return;
        }
        if (today.equals(activeDay)) return;

        // Flush pending buckets to the previous day before resetting daily totals.
        persistLocked();
        fgMs = 0L;
        dischargingFgMs = 0L;
        mah = 0.0;
        mwh = 0.0;
        rxBytes = 0L;
        watchedVideos = 0;
        seenAids.clear();
        activeDay = today;
        if (sp != null) {
            persistLocked();
        }
    }

    private static void sampleLocked(boolean scheduleNext) {
        rolloverIfNewDayLocked(prefs());

        long now = SystemClock.elapsedRealtime();
        long dtMs = lastSampleElapsed > 0L ? Math.max(0L, Math.min(MAX_DT_MS, now - lastSampleElapsed)) : 0L;
        lastSampleElapsed = now;
        fgMs += dtMs;
        if (dtMs > 0L) {
            recordSotLocked(dtMs);
        }

        Context context = TikFlow.context();
        if (context != null) {
            try {
                Intent bat = context.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
                int plugged = 0;
                int status = BatteryManager.BATTERY_STATUS_UNKNOWN;
                int level = -1;
                int scale = 100;
                int voltageMv = 3850;
                if (bat != null) {
                    plugged = bat.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
                    status = bat.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN);
                    level = bat.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                    scale = Math.max(1, bat.getIntExtra(BatteryManager.EXTRA_SCALE, 100));
                    voltageMv = bat.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 3850);
                }

                BatteryManager bm = (BatteryManager) context.getSystemService(Context.BATTERY_SERVICE);
                if (bm != null) {
                    int chargeCounter = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER);
                    if (chargeCounter > 0 && level > 0 && scale > 0) {
                        double estCap = (chargeCounter / 1000.0) / ((double) level / scale);
                        if (estCap >= 2000.0 && estCap <= 10000.0) {
                            capacityMah = estCap;
                        }
                    }

                    int rawCurrent = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
                    if (rawCurrent == 0 || rawCurrent == Integer.MIN_VALUE) {
                        rawCurrent = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE);
                    }
                    double ma = 0.0;
                    if (rawCurrent != Integer.MIN_VALUE) {
                        long absRaw = Math.abs((long) rawCurrent);
                        ma = absRaw > 10_000L ? absRaw / 1000.0 : (double) absRaw;
                    }
                    liveCurrentMa = ma;
                    boolean charging = plugged != 0
                            || status == BatteryManager.BATTERY_STATUS_CHARGING
                            || status == BatteryManager.BATTERY_STATUS_FULL;
                    isCharging = charging;
                    if (!charging && dtMs > 0L) {
                        double volts = voltageMv > 2000 ? voltageMv / 1000.0 : 3.85;
                        double stepMah = 0.0;
                        double stepMwh = 0.0;
                        if (ma > 0.0 && ma <= 15_000.0) {
                            double dtHours = dtMs / 3_600_000.0;
                            stepMah = ma * dtHours;
                            stepMwh = (ma * volts) * dtHours;
                        } else if (chargeCounter > 0 && lastChargeCounterUah > chargeCounter) {
                            stepMah = (lastChargeCounterUah - chargeCounter) / 1000.0;
                            stepMwh = stepMah * volts;
                        }
                        if (stepMah > 0.0) {
                            dischargingFgMs += dtMs;
                            mah += stepMah;
                            mwh += stepMwh;
                            recordMahLocked(stepMah);
                        }
                    }
                    if (chargeCounter > 0) {
                        lastChargeCounterUah = chargeCounter;
                    }
                }
            } catch (Throwable ignored) {}

            try {
                long nowRx = TrafficStats.getUidRxBytes(Process.myUid());
                if (nowRx >= 0L) {
                    if (lastRxBytes >= 0L && nowRx >= lastRxBytes) {
                        rxBytes += (nowRx - lastRxBytes);
                    }
                    lastRxBytes = nowRx;
                }
            } catch (Throwable ignored) {}
        }

        if (scheduleNext) {
            MAIN.removeCallbacks(TICK);
            MAIN.postDelayed(TICK, SAMPLE_MS);
        }
    }

    private static void recordSotLocked(long dtMs) {
        try {
            Calendar cal = Calendar.getInstance();
            String dayKey = formatDay(cal);
            int hour = cal.get(Calendar.HOUR_OF_DAY);
            String hSotKey = "h_" + dayKey + "_" + hour + "_sot";
            String dSotKey = "d_" + dayKey + "_sot";
            Long prevHSot = pendingSotBuckets.get(hSotKey);
            pendingSotBuckets.put(hSotKey, (prevHSot != null ? prevHSot : 0L) + dtMs);
            Long prevDSot = pendingSotBuckets.get(dSotKey);
            pendingSotBuckets.put(dSotKey, (prevDSot != null ? prevDSot : 0L) + dtMs);
        } catch (Throwable ignored) {}
    }

    private static void recordMahLocked(double stepMah) {
        try {
            Calendar cal = Calendar.getInstance();
            String dayKey = formatDay(cal);
            int hour = cal.get(Calendar.HOUR_OF_DAY);
            String hKey = "h_" + dayKey + "_" + hour;
            String dMahKey = "d_" + dayKey + "_mah";
            Float prevH = pendingMahBuckets.get(hKey);
            pendingMahBuckets.put(hKey, (prevH != null ? prevH : 0f) + (float) stepMah);
            Float prevD = pendingMahBuckets.get(dMahKey);
            pendingMahBuckets.put(dMahKey, (prevD != null ? prevD : 0f) + (float) stepMah);
        } catch (Throwable ignored) {}
    }

    private static Snapshot buildSnapshotLocked() {
        double equivPct = capacityMah > 0.0 ? (mah / capacityMah) * 100.0 : 0.0;
        double disHours = dischargingFgMs / 3_600_000.0;
        double avgMa = disHours > 0.0001 ? mah / disHours : 0.0;
        double avgWatts = disHours > 0.0001 ? (mwh / 1000.0) / disHours : 0.0;
        double pctPerHour = disHours > 0.0001 ? equivPct / disHours : 0.0;
        double mbPerVideo = watchedVideos > 0 ? (rxBytes / (1024.0 * 1024.0)) / watchedVideos : 0.0;

        float[] hourlyMah = new float[24];
        long[] hourlySotMs = new long[24];
        float[] weeklyMah = new float[7];
        long[] weeklySotMs = new long[7];
        String[] weeklyLabels = new String[7];
        String[] weeklyFullLabels = new String[7];

        SharedPreferences sp = prefs();
        Calendar nowCal = Calendar.getInstance();
        String today = formatDay(nowCal);

        for (int h = 0; h < 24; h++) {
            String hKey = "h_" + today + "_" + h;
            String hSotKey = hKey + "_sot";
            Float pendM = pendingMahBuckets.get(hKey);
            Long pendS = pendingSotBuckets.get(hSotKey);
            hourlyMah[h] = (sp != null ? sp.getFloat(hKey, 0f) : 0f) + (pendM != null ? pendM : 0f);
            hourlySotMs[h] = (sp != null ? sp.getLong(hSotKey, 0L) : 0L) + (pendS != null ? pendS : 0L);
        }

        for (int i = 6; i >= 0; i--) {
            Calendar day = Calendar.getInstance();
            day.add(Calendar.DAY_OF_YEAR, -i);
            String key = formatDay(day);
            int idx = 6 - i;
            String dKey = "d_" + key + "_mah";
            String dSotKey = "d_" + key + "_sot";
            Float pendM = pendingMahBuckets.get(dKey);
            Long pendS = pendingSotBuckets.get(dSotKey);
            weeklyMah[idx] = (sp != null ? sp.getFloat(dKey, 0f) : 0f) + (pendM != null ? pendM : 0f);
            weeklySotMs[idx] = (sp != null ? sp.getLong(dSotKey, 0L) : 0L) + (pendS != null ? pendS : 0L);
            weeklyLabels[idx] = dayShortRu(day.get(Calendar.DAY_OF_WEEK));
            weeklyFullLabels[idx] = dayFullLabel(i, day);
        }

        return new Snapshot(
                fgMs, dischargingFgMs, mah, equivPct, capacityMah,
                avgMa, avgWatts, pctPerHour,
                rxBytes, watchedVideos, mbPerVideo,
                hourlyMah, hourlySotMs,
                weeklyMah, weeklySotMs,
                weeklyLabels, weeklyFullLabels,
                isCharging, liveCurrentMa
        );
    }

    private static String dayShortRu(int dow) {
        switch (dow) {
            case Calendar.MONDAY: return "Пн";
            case Calendar.TUESDAY: return "Вт";
            case Calendar.WEDNESDAY: return "Ср";
            case Calendar.THURSDAY: return "Чт";
            case Calendar.FRIDAY: return "Пт";
            case Calendar.SATURDAY: return "Сб";
            default: return "Вс";
        }
    }

    private static String dayFullLabel(int daysAgo, Calendar day) {
        if (daysAgo == 0) return Local.of("Сегодня");
        if (daysAgo == 1) return Local.of("Вчера");
        String[] months = {"янв", "фев", "мар", "апр", "май", "июн", "июл", "авг", "сен", "окт", "ноя", "дек"};
        int m = Math.max(0, Math.min(11, day.get(Calendar.MONTH)));
        return dayShortRu(day.get(Calendar.DAY_OF_WEEK)) + ", " + day.get(Calendar.DAY_OF_MONTH) + " " + months[m];
    }

    public static String toJson(Snapshot s) {
        StringBuilder sb = new StringBuilder();
        sb.append("{");
        sb.append("\"day\":\"").append(activeDay).append("\"");
        sb.append(",\"sot_sec\":").append(s.fgMs / 1000L);
        sb.append(",\"mah\":").append(String.format(Locale.US, "%.2f", s.mah));
        sb.append(",\"equiv_pct\":").append(String.format(Locale.US, "%.2f", s.equivPct));
        sb.append(",\"capacity_mah\":").append(Math.round(s.capacityMah));
        sb.append(",\"avg_ma\":").append(Math.round(s.avgMa));
        sb.append(",\"avg_w\":").append(String.format(Locale.US, "%.2f", s.avgWatts));
        sb.append(",\"pct_per_hour\":").append(String.format(Locale.US, "%.2f", s.pctPerHour));
        sb.append(",\"rx_mb\":").append(String.format(Locale.US, "%.2f", s.rxBytes / (1024.0 * 1024.0)));
        sb.append(",\"videos\":").append(s.watchedVideos);
        sb.append(",\"mb_per_video\":").append(String.format(Locale.US, "%.2f", s.mbPerVideo));
        sb.append(",\"charging\":").append(s.isCharging);
        sb.append(",\"live_ma\":").append(Math.round(s.liveCurrentMa));
        sb.append(",\"opt\":{");
        sb.append("\"hw\":").append(PowerSaver.isForceHwDecode());
        sb.append(",\"no_sw\":").append(PowerSaver.isDisableSwCodec());
        sb.append(",\"gpu\":").append(PowerSaver.isGpuRenderOpt());
        sb.append(",\"cpu\":").append(PowerSaver.isCpuCodecReuse());
        sb.append(",\"no_sr\":").append(PowerSaver.isDisableSr());
        sb.append(",\"no_ml\":").append(PowerSaver.isDisableMl());
        sb.append(",\"no_pre\":").append(PowerSaver.isDisablePrerender());
        sb.append(",\"net\":").append(PowerSaver.isNetworkOpt());
        sb.append(",\"no_p2p\":").append(PowerSaver.isDisableP2p());
        sb.append(",\"no_preload\":").append(PowerSaver.isDisablePreload());
        sb.append(",\"data_saver\":").append(PowerSaver.isDataSaver());
        sb.append(",\"no_telemetry\":").append(PowerSaver.isDisableTelemetry());
        sb.append(",\"no_sensors\":").append(PowerSaver.isDisableSensors());
        sb.append(",\"no_wakelock\":").append(PowerSaver.isDisableWakeLocks());
        sb.append("}");
        sb.append("}");
        return sb.toString();
    }

    private static void ensureLoadedLocked() {
        if (loaded) return;
        loaded = true;
        Context context = TikFlow.context();
        if (context == null) return;
        try {
            SharedPreferences sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            activeDay = sp.getString("s_day", "");
            fgMs = sp.getLong("s_fg_ms", 0L);
            dischargingFgMs = sp.getLong("s_dis_ms", 0L);
            mah = sp.getFloat("s_mah", 0f);
            mwh = sp.getFloat("s_mwh", 0f);
            capacityMah = sp.getFloat("s_cap", 5000f);
            rxBytes = sp.getLong("s_rx", 0L);
            watchedVideos = sp.getInt("s_vids", 0);

            long currentRx = TrafficStats.getUidRxBytes(Process.myUid());
            lastRxBytes = currentRx >= 0L ? currentRx : -1L;

            rolloverIfNewDayLocked(sp);
            pruneOldBucketsLocked(sp);
        } catch (Throwable ignored) {}
    }

    private static void persistLocked() {
        SharedPreferences sp = prefs();
        if (sp == null) return;
        try {
            SharedPreferences.Editor ed = sp.edit()
                    .putString("s_day", activeDay != null ? activeDay : "")
                    .putLong("s_fg_ms", fgMs)
                    .putLong("s_dis_ms", dischargingFgMs)
                    .putFloat("s_mah", (float) mah)
                    .putFloat("s_mwh", (float) mwh)
                    .putFloat("s_cap", (float) capacityMah)
                    .putLong("s_rx", rxBytes)
                    .putInt("s_vids", watchedVideos);
            for (Map.Entry<String, Float> e : pendingMahBuckets.entrySet()) {
                String k = e.getKey();
                ed.putFloat(k, sp.getFloat(k, 0f) + e.getValue());
            }
            for (Map.Entry<String, Long> e : pendingSotBuckets.entrySet()) {
                String k = e.getKey();
                ed.putLong(k, sp.getLong(k, 0L) + e.getValue());
            }
            pendingMahBuckets.clear();
            pendingSotBuckets.clear();
            ed.apply();
        } catch (Throwable ignored) {}
    }

    private static void pruneOldBucketsLocked(SharedPreferences sp) {
        try {
            Calendar cutoff = Calendar.getInstance();
            cutoff.add(Calendar.DAY_OF_YEAR, -14);
            String cutoffDay = formatDay(cutoff);
            SharedPreferences.Editor ed = null;
            for (Map.Entry<String, ?> e : sp.getAll().entrySet()) {
                String k = e.getKey();
                if ((k.startsWith("h_") || k.startsWith("d_")) && k.length() >= 10) {
                    String day = k.substring(2, 10);
                    if (day.compareTo(cutoffDay) < 0) {
                        if (ed == null) ed = sp.edit();
                        ed.remove(k);
                    }
                }
            }
            if (ed != null) ed.apply();
        } catch (Throwable ignored) {}
    }
}
