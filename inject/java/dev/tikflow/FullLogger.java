package dev.tikflow;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Debug;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.lang.ref.WeakReference;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.WeakHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Full app-wide debug and leak logger. Captures PID logcat, Diary events,
 * Activity lifecycle & destroyed-activity retention, memory/thread samples,
 * and main-thread stalls, with a draggable floating Stop pill across all screens.
 */
final class FullLogger {

    private FullLogger() {}

    private static final String OVERLAY_TAG = "tikflow_fulllog_stop";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Object LOCK = new Object();
    private static final WeakHashMap<Activity, String> LIVE_ACTIVITIES = new WeakHashMap<>();
    private static final WeakHashMap<Activity, String> DESTROYED_ACTIVITIES = new WeakHashMap<>();

    private static volatile boolean running;
    private static long startedAtMs;
    private static long startedUptimeMs;
    private static Context appContext;
    private static File activeFile;
    private static BufferedWriter writer;
    private static Process logcatProcess;
    private static Thread logcatThread;
    private static Thread samplerThread;
    private static WeakReference<View> overlayView = new WeakReference<>(null);
    private static float savedTx, savedTy;
    private static boolean hasSavedPosition;

    private static final Runnable TIMER_TICK = new Runnable() {
        @Override
        public void run() {
            View v = overlayView.get();
            if (!running || v == null || !v.isAttachedToWindow()) return;
            if (v instanceof TextView) {
                ((TextView) v).setText(pillLabel());
            }
            MAIN.postDelayed(this, 1000L);
        }
    };

    static boolean isRunning() {
        return running;
    }

