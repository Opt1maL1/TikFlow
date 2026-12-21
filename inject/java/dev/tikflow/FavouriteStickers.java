package dev.tikflow;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** TikTok 47.2.41 repository calls, audited against BasicFavouriteStickerPageCell. */
final class FavouriteStickers {

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final List<Runnable> waiters = new ArrayList<Runnable>();

    private static long lastRead, lastLoad;
    private static String account;
    private static Object repository;
    private static int generation;
    private static boolean loadingActive;

    private static volatile Class<?> cachedRepoType;
    private static volatile Method repoGetter;
    private static volatile Class<?> cachedRepoInstanceClass;
    private static volatile Method flowMethod;
    private static volatile Method refreshMethod;
    private static volatile Class<?> cachedFlowClass;
    private static volatile Method valueMethod;
    private static volatile Class<?> cachedStateClass;
    private static volatile Method unwrapMethod;

    private FavouriteStickers() {}

    static synchronized boolean read() {
        String uid = Account.liveId();
        if (uid == null) return false;
        if (!uid.equals(account)) {
            account = uid;
            repository = null;
            lastRead = 0L;
            lastLoad = 0L;
            generation++;
            loadingActive = false;
            waiters.clear();
            Streaks.clearStickers();
        }
        long now = SystemClock.uptimeMillis();
        if (now - lastRead < 300L) return false;
        lastRead = now;
        try {
            if (repository == null) {
                Class<?> repoType = Compat.findClass("stickers", "X.1HIS");
                if (repoType == null) return false;
                Method getter = repoGetter;
                if (getter == null || cachedRepoType != repoType) {
                    getter = repoType.getMethod("LLLLLZIL");
                    getter.setAccessible(true);
                    cachedRepoType = repoType;
                    repoGetter = getter;
                }
                repository = getter.invoke(null);
            }
            return readRepository(repository);
        } catch (Throwable ignored) {
            return false;
        }
    }

    static boolean readRepository(Object repo) throws Exception {
        if (repo == null) return false;
        Class<?> repoCls = repo.getClass();
        Method get = flowMethod;
        if (get == null || cachedRepoInstanceClass != repoCls) {
            get = repoCls.getMethod("getFavouriteStickersFlow");
            get.setAccessible(true);
            flowMethod = get;
            Method ref = null;
            try {
                ref = repoCls.getMethod("refreshFavouriteStickers", boolean.class, boolean.class, String.class);
                ref.setAccessible(true);
            } catch (Throwable ignored) {
            }
            refreshMethod = ref;
            cachedRepoInstanceClass = repoCls;
        }
        Object flow = get.invoke(repo);
        if (flow == null) return false;

        Class<?> flowCls = flow.getClass();
        Method current = valueMethod;
        if (current == null || cachedFlowClass != flowCls) {
            current = flowCls.getMethod("getValue");
            current.setAccessible(true);
            cachedFlowClass = flowCls;
            valueMethod = current;
        }
        Object state = current.invoke(flow);
        if (state == null) return false;

        // The native flow holds 0IJO<List<StickerItem>>, not a bare List.
        Object items = state;
        if (!(items instanceof List)) {
            Class<?> stateCls = state.getClass();
            Method unwrap = unwrapMethod;
            if (unwrap == null || cachedStateClass != stateCls) {
                unwrap = stateCls.getMethod("LIZ");
                unwrap.setAccessible(true);
                cachedStateClass = stateCls;
                unwrapMethod = unwrap;
            }
            items = unwrap.invoke(state);
        }
        if (!(items instanceof List)) return false;
        return Streaks.replaceFavourites((List<?>) items);
    }

    static void load(Runnable ready) {
        read();
        final int token;
        final Object repo;
        boolean fireReadyNow = false;
        synchronized (FavouriteStickers.class) {
            boolean hasFav = Streaks.hasFavourites();
            long now = SystemClock.uptimeMillis();
            if (hasFav) {
                fireReadyNow = ready != null;
                if (now - lastLoad < 60000L || repository == null || loadingActive) {
                    if (fireReadyNow) MAIN.post(ready);
                    return;
                }
            } else if (ready != null && !waiters.contains(ready) && waiters.size() < 24) {
                waiters.add(ready);
            }
            if (fireReadyNow) MAIN.post(ready);
            if (repository == null) return;
            if (loadingActive && now - lastLoad < 15000L) return;
            if (!hasFav && now - lastLoad < 15000L) return;
            lastLoad = now;
            loadingActive = true;
            token = generation;
            repo = repository;
        }

        try {
            Method refresh = refreshMethod;
            if (refresh == null || cachedRepoInstanceClass != repo.getClass()) {
                refresh = repo.getClass().getMethod("refreshFavouriteStickers",
                        boolean.class, boolean.class, String.class);
                refresh.setAccessible(true);
                refreshMethod = refresh;
            }
            refresh.invoke(repo, false, false, "tikflow_settings");
        } catch (Throwable ignored) {
            synchronized (FavouriteStickers.class) {
                loadingActive = false;
                waiters.clear();
            }
            return;
        }

        MAIN.postDelayed(new Runnable() {
            int tries;

            @Override
            public void run() {
                synchronized (FavouriteStickers.class) {
                    if (token != generation || !Objects.equals(account, Account.liveId())) {
                        loadingActive = false;
                        return;
                    }
                }
                boolean changed = false;
                try {
                    changed = readRepository(repo);
                } catch (Throwable ignored) {
                }
                boolean hasNow = Streaks.hasFavourites();
                List<Runnable> toNotify = null;
                boolean stop = false;
                synchronized (FavouriteStickers.class) {
                    if (token != generation || !Objects.equals(account, Account.liveId())) {
                        loadingActive = false;
                        return;
                    }
                    if ((changed || hasNow) && !waiters.isEmpty()) {
                        toNotify = new ArrayList<Runnable>(waiters);
                        waiters.clear();
                    }
                    if (hasNow || ++tries >= 16) {
                        loadingActive = false;
                        if (!hasNow) waiters.clear();
                        stop = true;
                    }
                }
                if (toNotify != null) {
                    for (Runnable callback : toNotify) {
                        try {
                            callback.run();
                        } catch (Throwable ignored) {
                        }
                    }
                }
                if (!stop) MAIN.postDelayed(this, 500L);
            }
        }, 500L);
    }
}
