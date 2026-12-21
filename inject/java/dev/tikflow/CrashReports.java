package dev.tikflow;

import android.app.ActivityManager;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.Debug;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Local-only crash reporter. When enabled, writes a full human-readable crash report
 * to Download/TikFlow/ and shows a Toast notification without sending anything online.
 */
final class CrashReports {

    private CrashReports() {}

    static final String KEY = "crash_reports";
    private static final AtomicBoolean capturing = new AtomicBoolean();
    private static final long started = System.currentTimeMillis();
    private static volatile Context app;

    static boolean enabled(Context c) {
        Context ctx = c != null ? c : app;
        if (ctx == null) return false;
        try {
            return ctx.getSharedPreferences(TikFlow.PREFS, Context.MODE_PRIVATE).getBoolean(KEY, false);
        } catch (Throwable ignored) {
            return false;
        }
    }

    static void set(Context c, boolean on) {
        if (c == null) return;
        c.getSharedPreferences(TikFlow.PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, on).apply();
        if (on) ensureHandler(c);
    }

    static synchronized void start(Context c) {
        ensureHandler(c);
    }

    static synchronized void ensureHandler(Context c) {
        if (c == null) return;
        Context application = c.getApplicationContext();
        app = application != null ? application : c;
        Thread.UncaughtExceptionHandler current = Thread.getDefaultUncaughtExceptionHandler();
        if (current instanceof HandlerWrapper) return;
        Thread.setDefaultUncaughtExceptionHandler(new HandlerWrapper(current));
    }

    private static final class HandlerWrapper implements Thread.UncaughtExceptionHandler {
        private final Thread.UncaughtExceptionHandler previous;

        HandlerWrapper(Thread.UncaughtExceptionHandler previous) {
            this.previous = previous;
        }