    static synchronized void start(Activity activity) {
        if (running || activity == null) return;
        Context ctx = activity.getApplicationContext();
        appContext = ctx != null ? ctx : activity;
        startedAtMs = System.currentTimeMillis();
        startedUptimeMs = SystemClock.uptimeMillis();
        try {
            File cache = appContext.getCacheDir();
            activeFile = new File(cache, "tikflow-fulllog-active.txt");
            writer = new BufferedWriter(new OutputStreamWriter(
                    new FileOutputStream(activeFile, false), StandardCharsets.UTF_8));
            running = true;
            writeHeader();
            startLogcat();
            startSampler();
            attachOverlay(activity);
            Toast.makeText(appContext, Local.of("Полный лог запущен"), Toast.LENGTH_SHORT).show();
        } catch (Throwable error) {
            running = false;
            closeQuietly();
            Diary.note("full logger start: " + error);
            Toast.makeText(appContext, "FullLogger error: " + error.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    static synchronized void stop(Context context) {
        if (!running) return;
        running = false;
        MAIN.removeCallbacks(TIMER_TICK);
        detachOverlay();
        Context ctx = context != null ? context.getApplicationContext() : appContext;
        if (ctx == null) ctx = appContext;
        stopWorkers();
        writeFooter("STOPPED BY USER");
        closeQuietly();
        String saved = publishActiveFile(ctx);
        if (ctx != null) {
            final String msg = saved != null
                    ? Local.of("Полный лог сохранён в Загрузки/TikFlow")
                    : Local.of("Не удалось сохранить полный лог");
            MAIN.post(() -> Toast.makeText(appContext != null ? appContext : TikFlow.context(), msg, Toast.LENGTH_LONG).show());
        }
    }

    static void onCrash(Thread thread, Throwable error) {
        if (!running) return;
        synchronized (FullLogger.class) {
            if (!running) return;
            running = false;
            MAIN.removeCallbacks(TIMER_TICK);
            try {
                writeLine("CRASH", "Uncaught exception on thread " + (thread != null ? thread.getName() : "?"));
                writeRaw(CrashReports.buildReport(thread, error));
            } catch (Throwable ignored) {}
            stopWorkers();
            closeQuietly();
            publishActiveFile(appContext);
        }
    }

    static void event(String tag, String message) {
        if (!running) return;
        writeLine(tag, message);
    }

    static void activityEvent(String lifecycle, Activity activity) {
        if (activity == null) return;
        String name = activity.getClass().getName();
        synchronized (LIVE_ACTIVITIES) {
            if ("created".equals(lifecycle) || "started".equals(lifecycle) || "resumed".equals(lifecycle)) {
                LIVE_ACTIVITIES.put(activity, name);
                DESTROYED_ACTIVITIES.remove(activity);
            } else if ("destroyed".equals(lifecycle)) {
                LIVE_ACTIVITIES.remove(activity);
                DESTROYED_ACTIVITIES.put(activity, name);
            }
        }
        if (running) {
            writeLine("ACTIVITY", lifecycle + " " + name + " @" + Integer.toHexString(System.identityHashCode(activity)));
            if ("resumed".equals(lifecycle)) {
                final WeakReference<Activity> ref = new WeakReference<>(activity);
                MAIN.post(() -> {
                    Activity a = ref.get();
                    if (a != null && !a.isFinishing() && !a.isDestroyed()) attachOverlay(a);
                });
            } else if ("paused".equals(lifecycle) || "destroyed".equals(lifecycle)) {
                View current = overlayView.get();
                if (current != null && current.getContext() == activity) {
                    detachOverlay();
                }
            }
        }
    }

    private static void writeHeader() {
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS Z", Locale.US);
        StringBuilder sb = new StringBuilder();
        sb.append("============================================================\n");
        sb.append(Version.BRAND).append(" Full Debug Log\n");
        sb.append("Started: ").append(fmt.format(new Date(startedAtMs))).append('\n');
        sb.append("Mod: ").append(Version.BRAND).append(' ').append(Version.MOD)
                .append(" | TikTok ").append(Version.TIKTOK).append('\n');
        sb.append("Device: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
                .append(" | Android ").append(Build.VERSION.RELEASE)
                .append(" (SDK ").append(Build.VERSION.SDK_INT).append(")\n");
        sb.append("PID: ").append(android.os.Process.myPid()).append('\n');
        sb.append("Compat: ").append(Compat.report()).append('\n');
        sb.append("Flags/Modules: themes=").append(Themes.isEnabled())
                .append(" dim=").append(Dim.isConfigured())
                .append(" ghost=").append(Ghost.on(Ghost.KEY))
                .append(" motionBlur=").append(MotionBlur.on())
                .append(" crashReports=").append(CrashReports.enabled(appContext))
                .append('\n');
        sb.append("============================================================\n");
        writeRaw(sb.toString());
    }

    private static void writeFooter(String reason) {
        long elapsed = (SystemClock.uptimeMillis() - startedUptimeMs) / 1000L;
        writeLine("SESSION", reason + " | duration=" + elapsed + "s");
    }

    private static void startLogcat() {
        logcatThread = new Thread(() -> {
            try {
                int pid = android.os.Process.myPid();
                ProcessBuilder pb = new ProcessBuilder("logcat", "-v", "threadtime", "--pid=" + pid);
                pb.redirectErrorStream(true);
                Process p = pb.start();
                logcatProcess = p;
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while (running && (line = reader.readLine()) != null) {
                        writeRaw("[LOGCAT] " + line + "\n");
                    }
                }
            } catch (Throwable error) {
                if (running) writeLine("LOGCAT_ERR", String.valueOf(error));
            }
        }, "tikflow-full-logcat");
        logcatThread.setDaemon(true);
        logcatThread.start();
    }

    private static void startSampler() {
        samplerThread = new Thread(() -> {
            while (running) {
                try {
                    Thread.sleep(2000L);
                } catch (InterruptedException ignored) {
                    if (!running) break;
                }
                if (!running) break;
                try {
                    sampleState();
                    checkMainThreadStall();
                    flushWriter();
                } catch (Throwable ignored) {}
            }
        }, "tikflow-full-sampler");
        samplerThread.setDaemon(true);
        samplerThread.start();
    }

    private static void sampleState() {
        Runtime rt = Runtime.getRuntime();
        long javaUsed = (rt.totalMemory() - rt.freeMemory()) / 1048576L;
        long javaTotal = rt.totalMemory() / 1048576L;
        long javaMax = rt.maxMemory() / 1048576L;
        long nativeMb = Debug.getNativeHeapAllocatedSize() / 1048576L;

        long availMb = 0;
        boolean lowMem = false;
        try {
            ActivityManager am = appContext == null ? null
                    : (ActivityManager) appContext.getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) {
                ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                am.getMemoryInfo(mi);
                availMb = mi.availMem / 1048576L;
                lowMem = mi.lowMemory;
            }
        } catch (Throwable ignored) {}

        int threads = Thread.activeCount();
        int liveCount;
        int destroyedCount;
        List<String> leakedNames = new ArrayList<>();
        synchronized (LIVE_ACTIVITIES) {
            liveCount = LIVE_ACTIVITIES.size();
            destroyedCount = DESTROYED_ACTIVITIES.size();
            for (String n : DESTROYED_ACTIVITIES.values()) leakedNames.add(n);
        }

        StringBuilder msg = new StringBuilder();
        msg.append("java=").append(javaUsed).append('/').append(javaTotal).append('/').append(javaMax).append("MB")
                .append(" native=").append(nativeMb).append("MB")
                .append(" ramFree=").append(availMb).append("MB")
                .append(" lowMem=").append(lowMem)
                .append(" threads=").append(threads)
                .append(" activities(live=").append(liveCount)
                .append(",destroyedRetained=").append(destroyedCount).append(')');
        if (!leakedNames.isEmpty()) {
            msg.append(" retained=").append(leakedNames);
        }
        writeLine("SAMPLE", msg.toString());
    }

    private static void checkMainThreadStall() {
        final CountDownLatch latch = new CountDownLatch(1);
        final long posted = SystemClock.uptimeMillis();
        MAIN.post(latch::countDown);
        try {
            if (!latch.await(500L, TimeUnit.MILLISECONDS)) {
                long waited = SystemClock.uptimeMillis() - posted;
                StringBuilder sb = new StringBuilder();
                sb.append("Main thread stalled >").append(waited).append("ms:\n");
                Thread main = Looper.getMainLooper().getThread();
                StackTraceElement[] frames = main.getStackTrace();
                for (int i = 0; i < Math.min(20, frames.length); i++) {
                    sb.append("    at ").append(frames[i]).append('\n');
                }
                writeLine("STALL", sb.toString().trim());
            }
        } catch (InterruptedException ignored) {}
    }

    private static void writeLine(String tag, String message) {
        SimpleDateFormat clock = new SimpleDateFormat("HH:mm:ss.SSS", Locale.US);
        writeRaw(clock.format(new Date()) + " [" + tag + "] " + message + "\n");
    }

    private static void writeRaw(String text) {
        synchronized (LOCK) {
            if (writer == null) return;
            try {
                writer.write(text);
            } catch (Throwable ignored) {}
        }
    }

    private static void flushWriter() {
        synchronized (LOCK) {
            if (writer == null) return;
            try {
                writer.flush();
            } catch (Throwable ignored) {}
        }
    }

    private static void stopWorkers() {
        Process p = logcatProcess;
        logcatProcess = null;
        if (p != null) {
            try { p.destroy(); } catch (Throwable ignored) {}
        }
        if (samplerThread != null) {
            samplerThread.interrupt();
            try { samplerThread.join(300L); } catch (InterruptedException ignored) {}
            samplerThread = null;
        }
        if (logcatThread != null) {
            try { logcatThread.join(300L); } catch (InterruptedException ignored) {}
            logcatThread = null;
        }
    }

    private static void closeQuietly() {
        synchronized (LOCK) {
            if (writer != null) {
                try { writer.flush(); } catch (Throwable ignored) {}
                try { writer.close(); } catch (Throwable ignored) {}
                writer = null;
            }
        }
    }

    private static String publishActiveFile(Context context) {
        File file = activeFile;
        activeFile = null;
        if (file == null || !file.isFile() || context == null) return null;
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            try (FileInputStream in = new FileInputStream(file)) {
                int read;
                while ((read = in.read(buf)) > 0) out.write(buf, 0, read);
            }
            String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date());
            String saved = CrashReports.saveToDownloads(
                    context, "tikflow-fulllog-" + stamp + ".txt",
                    new String(out.toByteArray(), StandardCharsets.UTF_8));
            file.delete();
            return saved;
        } catch (Throwable error) {
            Diary.note("full logger save: " + error);
            return null;
        }
    }

