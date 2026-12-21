package dev.tikflow;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkInfo;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import com.ss.android.ugc.aweme.im.common.model.StickerBase;
import com.ss.android.ugc.aweme.im.common.model.StickerImage;
import com.ss.android.ugc.aweme.im.common.model.StickerItem;
import com.ss.android.ugc.aweme.im.streak.api.IStreakService;
import com.ss.android.ugc.aweme.im.streak.api.StreakData;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.FutureTask;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Foreground-only automatic streak renewal using TikTok's native streak & sticker services.
 */
public final class Streaks {

    private Streaks() {}

    public static final String KEY_ON = "streak_auto";
    public static final String KEY_STICKER = "streak_sticker";
    public static final String KEY_MODE = "streak_mode";
    public static final String KEY_TEXT = "streak_text";
    public static final String KEY_RANDOM = "streak_random_sticker";
    public static final String KEY_GREY_ONLY = "streak_grey_only";

    public static final String BY_STICKER = "sticker";
    public static final String BY_TEXT = "text";
    public static final String DEFAULT_TEXT = "Это авто серия!";

    private static final String GREY = "SECONDARY_ACTIVE";
    private static final int SHOWN_FROM = 3;
    private static final long EVERY = 15 * 60 * 1000L;
    private static final int MAX_ATTEMPTS = 1;
    private static final long[] RETRY_DELAYS = {5000L, 10000L, 20000L, 30000L};
    private static final String SOURCE = "AUTO_CONSECUTIVE_SA_STICKERS";

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Map<String, StreakData> known = new LinkedHashMap<String, StreakData>();
    private static final Map<String, StickerItem> seenStickers = new LinkedHashMap<String, StickerItem>();
    private static final Map<String, StickerItem> favourites = new LinkedHashMap<String, StickerItem>();
    private static final Map<String, Long> asked = new LinkedHashMap<String, Long>();
    private static final Map<String, String> friendNames = new LinkedHashMap<String, String>();
    private static final Set<String> excluded = new LinkedHashSet<String>();

    private static final AtomicBoolean roundRunning = new AtomicBoolean();
    private static final AtomicBoolean allRunning = new AtomicBoolean();
    private static final AtomicBoolean refreshRunning = new AtomicBoolean();

    private static volatile boolean started;
    private static Context timerContext;
    private static volatile IStreakService service;
    private static String conversationAccount;

    private static int retryCount;
    private static boolean quickRoundQueued;
    private static long quickRoundAt;
    private static long lastResumedAt;
    private static long lastResumedWall;

    private static volatile Class<?> cachedReadClass;
    private static volatile Method cachedReadMethod;
    private static volatile Method cachedStatusMethod;
    private static volatile Class<?> cachedStatusClass;

    private static volatile Object cachedMessageService;
    private static volatile Class<?> cachedSenderServiceClass;
    private static volatile Method cachedSenderMethod;
    private static volatile Object cachedSourceValue;
    private static volatile Constructor<?> cachedOptionsCtor;

    private static volatile Method imProxyGetMethod;
    private static volatile Object imSdkKindSocial;
    private static volatile boolean imSdkCheckUnavailable;

    private static final Runnable timedRound = new Runnable() {
        @Override
        public void run() {
            Context c = timerContext;
            if (c != null && Watch.here() != null && isEnabled()) {
                round(c);
            }
            rescheduleForeground();
        }
    };

    private static final Runnable quickRoundTask = new Runnable() {
        @Override
        public void run() {
            synchronized (Streaks.class) {
                quickRoundQueued = false;
                quickRoundAt = 0L;
            }
            Context c = timerContext != null ? timerContext : TikFlow.context();
            if (c != null && Watch.here() != null && isEnabled()) {
                round(c);
            }
        }
    };

    static synchronized void rescheduleForeground() {
        if (!started || timerContext == null) return;
        MAIN.removeCallbacks(timedRound);
        if (isEnabled()) {
            MAIN.postDelayed(timedRound, StreakSchedule.delay(System.currentTimeMillis(), EVERY));
        }
    }

    static void scheduleQuickRound(Context context, long delayMs) {
        if (!isEnabled()) return;
        if (context != null && timerContext == null) {
            Context app = context.getApplicationContext();
            timerContext = app != null ? app : context;
        }
        long delay = Math.max(250L, delayMs);
        long target = SystemClock.uptimeMillis() + delay;
        synchronized (Streaks.class) {
            if (quickRoundQueued && quickRoundAt <= target + 250L) return;
            MAIN.removeCallbacks(quickRoundTask);
            quickRoundQueued = true;
            quickRoundAt = target;
            MAIN.postDelayed(quickRoundTask, delay);
        }
    }

    // -------------------------------------------------------- the switches

    public static boolean isEnabled() {
        return flag(KEY_ON, false);
    }

    public static void setEnabled(boolean on) {
        SharedPreferences prefs = prefs();
        if (prefs != null) prefs.edit().putBoolean(KEY_ON, on).apply();
        if (on) {
            resetRetries();
            rescheduleForeground();
            Context context = TikFlow.context();
            if (context != null) {
                FavouriteStickers.load(() -> scheduleQuickRound(context, 1000L));
                round(context);
            }
        } else {
            cancelQuickRound();
            rescheduleForeground();
        }
    }

    public static String mode() {
        SharedPreferences prefs = prefs();
        return prefs == null ? BY_STICKER : prefs.getString(KEY_MODE, BY_STICKER);
    }

    public static void setMode(String mode) {
        SharedPreferences prefs = prefs();
        if (prefs != null) prefs.edit().putString(KEY_MODE, mode).apply();
    }

    public static String text() {
        SharedPreferences prefs = prefs();
        return prefs == null ? DEFAULT_TEXT : prefs.getString(KEY_TEXT, DEFAULT_TEXT);
    }

    public static void setText(String value) {
        SharedPreferences prefs = prefs();
        if (prefs != null) {
            prefs.edit().putString(KEY_TEXT,
                    value == null || value.trim().length() == 0 ? DEFAULT_TEXT : value.trim())
                    .apply();
        }
    }

    public static String chosen() {
        SharedPreferences prefs = prefs();
        return prefs == null ? "" : prefs.getString(KEY_STICKER, "");
    }

    public static void choose(String id) {
        SharedPreferences prefs = prefs();
        if (prefs != null) {
            SharedPreferences.Editor edit = prefs.edit()
                    .putString(KEY_STICKER, id == null ? "" : id)
                    .putString(KEY_MODE, BY_STICKER);
            if (id != null && id.length() > 0) edit.putBoolean(KEY_RANDOM, false);
            edit.apply();
        }
    }

    public static boolean isRandomSticker() {
        return flag(KEY_RANDOM, false);
    }

