package dev.tikflow;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Recoloured pictures and animations kept on disk.
 *
 * Recolouring is done once per (source, colour). The answer is written here
 * and every later start, and every later load, reads it back instead of
 * repeating the work. The cache is dropped when TikTok is updated (the stamp
 * changes), when a texture pack changes, and old entries are trimmed once
 * the folder grows past {@link #LIMIT}.
 */
final class RecolourCache {
    private RecolourCache() {}

    /** Bump when the recolouring itself changes, so stale answers are not reused. */
    static final String ALGORITHM_VERSION = "2";
    private static final String VERSION = ALGORITHM_VERSION;
    private static final long LIMIT = 96L * 1024 * 1024;
    private static final int LIKE_COLOURS = 6;
    private static final int QUEUE_CAPACITY = 32;
    private static final int MAX_MEMORY_ENTRIES = 128;
    private static final long MAX_MEMORY_BYTES = 4L * 1024 * 1024;
    private static final int MAX_BITMAP_ENTRIES = 48;
    private static final int MAX_NONE_ENTRIES = 256;

    /** The answer "nothing to recolour here" - remembered too. */
    static final byte[] NONE = new byte[0];

    private static volatile File folder;
    private static volatile String stamp;
    private static volatile int writes;
    private static volatile long epoch;
    private static volatile boolean clearing;
    private static volatile boolean initScheduled;
    private static volatile Thread mainThread;
    private static volatile boolean mainThreadChecked;

    private static final Object memoryLock = new Object();
    private static long memoryBytes;
    private static final LinkedHashMap<String, byte[]> memoryCache =
            new LinkedHashMap<String, byte[]>(32, 0.75f, true);

    private static final Object bitmapLock = new Object();
    private static final LinkedHashMap<String, Bitmap> bitmapCache =
            new LinkedHashMap<String, Bitmap>(32, 0.75f, true) {
                @Override protected boolean removeEldestEntry(Map.Entry<String, Bitmap> eldest) {
                    return size() > MAX_BITMAP_ENTRIES;
                }
            };
    private static final LinkedHashMap<String, Boolean> noneKeys =
            new LinkedHashMap<String, Boolean>(64, 0.75f, true) {
                @Override protected boolean removeEldestEntry(Map.Entry<String, Boolean> eldest) {
                    return size() > MAX_NONE_ENTRIES;
                }
            };

    private static final ThreadPoolExecutor writer = new ThreadPoolExecutor(
            1, 1, 0L, TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<Runnable>(QUEUE_CAPACITY),
            new ThreadFactory() {
                @Override public Thread newThread(Runnable job) {
                    Thread thread = new Thread(job, "tikflow-recolour-write");
                    thread.setPriority(Thread.MIN_PRIORITY);
                    thread.setDaemon(true);
                    return thread;
                }
            },
            new ThreadPoolExecutor.DiscardOldestPolicy());

    private static final ThreadPoolExecutor reader = new ThreadPoolExecutor(
            1, 1, 0L, TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<Runnable>(QUEUE_CAPACITY),
            new ThreadFactory() {
                @Override public Thread newThread(Runnable job) {
                    Thread thread = new Thread(job, "tikflow-recolour-read");
                    thread.setPriority(Thread.MIN_PRIORITY);
                    thread.setDaemon(true);
                    return thread;
                }
            },
            new ThreadPoolExecutor.DiscardOldestPolicy());

    private static boolean isMainThread() {
        if (!mainThreadChecked) {
            try {
                Class<?> looperClass = Class.forName("android.os.Looper");
                Object mainLooper = looperClass.getMethod("getMainLooper").invoke(null);
                if (mainLooper != null) {
                    mainThread = (Thread) looperClass.getMethod("getThread").invoke(mainLooper);
                    mainThreadChecked = true;
                }
            } catch (ClassNotFoundException notAndroid) {
                mainThreadChecked = true;
            } catch (Throwable ignored) {
                mainThreadChecked = true;
            }
        }
        Thread ui = mainThread;
        return ui != null && ui == Thread.currentThread();
    }

    private static void ensureInit() {
        if (folder != null || initScheduled) return;
        if (TikFlow.context() == null) return;
        initScheduled = true;
        try {
            reader.execute(new Runnable() {
                @Override public void run() {
                    try {
                        folder();
                    } finally {
                        if (folder == null) initScheduled = false;
                    }
                }
            });
        } catch (Throwable ignored) {
            initScheduled = false;
        }
    }

    private static byte[] memoryGet(String key) {
        synchronized (memoryLock) {
            return memoryCache.get(key);
        }
    }

    private static void memoryPut(String key, byte[] value) {
        if (key == null || value == null) return;
        if (value.length > MAX_MEMORY_BYTES) return;
        synchronized (memoryLock) {
            byte[] previous = memoryCache.put(key, value);
            if (previous != null) memoryBytes -= previous.length;
            memoryBytes += value.length;
            Iterator<Map.Entry<String, byte[]>> it = memoryCache.entrySet().iterator();
            while ((memoryBytes > MAX_MEMORY_BYTES || memoryCache.size() > MAX_MEMORY_ENTRIES) && it.hasNext()) {
                Map.Entry<String, byte[]> eldest = it.next();
                byte[] removed = eldest.getValue();
                if (removed != null) memoryBytes -= removed.length;
                it.remove();
            }
        }
    }

    private static void clearMemory() {
        synchronized (memoryLock) {
            memoryCache.clear();
            memoryBytes = 0;
        }
        synchronized (bitmapLock) {
            bitmapCache.clear();
            noneKeys.clear();
        }
    }

    private static void evictShelf(String shelfName) {
        if (shelfName == null) return;
        synchronized (memoryLock) {
            Iterator<Map.Entry<String, byte[]>> it = memoryCache.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<String, byte[]> entry = it.next();
                if (shelfName.equals(likeShelf(entry.getKey()))) {
                    byte[] value = entry.getValue();
                    if (value != null) memoryBytes -= value.length;
                    it.remove();
                }
            }
        }
    }

    static boolean isKnownNone(String key) {
        if (clearing || key == null) return false;
        synchronized (bitmapLock) {
            if (noneKeys.get(key) != null) return true;
        }
        return memoryGet(key) == NONE;
    }

    static Bitmap getCachedBitmap(String key) {
        if (clearing || key == null) return null;
        ensureInit();
        synchronized (bitmapLock) {
            Bitmap known = bitmapCache.get(key);
            if (known != null && !known.isRecycled()) return known;
            if (known != null) bitmapCache.remove(key);
            return null;
        }
    }

    static void putCachedBitmap(String key, Bitmap bitmap) {
        if (clearing || key == null || bitmap == null || bitmap.isRecycled()) return;
        synchronized (bitmapLock) {
            noneKeys.remove(key);
            bitmapCache.put(key, bitmap);
        }
    }

    static void putCachedNone(String key) {
        if (clearing || key == null) return;
        synchronized (bitmapLock) {
            bitmapCache.remove(key);
            noneKeys.put(key, Boolean.TRUE);
        }
    }

    /** Non-blocking memory-only lookup; schedules background disk read on miss. */
    static byte[] getCached(String key) {
        if (clearing || key == null) return null;
        byte[] known = memoryGet(key);
        if (known != null) return known;
        prefetch(key);
        return null;
    }

    private static void prefetch(final String key) {
        if (clearing || key == null) return;
        final long generation = epoch;
        try {
            reader.execute(new Runnable() {
                @Override public void run() {
                    if (generation != epoch || clearing) return;
                    if (memoryGet(key) != null) return;
                    byte[] loaded = readFromDisk(key);
                    if (loaded != null && generation == epoch && !clearing) {
                        memoryPut(key, loaded);
                    }
                }
            });
        } catch (Throwable ignored) { }
    }

    private static synchronized File folder() {
        File known = folder;
        if (known != null) return known;
        Context context = TikFlow.context();
        if (context == null) return null;
        try {
            File dir = new File(context.getFilesDir(), "tikflow/recolour-cache");
            if (!dir.isDirectory() && !dir.mkdirs()) return null;
            // A different TikTok means different source art. A new build of the mod on the same TikTok
            // doesn't: this used to go by the time of the last update, so every update of the mod threw
            // all of it away and everybody spent their first minutes after it recolouring everything again.
            stamp = VERSION + "|" + Version.TIKTOK;
            File mark = new File(dir, "stamp");
            String saved = readText(mark);
            if (!stamp.equals(saved)) {
                wipe(dir);
                writeText(mark, stamp);
            }
            folder = dir;
            return dir;
        } catch (Throwable error) {
            return null;
        }
    }

    private static String name(String key) {
        return hex(digest((stamp + "|" + key).getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }

    static String likeKey(String animation, int colour) {
        return animation + ":" + Integer.toHexString(colour & 0xFFFFFF)
                + ":" + ALGORITHM_VERSION;
    }

    private static String likeShelf(String key) {
        if (key == null) return null;
        if (key.startsWith("png|")) {
            String[] parts = key.split("\\|", 4);
            if (parts.length == 4 && parts[1].matches("[0-9a-fA-F]{1,6}") && parts[2].equals(ALGORITHM_VERSION)) {
                return parts[1].toLowerCase(Locale.ROOT);
            }
            return null;
        }
        if (!key.startsWith("lottie|")) return null;
        int version = key.lastIndexOf(':');
        int colour = key.lastIndexOf(':', version - 1);
        if (version < 0 || colour < 0 || !key.substring(version + 1).equals(ALGORITHM_VERSION))
            return null;
        String rgb = key.substring(colour + 1, version);
        if (!rgb.matches("[0-9a-fA-F]{1,6}")) return null;
        return rgb.toLowerCase(Locale.ROOT);
    }

    /** Keep all frames of one colour together so the six-colour LRU is exact. */
    private static File entry(File dir, String key, boolean create) {
        String rgb = likeShelf(key);
        if (rgb != null) {
            File shelf = new File(new File(dir, "like"), rgb);
            if (create) shelf.mkdirs();
            return new File(shelf, name(key));
        }
        return new File(dir, name(key));
    }

    private static void touchShelfIfLike(String key) {
        String rgb = likeShelf(key);
        if (rgb == null) return;
        File dir = folder;
        if (dir == null) return;
        try {
            File shelf = new File(new File(dir, "like"), rgb);
            if (shelf.isDirectory()) shelf.setLastModified(System.currentTimeMillis());
        } catch (Throwable ignored) { }
    }

    /** The saved bytes, {@link #NONE} for "unchanged", or null if never seen. */
    static byte[] get(String key) {
        if (clearing || key == null) return null;
        byte[] known = memoryGet(key);
        if (known != null) {
            if (!isMainThread()) touchShelfIfLike(key);
            return known;
        }
        if (isMainThread()) {
            prefetch(key);
            return null;
        }
        byte[] loaded = readFromDisk(key);
        if (loaded != null && !clearing) memoryPut(key, loaded);
        return loaded;
    }

    private static byte[] readFromDisk(String key) {
        if (clearing) return null;
        try {
            File dir = folder();
            if (dir == null) return null;
            File file = entry(dir, key, false);
            if (!file.isFile()) return null;
            file.getParentFile().setLastModified(System.currentTimeMillis());
            byte[] all = new byte[(int) file.length()];
            FileInputStream in = new FileInputStream(file);
            try {
                int at = 0;
                for (int read; at < all.length && (read = in.read(all, at, all.length - at)) > 0;)
                    at += read;
                if (at != all.length) return null;
            } finally {
                try { in.close(); } catch (Throwable ignored) { }
            }
            if (all.length == 0) return null;
            if (all[0] == 0) return NONE;
            byte[] data = new byte[all.length - 1];
            System.arraycopy(all, 1, data, 0, data.length);
            return data;
        } catch (Throwable error) {
            return null;
        }
    }

    /** Save an answer; null means "nothing to recolour". Written off the caller's thread. */
    static void put(final String key, final byte[] data) {
        if (clearing || key == null) return;
        final long generation = epoch;
        final byte[] copy = data == null ? null : data.clone();
        try {
            writer.execute(new Runnable() {
                @Override public void run() { if (generation == epoch && !clearing) write(key, copy); }
            });
        } catch (Throwable ignored) { }
    }

    /** The same with a picture, made into a file on the writer's thread: PNG takes milliseconds, and frames don't have them. */
    static void putLater(final String key, final Bitmap picture) {
        if (clearing || key == null || picture == null) return;
        final long generation = epoch;
        try {
            writer.execute(new Runnable() {
                @Override public void run() {
                    if (generation != epoch || clearing || picture.isRecycled()) return;
                    byte[] encoded = png(picture);
                    if (encoded != null) write(key, encoded);
                }
            });
        } catch (Throwable ignored) { }
    }

    private static void write(String key, byte[] data) {
        try {
            File dir = folder();
            if (dir == null) return;
            File file = entry(dir, key, true);
            File temp = new File(dir, file.getName() + ".tmp");
            FileOutputStream out = new FileOutputStream(temp);
            try {
                out.write(data == null ? 0 : 1);
                if (data != null) out.write(data);
            } finally {
                out.close();
            }
            if (!temp.renameTo(file)) {
                file.delete();
                if (!temp.renameTo(file)) temp.delete();
            }
            if (key.startsWith("lottie|") || key.startsWith("png|")) trimLikes(dir);
            if (++writes % 20 == 0) trim(dir);
            memoryPut(key, data == null ? NONE : data);
        } catch (Throwable ignored) { }
    }

    /** Forget everything: the art it was made from has changed. */
    static void clear() {
        try {
            final long generation = ++epoch;
            clearing = true;
            clearMemory();
            writer.getQueue().clear();
            reader.getQueue().clear();
            writer.execute(new Runnable() {
                @Override public void run() {
                    try {
                        File dir = folder();
                        if (dir != null) {
                            wipe(dir);
                            writeText(new File(dir, "stamp"), stamp);
                        }
                    } finally {
                        if (generation == epoch) clearing = false;
                    }
                }
            });
        } catch (Throwable ignored) {
            clearing = false;
        }
    }

    private static void trim(File dir) {
        File[] files = dir.listFiles();
        if (files == null) return;
        long total = 0;
        for (File file : files) if (file.isFile()) total += file.length();
        if (total <= LIMIT) return;
        java.util.Arrays.sort(files, new java.util.Comparator<File>() {
            @Override public int compare(File a, File b) {
                return Long.compare(a.lastModified(), b.lastModified());
            }
        });
        for (File file : files) {
            if (total <= LIMIT * 3 / 4) break;
            if (!file.isFile() || file.getName().equals("stamp")) continue;
            long size = file.length();
            if (file.delete()) total -= size;
        }
    }

    private static void trimLikes(File dir) {
        File[] colours = new File(dir, "like").listFiles(File::isDirectory);
        if (colours == null || colours.length <= LIKE_COLOURS) return;
        java.util.Arrays.sort(colours, (a, b) -> Long.compare(a.lastModified(), b.lastModified()));
        for (int i = 0; i < colours.length - LIKE_COLOURS; i++) {
            evictShelf(colours[i].getName());
            wipeTree(colours[i]);
        }
    }

    private static void wipe(File dir) {
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File file : files) wipeTree(file);
    }

    private static void wipeTree(File file) {
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) for (File child : children) wipeTree(child);
        }
        file.delete();
    }

    private static String readText(File file) {
        try {
            if (!file.isFile()) return null;
            FileInputStream in = new FileInputStream(file);
            try {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                byte[] block = new byte[256];
                for (int read; (read = in.read(block)) != -1;) bytes.write(block, 0, read);
                return new String(bytes.toByteArray(), java.nio.charset.StandardCharsets.UTF_8);
            } finally {
                in.close();
            }
        } catch (Throwable error) {
            return null;
        }
    }

    private static void writeText(File file, String text) {
        try {
            if (text == null) return;
            FileOutputStream out = new FileOutputStream(file);
            try { out.write(text.getBytes(java.nio.charset.StandardCharsets.UTF_8)); }
            finally { out.close(); }
        } catch (Throwable ignored) { }
    }

    // ------------------------------------------------------------ helpers

    private static byte[] digest(byte[] data) {
        try {
            return MessageDigest.getInstance("SHA-1").digest(data);
        } catch (Throwable error) {
            return new byte[] {(byte) java.util.Arrays.hashCode(data)};
        }
    }

    private static String hex(byte[] bytes) {
        StringBuilder out = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) out.append(Character.forDigit((b >> 4) & 15, 16))
                .append(Character.forDigit(b & 15, 16));
        return out.toString();
    }

    static String hash(byte[] data) {
        return hex(digest(data));
    }

    static String hash(int[] pixels, int width, int height) {
        ByteBuffer buffer = ByteBuffer.allocate(pixels.length * 4 + 8);
        buffer.putInt(width).putInt(height);
        buffer.asIntBuffer().put(pixels);
        return hex(digest(buffer.array()));
    }

    static byte[] png(Bitmap bitmap) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            return bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) ? out.toByteArray() : null;
        } catch (Throwable error) {
            return null;
        }
    }

    static Bitmap decode(byte[] png) {
        try {
            return BitmapFactory.decodeByteArray(png, 0, png.length);
        } catch (Throwable error) {
            return null;
        }
    }
}