    // --------------------------------------------------------- floating Stop pill

    private static void attachOverlay(final Activity activity) {
        if (!running || activity == null || activity.isFinishing()) return;
        try {
            View decorView = activity.getWindow() == null ? null : activity.getWindow().getDecorView();
            if (!(decorView instanceof FrameLayout)) return;
            final FrameLayout decor = (FrameLayout) decorView;

            View existing = decor.findViewWithTag(OVERLAY_TAG);
            if (existing != null) {
                overlayView = new WeakReference<>(existing);
                MAIN.removeCallbacks(TIMER_TICK);
                MAIN.post(TIMER_TICK);
                return;
            }
            detachOverlay();

            final float d = activity.getResources().getDisplayMetrics().density;
            final TextView pill = new TextView(activity);
            pill.setTag(OVERLAY_TAG);
            pill.setText(pillLabel());
            pill.setTextColor(Color.WHITE);
            pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            pill.setTypeface(Typeface.DEFAULT_BOLD);
            pill.setGravity(Gravity.CENTER);
            pill.setPadding(Math.round(14 * d), Math.round(8 * d), Math.round(14 * d), Math.round(8 * d));
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(0xE6D92020);
            bg.setCornerRadius(24 * d);
            bg.setStroke(Math.max(1, Math.round(1 * d)), 0x66FFFFFF);
            pill.setBackground(bg);
            pill.setElevation(24 * d);

            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.gravity = Gravity.TOP | Gravity.END;
            lp.topMargin = Math.round(88 * d);
            lp.rightMargin = Math.round(16 * d);
            if (hasSavedPosition) {
                pill.setTranslationX(savedTx);
                pill.setTranslationY(savedTy);
            }

            final int slop = ViewConfiguration.get(activity).getScaledTouchSlop();
            final Context appCtx = activity.getApplicationContext();
            pill.setOnTouchListener(new View.OnTouchListener() {
                float downRawX, downRawY, startTx, startTy;
                boolean dragging;

                @Override
                public boolean onTouch(View v, MotionEvent event) {
                    switch (event.getActionMasked()) {
                        case MotionEvent.ACTION_DOWN:
                            downRawX = event.getRawX();
                            downRawY = event.getRawY();
                            startTx = v.getTranslationX();
                            startTy = v.getTranslationY();
                            dragging = false;
                            return true;
                        case MotionEvent.ACTION_MOVE:
                            float dx = event.getRawX() - downRawX;
                            float dy = event.getRawY() - downRawY;
                            if (dragging || dx * dx + dy * dy > slop * slop) {
                                dragging = true;
                                savedTx = startTx + dx;
                                savedTy = startTy + dy;
                                hasSavedPosition = true;
                                v.setTranslationX(savedTx);
                                v.setTranslationY(savedTy);
                            }
                            return true;
                        case MotionEvent.ACTION_UP:
                            if (!dragging) {
                                stop(appCtx);
                            }
                            return true;
                        default:
                            return false;
                    }
                }
            });

            decor.addView(pill, lp);
            overlayView = new WeakReference<>(pill);
            MAIN.removeCallbacks(TIMER_TICK);
            MAIN.postDelayed(TIMER_TICK, 1000L);
        } catch (Throwable ignored) {}
    }

    private static void detachOverlay() {
        MAIN.removeCallbacks(TIMER_TICK);
        View v = overlayView.get();
        overlayView = new WeakReference<>(null);
        if (v != null && v.getParent() instanceof ViewGroup) {
            try {
                ((ViewGroup) v.getParent()).removeView(v);
            } catch (Throwable ignored) {}
        }
    }

    private static String pillLabel() {
        long sec = Math.max(0L, (SystemClock.uptimeMillis() - startedUptimeMs) / 1000L);
        return String.format(Locale.US, "\u25CF %02d:%02d  \u0421\u0422\u041E\u041F", sec / 60L, sec % 60L);
    }
}