        @Override
        public void uncaughtException(Thread thread, Throwable error) {
            try {
                if (capturing.compareAndSet(false, true)) {
                    try {
                        if (FullLogger.isRunning()) FullLogger.onCrash(thread, error);
                    } catch (Throwable ignored) {}
                    if (enabled(app)) {
                        String report = buildReport(thread, error);
                        String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date());
                        String saved = saveToDownloads(app, "tikflow-crash-" + stamp + ".txt", report);
                        if (saved != null) {
                            showCrashToast(app, Local.of("Краш-лог сохранён в Загрузки/TikFlow"));
                        }
                    }
                }
            } catch (Throwable ignored) {
            } finally {
                if (previous != null) {
                    previous.uncaughtException(thread, error);
                } else {
                    android.os.Process.killProcess(android.os.Process.myPid());
                    System.exit(10);
                }
            }
        }
    }

    static String buildReport(Thread dying, Throwable error) {
        StringBuilder out = new StringBuilder();
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS Z", Locale.US);
        out.append("== ").append(Version.BRAND).append(" Crash Report ==\n");
        out.append("Time: ").append(fmt.format(new Date())).append('\n');
        out.append("Mod: ").append(Version.BRAND).append(' ').append(Version.MOD)
                .append(" (TikTok ").append(Version.TIKTOK).append(")\n");
        out.append("Device: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
                .append(" | Android ").append(Build.VERSION.RELEASE)
                .append(" (SDK ").append(Build.VERSION.SDK_INT).append(")\n");
        out.append("ABIs: ").append(joins(Build.SUPPORTED_ABIS)).append('\n');
        out.append("Uptime: ").append((System.currentTimeMillis() - started) / 1000L).append("s\n");

        Throwable root = error;
        Set<Throwable> seen = Collections.newSetFromMap(new IdentityHashMap<Throwable, Boolean>());
        for (int depth = 0; root != null && root.getCause() != null && depth < 8 && seen.add(root); depth++) {
            root = root.getCause();
        }
        out.append("\n== Exception ==\n");
        out.append("Thread: ").append(dying != null ? dying.getName() : "?")
                .append(" (id=").append(dying != null ? dying.getId() : -1)
                .append(", state=").append(dying != null ? dying.getState() : "?").append(")\n");
        out.append("Root Type: ").append(root != null ? root.getClass().getName() : "unknown").append('\n');
        out.append("Root Message: ").append(root != null && root.getMessage() != null ? root.getMessage() : "").append('\n');
        out.append("Site: ").append(site(root != null ? root : error)).append('\n');

        out.append("\n== Stack Trace ==\n");
        Set<Throwable> walked = Collections.newSetFromMap(new IdentityHashMap<Throwable, Boolean>());
        int depth = 0;
        for (Throwable cur = error; cur != null && depth < 8 && walked.add(cur); cur = cur.getCause(), depth++) {
            if (depth > 0) out.append("Caused by: ");
            out.append(cur.getClass().getName());
            if (cur.getMessage() != null) out.append(": ").append(cur.getMessage());
            out.append('\n');
            StackTraceElement[] frames = cur.getStackTrace();
            if (frames != null) {
                for (StackTraceElement frame : frames) {
                    out.append("    at ").append(frame).append('\n');
                }
            }
        }

        out.append("\n== Memory ==\n");
        Runtime rt = Runtime.getRuntime();
        long javaUsed = (rt.totalMemory() - rt.freeMemory()) / 1048576L;
        long javaTotal = rt.totalMemory() / 1048576L;
        long javaMax = rt.maxMemory() / 1048576L;
        long nativeHeap = nativeHeap() / 1048576L;
        long[] ram = ram();
        out.append("Java Heap: ").append(javaUsed).append(" / ").append(javaTotal)
                .append(" MB (max ").append(javaMax).append(" MB)\n");
        out.append("Native Heap: ").append(nativeHeap).append(" MB\n");
        out.append("System RAM: ").append(ram[0] / 1048576L).append(" MB free / ")
                .append(ram[1] / 1048576L).append(" MB total (threshold ")
                .append(ram[2] / 1048576L).append(" MB, lowMemory=").append(lowMemory()).append(")\n");
        out.append("Storage Free: ").append(freeStorage() / 1048576L).append(" MB\n");

        out.append("\n== Compat ==\n").append(Compat.report()).append('\n');

        out.append("\n== Recent Diary ==\n");
        try {
            List<String> lines = Diary.lines();
            for (String line : lines) out.append(line).append('\n');
        } catch (Throwable ignored) {}

        out.append("\n== All Threads ==\n");
        try {
            Map<Thread, StackTraceElement[]> all = Thread.getAllStackTraces();
            for (Map.Entry<Thread, StackTraceElement[]> entry : all.entrySet()) {
                Thread t = entry.getKey();
                out.append('"').append(t.getName()).append("\" state=").append(t.getState())
                        .append(" daemon=").append(t.isDaemon()).append('\n');
                StackTraceElement[] frames = entry.getValue();
                for (int i = 0; i < Math.min(24, frames.length); i++) {
                    out.append("    at ").append(frames[i]).append('\n');
                }
            }
        } catch (Throwable ignored) {}

        return out.toString();
    }

    static String saveToDownloads(Context context, String filename, String content) {
        if (context == null || filename == null || content == null) return null;
        byte[] data = content.getBytes(StandardCharsets.UTF_8);
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                ContentResolver resolver = context.getContentResolver();
                Uri collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
                ContentValues values = new ContentValues();
                values.put(MediaStore.MediaColumns.DISPLAY_NAME, filename);
                values.put(MediaStore.MediaColumns.MIME_TYPE, "text/plain");
                values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/TikFlow");
                values.put(MediaStore.MediaColumns.IS_PENDING, 1);
                Uri item = resolver.insert(collection, values);
                if (item != null) {
                    try (OutputStream out = resolver.openOutputStream(item)) {
                        if (out != null) {
                            out.write(data);
                            out.flush();
                        }
                    }
                    values.clear();
                    values.put(MediaStore.MediaColumns.IS_PENDING, 0);
                    resolver.update(item, values, null, null);
                    return "Download/TikFlow/" + filename;
                }
            } catch (Throwable ignored) {}
        }
        try {
            File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "TikFlow");
            if (dir.isDirectory() || dir.mkdirs()) {
                File target = new File(dir, filename);
                try (FileOutputStream out = new FileOutputStream(target)) {
                    out.write(data);
                    out.getFD().sync();
                }
                return target.getAbsolutePath();
            }
        } catch (Throwable ignored) {}
        try {
            File dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
            if (dir != null && (dir.isDirectory() || dir.mkdirs())) {
                File target = new File(dir, filename);
                try (FileOutputStream out = new FileOutputStream(target)) {
                    out.write(data);
                    out.getFD().sync();
                }
                return target.getAbsolutePath();
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static void showCrashToast(final Context context, final String message) {
        if (context == null) return;
        Thread t = new Thread(() -> {
            try {
                Looper.prepare();
                Toast.makeText(context, message, Toast.LENGTH_LONG).show();
                final Looper looper = Looper.myLooper();
                if (looper != null) {
                    new Handler(looper).postDelayed(looper::quitSafely, 500L);
                }
                Looper.loop();
            } catch (Throwable ignored) {}
        }, "tikflow-crash-toast");
        t.setDaemon(true);
        t.start();
        try {
            t.join(600L);
        } catch (InterruptedException ignored) {}
    }

    private static String site(Throwable error) {
        try {
            StackTraceElement[] frames = error == null ? null : error.getStackTrace();
            if (frames == null || frames.length == 0) return "";
            for (StackTraceElement frame : frames) {
                String type = frame.getClassName();
                if (!type.startsWith("android.") && !type.startsWith("java.")
                        && !type.startsWith("com.android.") && !type.startsWith("dalvik.")
                        && !type.startsWith("libcore.")) {
                    return frame.toString();
                }
            }
            return frames[0].toString();
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static String joins(String[] values) {
        if (values == null) return "";
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < values.length; i++) {
            if (i > 0) out.append(',');
            out.append(values[i]);
        }
        return out.toString();
    }

    private static long[] ram() {
        try {
            ActivityManager manager = manager();
            if (manager == null) return new long[3];
            ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
            manager.getMemoryInfo(info);
            return new long[]{info.availMem, info.totalMem, info.threshold};
        } catch (Throwable ignored) {
            return new long[3];
        }
    }

    private static long nativeHeap() {
        try {
            return Debug.getNativeHeapAllocatedSize();
        } catch (Throwable ignored) {
            return 0L;
        }
    }

    private static ActivityManager manager() {
        try {
            return app == null ? null : (ActivityManager) app.getSystemService(Context.ACTIVITY_SERVICE);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean lowMemory() {
        try {
            ActivityManager manager = manager();
            return manager != null && manager.isLowRamDevice();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static long freeStorage() {
        try {
            return app == null ? 0L : app.getFilesDir().getUsableSpace();
        } catch (Throwable ignored) {
            return 0L;
        }
    }
}