    public static void setRandomSticker(boolean on) {
        SharedPreferences prefs = prefs();
        if (prefs != null) prefs.edit().putBoolean(KEY_RANDOM, on).apply();
    }

    public static boolean isGreyOnly() {
        return flag(KEY_GREY_ONLY, true);
    }

    public static void setGreyOnly(boolean on) {
        SharedPreferences prefs = prefs();
        if (prefs != null) prefs.edit().putBoolean(KEY_GREY_ONLY, on).apply();
    }

    public static boolean hasStickerReady() {
        if (BY_TEXT.equals(mode())) return true;
        if (isRandomSticker()) return !offered().isEmpty();
        String id = chosen();
        return id.length() > 0 && sticker(id) != null;
    }

    private static boolean flag(String key, boolean fallback) {
        try {
            SharedPreferences prefs = prefs();
            return prefs == null ? fallback : prefs.getBoolean(key, fallback);
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private static SharedPreferences prefs() {
        Context context = TikFlow.context();
        if (context == null) return null;
        return context.getSharedPreferences(TikFlow.PREFS, Context.MODE_PRIVATE);
    }

    // ------------------------------------------------ where the reads land

    static IStreakService currentService() {
        return service;
    }

    static void attachService(IStreakService from) {
        if (from == null) return;
        boolean first = service == null;
        if (service == null || service.getClass() != from.getClass()) {
            cachedStatusMethod = null;
            cachedStatusClass = null;
            cachedReadMethod = null;
            cachedReadClass = null;
        }
        service = from;
        if (first && isEnabled()) {
            scheduleQuickRound(timerContext != null ? timerContext : TikFlow.context(), 1500L);
        }
    }

    public static StreakData streakOf(IStreakService from, String conversation, boolean fresh) {
        StreakData data = readStreak(from, conversation, fresh);
        note(from, conversation);
        if (data != null && conversation != null && conversation.length() > 0) {
            synchronized (known) {
                known.put(conversation, data);
            }
        }
        return data;
    }

    public static boolean hasStreak(IStreakService from, String conversation) {
        note(from, conversation);
        return from != null && from.a0(conversation);
    }

    public static boolean showsStreak(IStreakService from, String conversation, boolean flag) {
        note(from, conversation);
        try {
            if (from == null) return false;
            Class<?> cls = from.getClass();
            Method m = Reflect.method(cls, "LJJJI", String.class, boolean.class);
            if (m == null) m = Reflect.method(cls, "h0", String.class, boolean.class);
            return m != null && Boolean.TRUE.equals(m.invoke(from, conversation, flag));
        } catch (Throwable error) {
            Diary.note("streak visibility: " + error);
            return false;
        }
    }

    public static int streakCount(IStreakService from, String conversation) {
        note(from, conversation);
        return from == null ? 0 : from.w(conversation);
    }

    public static boolean asksAbout(IStreakService from, String conversation) {
        note(from, conversation);
        return from != null && from.X(conversation);
    }

    public static boolean asksAboutToo(IStreakService from, String conversation) {
        note(from, conversation);
        return from != null && from.Y(conversation);
    }

    public static Integer streakState(IStreakService from, String conversation) {
        note(from, conversation);
        return from == null ? null : from.l0(conversation);
    }

    public static String streakText(IStreakService from, String conversation) {
        note(from, conversation);
        return from == null ? null : from.O(conversation);
    }

    static void onNativeStreakUpdate(String convId, StreakData data) {
        if (convId == null || convId.length() == 0) return;
        currentAccount();
        note(service, convId);
        if (data != null) {
            synchronized (known) {
                known.put(convId, data);
            }
            if (isEnabled() && data.streak >= SHOWN_FROM
                    && GREY.equals(statusOf(data))
                    && !isExcluded(convId)
                    && automaticAttempts(convId, System.currentTimeMillis()) < MAX_ATTEMPTS) {
                scheduleQuickRound(timerContext != null ? timerContext : TikFlow.context(), 2000L);
            }
        }
    }

    static void discover(IStreakService from, String conversation) {
        note(from, conversation);
    }

    static void discoverBatch(IStreakService from, List<String> ids) {
        if (from != null) attachService(from);
        if (ids == null || ids.isEmpty()) return;
        currentAccount();
        long now = System.currentTimeMillis();
        boolean added = false;
        synchronized (asked) {
            for (String id : ids) {
                if (id == null || id.length() == 0) continue;
                if (!asked.containsKey(id)) {
                    if (asked.size() >= 200) {
                        asked.remove(asked.keySet().iterator().next());
                    }
                    added = true;
                }
                asked.put(id, now);
            }
        }
        if (added) {
            persistConversations();
            if (isEnabled()) {
                scheduleQuickRound(timerContext != null ? timerContext : TikFlow.context(), 2000L);
            }
        }
    }

    private static void note(IStreakService from, String conversation) {
        try {
            currentAccount();
            if (from != null) attachService(from);
            if (conversation == null || conversation.length() == 0) return;
            boolean fresh;
            synchronized (asked) {
                if (asked.size() >= 200 && !asked.containsKey(conversation)) {
                    asked.remove(asked.keySet().iterator().next());
                }
                fresh = !asked.containsKey(conversation);
                asked.put(conversation, System.currentTimeMillis());
            }
            if (fresh) {
                persistConversations();
                if (isEnabled()) {
                    scheduleQuickRound(timerContext != null ? timerContext : TikFlow.context(), 3000L);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    // --------------------------------------------------------- stickers

    public static StickerBase stickerBase(StickerItem sticker) {
        StickerBase base = sticker == null ? null : sticker.stickerBase;
        try {
            String id = idOf(base);
            if (id != null) {
                synchronized (seenStickers) {
                    if (seenStickers.size() >= 120 && !seenStickers.containsKey(id)) {
                        seenStickers.remove(seenStickers.keySet().iterator().next());
                    }
                    seenStickers.put(id, sticker);
                }
            }
        } catch (Throwable ignored) {
        }
        return base;
    }

    static boolean hasFavourites() {
        synchronized (seenStickers) {
            return !favourites.isEmpty();
        }
    }

    static void clearStickers() {
        synchronized (seenStickers) {
            seenStickers.clear();
            favourites.clear();
        }
    }

    static boolean replaceFavourites(List<?> items) {
        synchronized (seenStickers) {
            Map<String, StickerItem> next = new LinkedHashMap<String, StickerItem>();
            for (Object value : items) {
                if (value instanceof StickerItem) {
                    StickerItem item = (StickerItem) value;
                    String id = idOf(item.stickerBase);
                    if (id != null) next.put(id, item);
                }
            }
            boolean changed = !new ArrayList<String>(favourites.keySet())
                    .equals(new ArrayList<String>(next.keySet()));
            favourites.clear();
            favourites.putAll(next);
            return changed;
        }
    }

    static boolean rememberFavourite(StickerItem item) {
        if (item == null) return false;
        String id = idOf(item.stickerBase);
        if (id == null) return false;
        synchronized (seenStickers) {
            boolean added = !favourites.containsKey(id);
            favourites.put(id, item);
            return added;
        }
    }

    private static StickerItem pickSticker(String avoidId) {
        if (!isRandomSticker()) return sticker(chosen());
        FavouriteStickers.read();
        List<StickerItem> pool;
        synchronized (seenStickers) {
            if (favourites.isEmpty()) return null;
            pool = new ArrayList<StickerItem>(favourites.values());
        }
        if (pool.size() == 1) return pool.get(0);
        int idx = ThreadLocalRandom.current().nextInt(pool.size());
        StickerItem picked = pool.get(idx);
        if (avoidId != null && avoidId.equals(idOf(picked.stickerBase))) {
            idx = (idx + 1 + ThreadLocalRandom.current().nextInt(pool.size() - 1)) % pool.size();
            picked = pool.get(idx);
        }
        return picked;
    }

    private static String idOf(StickerBase base) {
        if (base == null) return null;
        if (base.id != null) return String.valueOf(base.id);
        StickerImage image = base.image != null ? base.image : base.thumbnail;
        return image == null || image.uri == null ? null : image.uri;
    }

    public static List<String> offered() {
        FavouriteStickers.read();
        synchronized (seenStickers) {
            List<String> out = new ArrayList<String>(favourites.keySet());
            Collections.reverse(out);
            return out;
        }
    }

    public static StickerItem sticker(String id) {
        synchronized (seenStickers) {
            return favourites.get(id);
        }
    }

    // --------------------------------------------------- account & names

    private static synchronized void currentAccount() {
        String uid = Account.liveId();
        if (Objects.equals(uid, conversationAccount)) return;
        conversationAccount = uid;
        service = null;
        cachedReadClass = null;
        cachedReadMethod = null;
        cachedStatusMethod = null;
        cachedStatusClass = null;
        cachedMessageService = null;
        cachedSenderServiceClass = null;
        cachedSenderMethod = null;
        synchronized (asked) { asked.clear(); }
        synchronized (known) { known.clear(); }
        synchronized (friendNames) { friendNames.clear(); }
        synchronized (excluded) { excluded.clear(); }
        if (uid != null) {
            restoreConversations();
            restoreFriendNames();
            restoreExcluded();
        }
    }

    private static String conversationKey() { return "streak_conversations_" + Account.liveId(); }
    private static String namesKey() { return "streak_names_" + Account.liveId(); }
    private static String excludedKey() { return "streak_excluded_" + Account.liveId(); }

    static boolean hasConversations() {
        synchronized (asked) {
            return !asked.isEmpty();
        }
    }

    static boolean hasFriendName(String convId) {
        if (convId == null || convId.length() == 0) return false;
        synchronized (friendNames) {
            String n = friendNames.get(convId);
            return n != null && n.length() > 0;
        }
    }

    private static volatile boolean namesPersistQueued;

    static void rememberFriendNames(Map<String, String> map) {
        if (map == null || map.isEmpty()) return;
        boolean changed = false;
        synchronized (friendNames) {
            for (Map.Entry<String, String> entry : map.entrySet()) {
                String k = entry.getKey();
                String v = entry.getValue();
                if (k == null || k.length() == 0 || v == null || v.length() == 0) continue;
                if (!v.equals(friendNames.get(k))) {
                    if (friendNames.size() >= 200 && !friendNames.containsKey(k)) {
                        friendNames.remove(friendNames.keySet().iterator().next());
                    }
                    friendNames.put(k, v);
                    changed = true;
                }
            }
        }
        if (changed) persistFriendNames();
    }

    public static String friendName(String convId) {
        if (convId == null || convId.length() == 0) return "";
        synchronized (friendNames) {
            String knownName = friendNames.get(convId);
            if (knownName != null && knownName.length() > 0) return knownName;
        }
        int len = convId.length();
        return Local.of("Чат …") + (len <= 6 ? convId : convId.substring(len - 6));
    }

    public static boolean isExcluded(String convId) {
        if (convId == null || convId.length() == 0) return false;
        synchronized (excluded) {
            return excluded.contains(convId);
        }
    }

    public static void setExcluded(String convId, boolean off) {
        if (convId == null || convId.length() == 0) return;
        currentAccount();
        synchronized (excluded) {
            if (off) excluded.add(convId);
            else excluded.remove(convId);
        }
        SharedPreferences p = prefs();
        if (p != null && Account.liveId() != null) {
            org.json.JSONArray arr = new org.json.JSONArray();
            synchronized (excluded) {
                for (String id : excluded) arr.put(id);
            }
            p.edit().putString(excludedKey(), arr.toString()).apply();
        }
    }

    public static int excludedCount() {
        currentAccount();
        synchronized (excluded) {
            return excluded.size();
        }
    }

    private static void persistFriendNames() {
        if (namesPersistQueued) return;
        namesPersistQueued = true;
        MAIN.postDelayed(() -> {
            namesPersistQueued = false;
            SharedPreferences p = prefs();
            if (p == null || Account.liveId() == null) return;
            try {
                org.json.JSONObject obj = new org.json.JSONObject();
                synchronized (friendNames) {
                    for (Map.Entry<String, String> e : friendNames.entrySet()) {
                        obj.put(e.getKey(), e.getValue());
                    }
                }
                p.edit().putString(namesKey(), obj.toString()).apply();
            } catch (Throwable ignored) {
            }
        }, 2000L);
    }

    private static void restoreFriendNames() {
        SharedPreferences p = prefs();
        if (p == null || Account.liveId() == null) return;
        try {
            org.json.JSONObject obj = new org.json.JSONObject(p.getString(namesKey(), "{}"));
            java.util.Iterator<String> keys = obj.keys();
            synchronized (friendNames) {
                while (keys.hasNext() && friendNames.size() < 200) {
                    String k = keys.next();
                    String v = obj.optString(k, "");
                    if (k.length() > 0 && v.length() > 0) friendNames.put(k, v);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static void restoreExcluded() {
        SharedPreferences p = prefs();
        if (p == null || Account.liveId() == null) return;
        try {
            org.json.JSONArray arr = new org.json.JSONArray(p.getString(excludedKey(), "[]"));
            synchronized (excluded) {
                for (int i = 0; i < arr.length(); i++) {
                    String id = arr.optString(i, "");
                    if (id.length() > 0) excluded.add(id);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    // --------------------------------------------------- UI listing & refresh

    public static final class StreakInfo {
        public final String convId;
        public final String name;
        public final String state;
        public final int days;
        public final boolean sentToday;
        public final boolean excluded;

        StreakInfo(String convId, String name, String state, int days, boolean sentToday, boolean excluded) {
            this.convId = convId;
            this.name = name;
            this.state = state;
            this.days = days;
            this.sentToday = sentToday;
            this.excluded = excluded;
        }
    }

    /** Non-blocking when called from main thread; uses DB + cache on background thread. */
    public static List<StreakInfo> listStreaks() {
        currentAccount();
        boolean onMain = Looper.myLooper() == Looper.getMainLooper();
        if (!onMain) NativeStreaks.prepareSync();
        List<String> all = conversations();
        List<StreakInfo> out = new ArrayList<StreakInfo>();
        long now = System.currentTimeMillis();
        IStreakService svc = service;
        for (String id : all) {
            StreakData data;
            synchronized (known) {
                data = known.get(id);
            }
            if (data == null && svc != null) {
                data = onMain ? readStreak(svc, id, true) : ask(id);
                if (data != null && onMain) {
                    synchronized (known) { known.put(id, data); }
                }
            }
            if (data == null || data.streak < SHOWN_FROM) continue;
            String state = statusOf(data);
            if ("EXPIRED".equals(state)) continue;
            boolean sentToday = automaticAttempts(id, now) > 0 || attemptsToday(id, now) > 0;
            out.add(new StreakInfo(id, friendName(id), state == null ? "" : state,
                    data.streak, sentToday, isExcluded(id)));
        }
        Collections.sort(out, (a, b) -> {
            int ra = GREY.equals(a.state) ? 0 : ("ACTIVE".equals(a.state) ? 1 : 2);
            int rb = GREY.equals(b.state) ? 0 : ("ACTIVE".equals(b.state) ? 1 : 2);
            if (ra != rb) return Integer.compare(ra, rb);
            return Integer.compare(b.days, a.days);
        });
        return out;
    }

    private static String snapshotSignature(List<StreakInfo> items) {
        if (items == null || items.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (StreakInfo s : items) {
            sb.append(s.convId).append('|')
                    .append(s.name).append('|')
                    .append(s.state).append('|')
                    .append(s.days).append('|')
                    .append(s.sentToday ? '1' : '0')
                    .append(s.excluded ? '1' : '0').append(';');
        }
        return sb.toString();
    }

    /** Refreshes streak list & friend names off the main thread and notifies UI only if visible data changed. */
    public static void refreshStreaksAsync(final Runnable onUpdated) {
        if (Account.id() == null && Account.liveId() == null) return;
        if (!refreshRunning.compareAndSet(false, true)) return;
        final String before = snapshotSignature(listStreaks());
        Net.away("streaks-ui-refresh", () -> {
            try {
                NativeStreaks.prepareSync();
                currentAccount();
                for (String id : conversations()) {
                    ask(id);
                }
                if (onUpdated != null) {
                    String after = snapshotSignature(listStreaks());
                    if (!before.equals(after)) MAIN.post(onUpdated);
                }
            } catch (Throwable ignored) {
            } finally {
                refreshRunning.set(false);
            }
        });
    }

    private static void recordLastRun(int sent, int total) {
        SharedPreferences p = prefs();
        String uid = Account.liveId();
        if (p == null || uid == null) return;
        p.edit().putLong("streak_last_run_at_" + uid, System.currentTimeMillis())
                .putInt("streak_last_run_sent_" + uid, sent)
                .putInt("streak_last_run_total_" + uid, total)
                .apply();
    }

    public static String lastRunSummary() {
        SharedPreferences p = prefs();
        String uid = Account.liveId();
        if (p == null || uid == null) return null;
        long at = p.getLong("streak_last_run_at_" + uid, 0L);
        if (at <= 0L) return null;
        int sent = p.getInt("streak_last_run_sent_" + uid, 0);
        int total = p.getInt("streak_last_run_total_" + uid, 0);
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(at);
        String timeStr = String.format(Locale.ROOT, "%02d:%02d",
                cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE));
        String when = StreakSchedule.sameDay(System.currentTimeMillis(), at)
                ? Local.of("Сегодня в ") + timeStr
                : String.format(Locale.ROOT, "%02d.%02d ", cal.get(Calendar.DAY_OF_MONTH), cal.get(Calendar.MONTH) + 1)
                        + Local.of("в ") + timeStr;
        return when + " • " + Local.of("отправлено ") + sent + Local.of(" из ") + total;
    }

    // --------------------------------------------------- sticker thumbnails

    public static Bitmap thumbnail(Context context, String id) {
        return thumbnail(context, id, null);
    }

    public static Bitmap thumbnail(Context context, String id, Runnable ready) {
        final String url = urlOf(id);
        if (url == null) return null;
        final Context appCtx = context != null ? context.getApplicationContext() : TikFlow.context();
        synchronized (thumbnails) {
            Bitmap cached = thumbnails.get(id);
            if (cached != null) return cached;
            if (ready != null) {
                List<Runnable> list = waiting.get(id);
                if (list == null) {
                    list = new ArrayList<Runnable>();
                    waiting.put(id, list);
                }
                list.add(ready);
            }
            if (loading.contains(id)) return null;
            Long failed = failures.get(id);
            if (failed != null && System.currentTimeMillis() - failed < 30000L) {
                waiting.remove(id);
                return null;
            }
            loading.add(id);
        }
        final String key = id;
        thumbnailWorkers.execute(() -> {
            Bitmap bitmap = null;
            try {
                byte[] raw = readCachedStickerBytes(appCtx, url);
                if (raw == null) {
                    raw = Net.bytes(url);
                    if (raw != null && raw.length > 0) writeCachedStickerBytes(appCtx, url, raw);
                }
                if (raw != null && raw.length > 0) {
                    BitmapFactory.Options options = new BitmapFactory.Options();
                    options.inJustDecodeBounds = true;
                    BitmapFactory.decodeByteArray(raw, 0, raw.length, options);
                    options.inSampleSize = 1;
                    while (Math.max(options.outWidth, options.outHeight) / options.inSampleSize > 112) {
                        options.inSampleSize *= 2;
                    }
                    options.inJustDecodeBounds = false;
                    bitmap = BitmapFactory.decodeByteArray(raw, 0, raw.length, options);
                }
            } catch (Throwable ignored) {
            }
            List<Runnable> callbacks;
            synchronized (thumbnails) {
                loading.remove(key);
                callbacks = waiting.remove(key);
                if (bitmap != null) {
                    if (thumbnails.size() >= 160) thumbnails.remove(thumbnails.keySet().iterator().next());
                    thumbnails.put(key, bitmap);
                    failures.remove(key);
                } else {
                    if (failures.size() >= 120) failures.remove(failures.keySet().iterator().next());
                    failures.put(key, System.currentTimeMillis());
                }
            }
            if (bitmap != null && callbacks != null) {
                MAIN.post(() -> {
                    for (Runnable callback : callbacks) {
                        try {
                            callback.run();
                        } catch (Throwable e) {
                            Diary.note("sticker preview callback: " + e.getClass().getSimpleName());
                        }
                    }
                });
            }
        });
        return null;
    }

    private static java.io.File stickerCacheFile(Context ctx, String url) {
        if (ctx == null || url == null) return null;
        java.io.File dir = new java.io.File(ctx.getCacheDir(), "tikflow_stickers");
        if (!dir.exists()) dir.mkdirs();
        return new java.io.File(dir, Integer.toHexString(url.hashCode()) + ".bin");
    }

    private static byte[] readCachedStickerBytes(Context ctx, String url) {
        java.io.File file = stickerCacheFile(ctx, url);
        if (file == null || !file.isFile() || file.length() <= 0 || file.length() > 2 * 1024 * 1024) return null;
        try (java.io.FileInputStream in = new java.io.FileInputStream(file)) {
            byte[] data = new byte[(int) file.length()];
            int off = 0;
            while (off < data.length) {
                int r = in.read(data, off, data.length - off);
                if (r < 0) break;
                off += r;
            }
            return off == data.length ? data : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void writeCachedStickerBytes(Context ctx, String url, byte[] raw) {
        java.io.File file = stickerCacheFile(ctx, url);
        if (file == null || raw == null || raw.length == 0) return;
        try (java.io.FileOutputStream out = new java.io.FileOutputStream(file)) {
            out.write(raw);
        } catch (Throwable ignored) {
        }
    }

    private static final ExecutorService thumbnailWorkers = Executors.newFixedThreadPool(3, r -> {
        Thread thread = new Thread(r, "tikflow-sticker-thumbnail");
        thread.setDaemon(true);
        thread.setPriority(Thread.NORM_PRIORITY - 1);
        return thread;
    });
    private static final Map<String, Bitmap> thumbnails = new LinkedHashMap<String, Bitmap>(160, 0.75f, true);
    private static final Set<String> loading = new HashSet<String>();
    private static final Map<String, Long> failures = new LinkedHashMap<String, Long>();
    private static final Map<String, List<Runnable>> waiting = new LinkedHashMap<String, List<Runnable>>();

    private static String urlOf(String id) {
        try {
            StickerItem sticker = sticker(id);
            StickerBase base = sticker == null ? null : sticker.stickerBase;
            if (base == null) return null;
            StickerImage image = base.thumbnail != null ? base.thumbnail : base.image;
            if (image == null || image.urlList == null || image.urlList.isEmpty()) image = base.image;
            if (image == null || image.urlList == null || image.urlList.isEmpty()) return null;
            return String.valueOf(image.urlList.get(0));
        } catch (Throwable ignored) {
            return null;
        }
    }

    // --------------------------------------------------- foreground lifecycle

    public static synchronized void start(Context context) {
        if (started || context == null) return;
        started = true;
        Context app = context.getApplicationContext();
        if (app == null) app = context;
        timerContext = app;
        StreakAlarm.cancelLegacy(app);
        restoreConversations();
        restoreFriendNames();
        restoreExcluded();
        rescheduleForeground();
        if (isEnabled()) {
            final Context target = app;
            NativeStreaks.prepare(() -> scheduleQuickRound(target, 1500L));
            MAIN.post(() -> FavouriteStickers.load(() -> scheduleQuickRound(target, 1000L)));
            scheduleQuickRound(target, 6000L);
        }
    }

    public static void onAppResumed(Context context) {
        if (context == null || !isEnabled()) return;
        final Context app = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        if (timerContext == null) timerContext = app;
        long nowUp = SystemClock.uptimeMillis();
        long nowWall = System.currentTimeMillis();
        synchronized (Streaks.class) {
            if (lastResumedAt != 0L && nowUp - lastResumedAt < 60000L
                    && StreakSchedule.sameDay(nowWall, lastResumedWall)) {
                return;
            }
            lastResumedAt = nowUp;
            lastResumedWall = nowWall;
            retryCount = 0;
        }
        rescheduleForeground();
        NativeStreaks.prepare(() -> scheduleQuickRound(app, 1500L));
        if (!BY_TEXT.equals(mode()) && !hasFavourites()) {
            FavouriteStickers.load(() -> scheduleQuickRound(app, 1000L));
        }
        scheduleQuickRound(app, 2000L);
    }

    static void onScheduleChanged(Context context) {
        resetRetries();
        rescheduleForeground();
        if (context != null && isEnabled()) round(context);
    }

    private static void cancelQuickRound() {
        synchronized (Streaks.class) {
            quickRoundQueued = false;
            quickRoundAt = 0L;
            MAIN.removeCallbacks(quickRoundTask);
        }
    }

    private static synchronized long nextRetryDelay() {
        if (retryCount >= RETRY_DELAYS.length) return -1L;
        return RETRY_DELAYS[retryCount++];
    }

    private static synchronized void resetRetries() {
        retryCount = 0;
    }

    // ------------------------------------------------------------ the round

    public static void round(final Context context) {
        if (context == null || !isEnabled()) return;
        if (!roundRunning.compareAndSet(false, true)) return;
        final Context app = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        Net.away("streaks", () -> {
            boolean shouldRetry = false;
            try {
                shouldRetry = roundWorker(app);
            } catch (Throwable error) {
                Diary.note("streaks round: " + error);
            } finally {
                roundRunning.set(false);
            }
            if (shouldRetry && Watch.here() != null && isEnabled()) {
                long delay = nextRetryDelay();
                if (delay > 0L) scheduleQuickRound(app, delay);
            } else if (!shouldRetry) {
                resetRetries();
            }
        });
    }

    /** Returns true when environment/data isn't ready yet and a short foreground retry is worthwhile. */
    private static boolean roundWorker(final Context context) {
        currentAccount();
        if (Account.liveId() == null) return true;
        NativeStreaks.prepareSync();
        if (!StreakSchedule.due(System.currentTimeMillis(), StreakSchedule.minute())) {
            return false;
        }
        if (!online(context)) {
            Diary.note("streaks: no network -- waiting");
            return true;
        }
        if (!isImSdkReady()) {
            Diary.note("streaks: IM SDK not ready yet -- retrying");
            return true;
        }
        FavouriteStickers.read();
        final boolean byText = BY_TEXT.equals(mode());
        final boolean random = !byText && isRandomSticker();
        final StickerItem sticker = byText ? null : pickSticker(null);
        if (!byText && sticker == null) {
            if (!random && chosen().length() == 0) {
                Diary.note("streaks: nothing to send -- no sticker chosen yet");
                return false;
            }
            Diary.note("streaks: chosen sticker is still loading -- retrying");
            MAIN.post(() -> FavouriteStickers.load(() -> scheduleQuickRound(context, 1000L)));
            return true;
        }

        List<String> all = conversations();
        if (all.isEmpty()) {
            Diary.note("streaks: no conversations discovered yet");
            return true;
        }

        final String owner = Account.liveId();
        final List<String> due = new ArrayList<String>();
        int grey = 0, lit = 0, gone = 0, unknown = 0, already = 0, none = 0;
        boolean again = false;
        long now = System.currentTimeMillis();
        for (String conversation : all) {
            if (isExcluded(conversation)) continue;
            StreakData data = ask(conversation);
            if (data == null) {
                unknown++;
                again = true;
                continue;
            }
            if (data.convId != null && !conversation.equals(data.convId)) {
                unknown++;
                again = true;
                continue;
            }
            if (data.streak < SHOWN_FROM) {
                none++;
                continue;
            }
            String state = statusOf(data);
            if (GREY.equals(state)) {
                grey++;
                if (automaticAttempts(conversation, now) >= MAX_ATTEMPTS) {
                    already++;
                } else {
                    due.add(conversation);
                }
            } else if ("ACTIVE".equals(state)) {
                lit++;
                if (StreakSchedule.minute() >= 0 && !isGreyOnly() && automaticAttempts(conversation, now) == 0) {
                    due.add(conversation);
                }
            } else if (state == null) {
                unknown++;
                again = true;
            } else {
                gone++;
            }
        }
        Diary.note("streaks: " + all.size() + " checked -- " + grey + " grey, "
                + lit + " lit, " + gone + " over, " + none + " no flame, "
                + unknown + " unreadable; " + already + " already sent today, "
                + due.size() + " to send");
        if (due.isEmpty()) return service == null || again;

        boolean failed = false;
        int sent = 0;
        String lastStickerId = null;
        for (String conversation : due) {
            if (!owner.equals(Account.liveId()) || !isEnabled()) return false;
            if (sent > 0) {
                try {
                    Thread.sleep(500L);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
            StickerItem sendSticker = byText ? null : (random ? pickSticker(lastStickerId) : sticker);
            if (!byText && sendSticker == null) {
                failed = true;
                continue;
            }
            if (sendSticker != null) lastStickerId = idOf(sendSticker.stickerBase);
            if (deliver(context, sendSticker, conversation)) {
                rememberAutomatic(conversation);
                sent++;
                Diary.note("streak sent: " + conversation);
            } else {
                Diary.note("streak request failed: " + conversation);
                failed = true;
            }
        }
        if (sent > 0 || failed) {
            recordLastRun(sent, due.size());
        }
        return failed || again;
    }

    private static boolean online(Context c) {
        try {
            if (c == null) return true;
            ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return true;
            if (Build.VERSION.SDK_INT >= 23) {
                Network network = cm.getActiveNetwork();
                if (network == null) return false;
                NetworkCapabilities caps = cm.getNetworkCapabilities(network);
                return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
            }
            NetworkInfo info = cm.getActiveNetworkInfo();
            return info != null && info.isConnected();
        } catch (Throwable ignored) {
            return true;
        }
    }

    private static String statusOf(StreakData data) {
        IStreakService from = service;
        if (from == null || data == null) return null;
        try {
            Class<?> cls = from.getClass();
            Method reader = cachedStatusMethod;
            if (reader == null || cachedStatusClass != cls) {
                for (Method method : cls.getMethods()) {
                    Class<?>[] takes = method.getParameterTypes();
                    if (takes.length != 1) continue;
                    if (!takes[0].isInstance(data)) continue;
                    if (!method.getReturnType().isEnum()) continue;
                    method.setAccessible(true);
                    reader = method;
                    cachedStatusMethod = method;
                    cachedStatusClass = cls;
                    break;
                }
            }
            if (reader == null) {
                Diary.note("streaks: no way to read a status on this release");
                return null;
            }
            Object value = reader.invoke(from, data);
            return value == null ? null : ((Enum<?>) value).name();
        } catch (Throwable error) {
            Diary.note("streaks: status -- " + error);
            return null;
        }
    }

    /** Send the chosen sticker immediately to all existing non-excluded streaks. */
    public static void sendAll(final Context context) {
        currentAccount();
        if (Account.liveId() == null) {
            Screen.say(Text.STREAK_ALL_NONE);
            return;
        }
        if (!online(context)) {
            Screen.say(Local.of("Нет подключения к сети"));
            return;
        }
        if (!allRunning.compareAndSet(false, true)) {
            Screen.say(Text.STREAK_ALL_BUSY);
            return;
        }
        final String owner = Account.liveId();
        final Context app = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        Net.away("streak all", () -> {
            try {
                NativeStreaks.prepareSync();
                FavouriteStickers.read();
                final boolean random = !BY_TEXT.equals(mode()) && isRandomSticker();
                final StickerItem sticker = BY_TEXT.equals(mode()) ? null : pickSticker(null);
                if (sticker == null) {
                    Screen.say(Text.STREAK_ALL_NO_STICKER);
                    return;
                }
                if (!isImSdkReady()) {
                    Screen.say(Local.of("Чат ещё не готов, попробуйте позже"));
                    return;
                }
                final List<String> all = conversations();
                if (all.isEmpty()) {
                    Screen.say(Text.STREAK_ALL_NO_CHATS);
                    return;
                }
                List<String> targets = new ArrayList<String>();
                for (String conversation : all) {
                    if (isExcluded(conversation)) continue;
                    StreakData data = ask(conversation);
                    if (data == null) continue;
                    if (data.convId != null && !conversation.equals(data.convId)) continue;
                    if (data.streak < SHOWN_FROM) continue;
                    String state = statusOf(data);
                    if ("ACTIVE".equals(state) || GREY.equals(state)) targets.add(conversation);
                }
                Diary.note("streak all: " + targets.size() + " streak(s) among " + all.size() + " conversation(s)");
                if (targets.isEmpty()) {
                    Screen.say(Text.STREAK_ALL_NONE);
                    return;
                }
                int sent = 0;
                String lastStickerId = null;
                for (String conversation : targets) {
                    if (!owner.equals(Account.liveId())) break;
                    if (sent > 0) {
                        try { Thread.sleep(550L); } catch (InterruptedException e) { break; }
                    }
                    StickerItem sendSticker = random ? pickSticker(lastStickerId) : sticker;
                    if (sendSticker == null) continue;
                    lastStickerId = idOf(sendSticker.stickerBase);
                    if (send(app, sendSticker, conversation)) {
                        remember(conversation);
                        sent++;
                    } else {
                        Diary.note("streak all: request failed: " + conversation);
                    }
                }
                Screen.say(String.format(Locale.getDefault(), Text.STREAK_ALL_DONE, sent, targets.size()));
            } catch (Throwable error) {
                Diary.note("streak all: " + error);
            } finally {
                allRunning.set(false);
            }
        });
    }

    private static boolean deliver(Context context, StickerItem sticker, String conversation) {
        if (BY_TEXT.equals(mode())) return sendText(context, conversation, text());
        return send(context, sticker, conversation);
    }

    private static boolean sendText(Context context, String conversation, String words) {
        Diary.note("streak text: not available in this build");
        return false;
    }

    private static List<String> conversations() {
        synchronized (asked) {
            List<String> out = new ArrayList<String>(asked.keySet());
            Collections.reverse(out);
            return out;
        }
    }

    private static volatile boolean persistQueued;

    private static void persistConversations() {
        if (persistQueued) return;
        persistQueued = true;
        MAIN.postDelayed(() -> {
            persistQueued = false;
            SharedPreferences p = prefs();
            if (p == null) return;
            org.json.JSONArray saved = new org.json.JSONArray();
            synchronized (asked) {
                for (String id : asked.keySet()) saved.put(id);
            }
            p.edit().putString(conversationKey(), saved.toString()).apply();
        }, 2000L);
    }

    private static void restoreConversations() {
        SharedPreferences p = prefs();
        if (p == null) return;
        try {
            org.json.JSONArray saved = new org.json.JSONArray(p.getString(conversationKey(), "[]"));
            synchronized (asked) {
                for (int i = 0; i < saved.length() && i < 200; i++) {
                    String id = saved.optString(i, "");
                    if (id.length() > 0) asked.put(id, 0L);
                }
            }
        } catch (Throwable error) {
            Diary.note("streaks: saved conversations unreadable: " + error);
        }
    }

    private static StreakData readStreak(IStreakService from, String conversation, boolean fromCacheOnly) {
        if (from == null || conversation == null) return null;
        try {
            Class<?> cls = from.getClass();
            Method m = cachedReadMethod;
            if (m == null || cachedReadClass != cls) {
                try {
                    m = cls.getMethod("LJIJJLI", String.class, boolean.class);
                } catch (NoSuchMethodException e) {
                    m = cls.getMethod("J", String.class, boolean.class);
                }
                m.setAccessible(true);
                cachedReadClass = cls;
                cachedReadMethod = m;
            }
            Object data = m.invoke(from, conversation, fromCacheOnly);
            return data instanceof StreakData ? (StreakData) data : null;
        } catch (Throwable error) {
            Diary.note("streak read: " + error);
            return null;
        }
    }

    private static StreakData ask(String conversation) {
        IStreakService from = service;
        if (from != null) {
            try {
                // false reads memory LruCache + synchronous Room SQLite DB; true only peeks LruCache.
                StreakData data = readStreak(from, conversation, false);
                if (data != null) {
                    synchronized (known) {
                        known.put(conversation, data);
                    }
                    return data;
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static long lastAttempt(String conversation) {
        SharedPreferences prefs = prefs();
        if (prefs == null || conversation == null) return 0;
        return prefs.getLong("streak_attempt_at_" + Account.liveId() + "_" + conversation, 0);
    }

    private static String automaticKey(String conversation) {
        return "streak_schedule_" + Account.liveId() + "_" + StreakSchedule.minute() + "_" + conversation;
    }

    private static long automaticLast(String conversation) {
        if (StreakSchedule.minute() < 0) return lastAttempt(conversation);
        SharedPreferences p = prefs();
        return p == null ? 0 : p.getLong(automaticKey(conversation) + "_at", 0);
    }

    private static int automaticAttempts(String conversation, long now) {
        if (StreakSchedule.minute() < 0) return attemptsToday(conversation, now);
        SharedPreferences p = prefs();
        if (p == null) return MAX_ATTEMPTS;
        if (!StreakSchedule.sameDay(now, automaticLast(conversation))) return 0;
        return p.getInt(automaticKey(conversation) + "_count", 1);
    }

    private static void rememberAutomatic(String conversation) {
        int minute = StreakSchedule.minute();
        if (minute < 0) {
            remember(conversation);
            return;
        }
        SharedPreferences p = prefs();
        if (p == null) return;
        long now = System.currentTimeMillis();
        int count = automaticAttempts(conversation, now) + 1;
        String key = automaticKey(conversation);
        p.edit().putLong(key + "_at", now).putInt(key + "_count", count).apply();
    }

    private static int attemptsToday(String conversation, long now) {
        SharedPreferences prefs = prefs();
        if (prefs == null || conversation == null) return MAX_ATTEMPTS;
        if (!StreakSchedule.sameDay(now, lastAttempt(conversation))) return 0;
        return Math.max(1, prefs.getInt("streak_attempts_" + Account.liveId() + "_" + conversation, 1));
    }

    private static void remember(String conversation) {
        SharedPreferences prefs = prefs();
        if (prefs != null) {
            long now = System.currentTimeMillis();
            int made = attemptsToday(conversation, now) + 1;
            prefs.edit().putLong("streak_attempt_at_" + Account.liveId() + "_" + conversation, now)
                    .putInt("streak_attempts_" + Account.liveId() + "_" + conversation, made).apply();
        }
    }

    // ------------------------------------------------------- the sending

    private static boolean isImSdkReady() {
        if (imSdkCheckUnavailable) return true;
        try {
            if (imProxyGetMethod == null || imSdkKindSocial == null) {
                Class<?> helper = Class.forName("X.06WT");
                Class<?> rub = Class.forName("X.0Rub");
                @SuppressWarnings("unchecked")
                Object kind = Enum.valueOf((Class<Enum>) rub, "TIKTOK_SOCIAL_IM");
                Method get = helper.getMethod("LIZ", rub);
                get.setAccessible(true);
                imProxyGetMethod = get;
                imSdkKindSocial = kind;
            }
            return imProxyGetMethod.invoke(null, imSdkKindSocial) != null;
        } catch (ClassNotFoundException | NoSuchMethodException | IllegalArgumentException missing) {
            imSdkCheckUnavailable = true;
            return true;
        } catch (Throwable ignored) {
            return true;
        }
    }

    public static boolean send(Context context, StickerItem sticker, String conversation) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            return sendOnMain(context, sticker, conversation);
        }
        FutureTask<Boolean> task = new FutureTask<Boolean>(() -> sendOnMain(context, sticker, conversation));
        if (!MAIN.post(task)) return false;
        try {
            return task.get(5, TimeUnit.SECONDS);
        } catch (Exception error) {
            task.cancel(false);
            Diary.note("streak send: main-thread dispatch did not complete: " + error);
            return false;
        }
    }

    private static boolean sendOnMain(Context context, StickerItem sticker, String conversation) {
        try {
            if (!isImSdkReady()) {
                Diary.note("streak send: IM SDK not ready yet");
                return false;
            }
            Object msgService = cachedMessageService;
            if (msgService == null) {
                msgService = messageService();
                cachedMessageService = msgService;
            }
            if (msgService == null) {
                Diary.note("streak send: no sticker service on this release");
                return false;
            }

            Method sender = cachedSenderMethod;
            Object sourceValue = cachedSourceValue;
            Constructor<?> optsCtor = cachedOptionsCtor;
            if (sender == null || cachedSenderServiceClass != msgService.getClass() || sourceValue == null) {
                sender = null;
                sourceValue = null;
                optsCtor = null;
                for (Method method : msgService.getClass().getMethods()) {
                    Class<?>[] signature = method.getParameterTypes();
                    if (signature.length == 13 && method.getReturnType() == void.class
                            && Context.class.isAssignableFrom(signature[0])
                            && (sourceValue = sourceFor(signature[3])) != null
                            && signature[4].isInstance(sticker)
                            && signature[8] == String.class
                            && signature[12] == boolean.class) {
                        if (sender != null) {
                            Diary.note("streak send: ambiguous sender on this release");
                            return false;
                        }
                        sender = method;
                        sender.setAccessible(true);
                        optsCtor = findOptionsCtor(signature[5]);
                    }
                }
                if (sender == null) {
                    Diary.note("streak send: no method taking thirteen arguments on "
                            + msgService.getClass().getName());
                    return false;
                }
                cachedSenderServiceClass = msgService.getClass();
                cachedSenderMethod = sender;
                cachedSourceValue = sourceValue;
                cachedOptionsCtor = optsCtor;
            }

            Class<?>[] types = sender.getParameterTypes();
            Object[] args = new Object[types.length];
            for (int i = 0; i < types.length; i++) {
                if (types[i].isPrimitive()) args[i] = blank(types[i]);
                else if (i == 0) args[i] = context.getApplicationContext();
                else if (i == 3) args[i] = sourceValue;
                else if (i == 4) args[i] = sticker;
                else if (i == 5) args[i] = optsCtor != null ? optsCtor.newInstance(new Object[]{null}) : maybe(types[5]);
                else if (i == 8) args[i] = conversation;
                else args[i] = null;
            }

            sender.invoke(msgService, args);
            Diary.note("streak send: " + sender.getName() + " invoked for " + conversation);
            return true;
        } catch (Throwable error) {
            Throwable why = error instanceof java.lang.reflect.InvocationTargetException
                    && error.getCause() != null ? error.getCause() : error;
            Diary.note("streak send failed: " + why);
            StackTraceElement[] where = why.getStackTrace();
            if (where != null && where.length > 0) Diary.note("   at " + where[0]);
            return false;
        }
    }

    private static Constructor<?> findOptionsCtor(Class<?> type) {
        try {
            for (Constructor<?> made : type.getDeclaredConstructors()) {
                if (made.getParameterTypes().length == 1 && !made.getParameterTypes()[0].isPrimitive()) {
                    made.setAccessible(true);
                    return made;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    public static void describe() {
        Object msgService = messageService();
        if (msgService == null) {
            Diary.note("streak service: not found");
            return;
        }
        Diary.note("streak service: " + msgService.getClass().getName());
        int shown = 0;
        for (Method method : msgService.getClass().getMethods()) {
            Class<?> owner = method.getDeclaringClass();
            if (owner == Object.class) continue;
            StringBuilder line = new StringBuilder(method.getName()).append('(');
            Class<?>[] takes = method.getParameterTypes();
            for (int i = 0; i < takes.length; i++) {
                if (i > 0) line.append(", ");
                line.append(takes[i].getSimpleName());
            }
            line.append(") -> ").append(method.getReturnType().getSimpleName());
            Diary.note("   " + line);
            if (++shown > 40) break;
        }
    }

    private static Object messageService() {
        try {
            Class<?> api = Class.forName("com.ss.android.ugc.aweme.im.sticker.api.IMStickerApi");
            Object instance = null;
            for (Field field : api.getDeclaredFields()) {
                if (!java.lang.reflect.Modifier.isStatic(field.getModifiers())) continue;
                field.setAccessible(true);
                Object holder = field.get(null);
                if (holder == null) continue;
                for (Method method : holder.getClass().getMethods()) {
                    if (method.getParameterTypes().length == 0
                            && api.isAssignableFrom(method.getReturnType())) {
                        method.setAccessible(true);
                        instance = method.invoke(holder);
                        break;
                    }
                }
                if (instance != null) break;
            }
            if (instance == null) return null;

            Method serviceMethod = instance.getClass().getMethod("getImStickerMessageService");
            serviceMethod.setAccessible(true);
            return serviceMethod.invoke(instance);
        } catch (Throwable error) {
            Diary.note("streak service: " + error);
            return null;
        }
    }

    /** 47.2.41 exposes the source as 12qb interface, implemented by 13GH. */
    static Object sourceFor(Class<?> contract) {
        if (!contract.isEnum() && !contract.isInterface()) return null;
        Object source = constant(contract, SOURCE);
        if (source != null) return source;
        try {
            Class<?> nativeSource = Class.forName("X.13GH");
            source = constant(nativeSource, SOURCE);
            return source != null && contract.isInstance(source) ? source : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Object constant(Class<?> type, String name) {
        try {
            @SuppressWarnings({"unchecked", "rawtypes"})
            Object value = Enum.valueOf((Class<Enum>) type.asSubclass(Enum.class), name);
            return value;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Object blank(Class<?> type) {
        if (!type.isPrimitive()) return null;
        if (type == boolean.class) return Boolean.FALSE;
        if (type == int.class) return Integer.valueOf(0);
        if (type == long.class) return Long.valueOf(0);
        return Integer.valueOf(0);
    }

    private static Object maybe(Class<?> type) {
        try {
            for (Constructor<?> made : type.getDeclaredConstructors()) {
                if (made.getParameterTypes().length != 1) continue;
                if (made.getParameterTypes()[0].isPrimitive()) continue;
                made.setAccessible(true);
                return made.newInstance(new Object[]{null});
            }
        } catch (Throwable ignored) {
        }
        return null;
    }
}
