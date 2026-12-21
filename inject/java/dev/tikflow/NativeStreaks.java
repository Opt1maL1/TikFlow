package dev.tikflow;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import com.ss.android.ugc.aweme.IAccountUserService;
import com.ss.android.ugc.aweme.im.streak.api.IStreakService;
import com.ss.android.ugc.aweme.im.streak.api.StreakData;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/** Audited entry points in TikTok 47.2.41: singleton, live observer, Room DB & friend conversation IDs. */
final class NativeStreaks {

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Object DISCOVER_LOCK = new Object();
    private static final AtomicBoolean DISCOVER_QUEUED = new AtomicBoolean();

    private static final long SERVICE_THROTTLE_MS = 2000L;
    private static final long DISCOVER_TTL_MS = 300000L;
    private static final long EMPTY_RETRY_TTL_MS = 15000L;

    private static volatile String lastAccount;
    private static volatile long lastServiceAt;
    private static volatile String initedAccount;
    private static volatile String discoveredAccount;
    private static volatile long lastDiscoverAt;

    /** Strong references required because TikTok's StreakDataManager holds listeners in a WeakHashMap. */
    private static volatile Object streakObserver;
    private static volatile IStreakService observedService;

    private NativeStreaks() {}

    static void prepare() {
        prepare(null);
    }

    static void prepare(final Runnable onDiscovered) {
        final String uid = resolveUid();
        if (uid == null) return;
        final IStreakService service = acquireService(uid);
        if (service == null) return;
        if (!shouldDiscover(uid)) return;
        if (DISCOVER_QUEUED.compareAndSet(false, true)) {
            Net.away("streak discovery", () -> {
                try {
                    boolean found = discoverNow(uid, service);
                    if (found && onDiscovered != null) MAIN.post(onDiscovered);
                } finally {
                    DISCOVER_QUEUED.set(false);
                }
            });
        }
    }

    /** Synchronous preparation for callers already running on a background thread. */
    static void prepareSync() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            prepare(null);
            return;
        }
        String uid = resolveUid();
        if (uid == null) return;
        IStreakService service = acquireService(uid);
        if (service == null) return;
        if (shouldDiscover(uid)) {
            discoverNow(uid, service);
        }
    }

    private static String resolveUid() {
        if (Account.liveId() == null) {
            try {
                Class<?> cls = Compat.findClass("streaks", "X.14EI");
                Method m = cls == null ? null : Reflect.method(cls, "LJFF");
                Object userService = m == null ? null : m.invoke(null);
                if (userService instanceof IAccountUserService) {
                    Account.getCurUserId((IAccountUserService) userService);
                }
            } catch (Throwable ignored) {
            }
        }
        return Account.liveId();
    }

    private static synchronized IStreakService acquireService(final String uid) {
        long now = SystemClock.uptimeMillis();
        IStreakService service = Streaks.currentService();
        if (service != null && uid.equals(lastAccount) && now - lastServiceAt < SERVICE_THROTTLE_MS) {
            return service;
        }
        lastAccount = uid;
        lastServiceAt = now;
        try {
            Class<?> svcClass = Compat.findClass("streaks", "X.06p9");
            Method getter = svcClass == null ? null : Reflect.method(svcClass, "LIZ");
            Object nativeService = getter == null ? null : getter.invoke(null);
            if (!(nativeService instanceof IStreakService)) return null;
            service = (IStreakService) nativeService;
            Streaks.attachService(service);
            if (!uid.equals(initedAccount)) {
                initedAccount = uid;
                final IStreakService target = service;
                MAIN.post(() -> {
                    if (!uid.equals(Account.liveId())) return;
                    try {
                        Method init = Reflect.method(target.getClass(), "LIZLLL");
                        if (init != null) init.invoke(target);
                    } catch (Throwable e) {
                        Diary.note("streak native init: " + e.getClass().getSimpleName());
                    }
                });
            }
            registerObserver(service);
            return service;
        } catch (Throwable e) {
            Diary.note("streak native discovery: " + e.getClass().getSimpleName());
            return service;
        }
    }

    private static void registerObserver(IStreakService service) {
        if (service == null || service == observedService) return;
        try {
            Class<?> obsIface = Compat.findClass("streaks", "X.06oE");
            if (obsIface == null) return;
            Method reg = Reflect.method(service.getClass(), "LJIILIIL", obsIface);
            if (reg == null) return;
            Object proxy = Proxy.newProxyInstance(
                    obsIface.getClassLoader(),
                    new Class<?>[] {obsIface},
                    (p, method, args) -> {
                        String name = method.getName();
                        if ("equals".equals(name) && args != null && args.length == 1) return p == args[0];
                        if ("hashCode".equals(name) && (args == null || args.length == 0)) return System.identityHashCode(p);
                        if ("toString".equals(name) && (args == null || args.length == 0)) return "TikFlowStreakObserver";
                        if (args != null && args.length == 2 && args[1] instanceof String
                                && (args[0] == null || args[0] instanceof StreakData)) {
                            Streaks.onNativeStreakUpdate((String) args[1], (StreakData) args[0]);
                        }
                        return null;
                    });
            reg.invoke(service, proxy);
            streakObserver = proxy;
            observedService = service;
        } catch (Throwable e) {
            Diary.note("streak observer: " + e.getClass().getSimpleName());
        }
    }

    private static boolean shouldDiscover(String uid) {
        long now = SystemClock.uptimeMillis();
        if (!uid.equals(discoveredAccount)) return true;
        long ttl = Streaks.hasConversations() ? DISCOVER_TTL_MS : EMPTY_RETRY_TTL_MS;
        return now - lastDiscoverAt >= ttl;
    }

    private static boolean discoverNow(String uid, IStreakService service) {
        synchronized (DISCOVER_LOCK) {
            if (!uid.equals(Account.liveId()) || !shouldDiscover(uid)) return false;
            discoveredAccount = uid;
            lastDiscoverAt = SystemClock.uptimeMillis();

            Set<String> foundIds = new LinkedHashSet<String>();
            Map<String, String> names = new LinkedHashMap<String, String>();

            Class<?> contactApiClass = Compat.findClass("streaks", "X.06bA");
            Method apiGetter = contactApiClass == null ? null : Reflect.method(contactApiClass, "LIZ");
            Object api = null;
            try {
                api = apiGetter == null ? null : apiGetter.invoke(null);
            } catch (Throwable e) {
                Diary.note("streak contact api: " + e.getClass().getSimpleName());
            }

            Class<?> convClass = Compat.findClass("streaks", "X.06WN");
            Method convFromUid = convClass == null ? null : Reflect.method(convClass, "LJ", String.class);
            Method uidFromConv = convClass == null ? null : Reflect.method(convClass, "LJII", String.class);

            // Source A: TikTok's native Room DB table USER_INTERACTION (already synced streaks).
            if (api != null) {
                try {
                    Method repoGetter = Reflect.method(api.getClass(), "LIZIZ");
                    Object repo = repoGetter == null ? null : repoGetter.invoke(api);
                    Class<?> targetEnumClass = Compat.findClass("streaks", "X.06nR");
                    if (repo != null && targetEnumClass != null) {
                        @SuppressWarnings("unchecked")
                        Enum<?> targetUser = Enum.valueOf((Class<Enum>) targetEnumClass, "USER");
                        @SuppressWarnings("unchecked")
                        Enum<?> targetConv = Enum.valueOf((Class<Enum>) targetEnumClass, "CONVERSATION");
                        int bizType = 1;
                        try {
                            Class<?> bizClass = Compat.findClass("streaks", "X.06uS");
                            if (bizClass != null) {
                                @SuppressWarnings("unchecked")
                                Object streakConst = Enum.valueOf((Class<Enum>) bizClass, "STREAK");
                                Object val = Reflect.call(streakConst, "getValue");
                                if (val instanceof Number) bizType = ((Number) val).intValue();
                            }
                        } catch (Throwable ignored) {
                        }
                        Method query = Reflect.method(repo.getClass(), "LIZJ", int.class, List.class);
                        Object records = query == null ? null : query.invoke(repo, bizType, Arrays.asList(targetUser, targetConv));
                        if (records instanceof List) {
                            String convSuffix = ":" + uid;
                            for (Object rec : (List<?>) records) {
                                if (rec == null) continue;
                                String id = NativeRead.string(NativeRead.field(rec, "id"));
                                if (id.length() == 0) continue;
                                Object tType = NativeRead.field(rec, "targetType");
                                String convId;
                                if (targetConv.equals(tType)) {
                                    convId = id.endsWith(convSuffix) ? id.substring(0, id.length() - convSuffix.length()) : id;
                                } else if (digits(id) && convFromUid != null) {
                                    Object c = convFromUid.invoke(null, id);
                                    convId = c instanceof String ? (String) c : "";
                                } else {
                                    convId = id;
                                }
                                if (convId.length() > 0) foundIds.add(convId);
                            }
                        }
                    }
                } catch (Throwable e) {
                    Diary.note("streak room query: " + e.getClass().getSimpleName());
                }
            }

            // Source B: Friends list + display name resolution via IM contacts service.
            Object contacts = null;
            if (api != null) {
                try {
                    Method contactsGetter = Reflect.method(api.getClass(), "LJ");
                    contacts = contactsGetter == null ? null : contactsGetter.invoke(api);
                    if (contacts != null) {
                        Method allFriends = Reflect.method(contacts.getClass(), "getAllFriends");
                        Object list = allFriends == null ? null : allFriends.invoke(contacts);
                        if (list instanceof List && convFromUid != null) {
                            collectUsers((List<?>) list, uid, convFromUid, foundIds, names);
                        }
                    }
                } catch (Throwable e) {
                    Diary.note("streak friend list: " + e.getClass().getSimpleName());
                }
            }

            // Fill missing display names for Room-discovered DM conversations.
            if (contacts != null && uidFromConv != null && !foundIds.isEmpty()) {
                Method getUser = Reflect.method(contacts.getClass(), "LJIIIIZZ", String.class, String.class);
                if (getUser != null) {
                    for (String convId : foundIds) {
                        if (!uid.equals(Account.liveId())) return false;
                        if (names.containsKey(convId) || Streaks.hasFriendName(convId)) continue;
                        try {
                            Object rawUid = uidFromConv.invoke(null, convId);
                            long peerUid = rawUid instanceof Number ? ((Number) rawUid).longValue() : 0L;
                            if (peerUid <= 0L) continue;
                            String peer = String.valueOf(peerUid);
                            if (peer.equals(uid)) continue;
                            Object user = getUser.invoke(contacts, peer, null);
                            String display = displayNameOf(user, peer);
                            if (display.length() > 0) names.put(convId, display);
                        } catch (Throwable ignored) {
                        }
                    }
                }
            }

            if (!uid.equals(Account.liveId())) return false;
            if (!names.isEmpty()) Streaks.rememberFriendNames(names);
            if (!foundIds.isEmpty()) {
                Streaks.discoverBatch(service, new ArrayList<String>(foundIds));
                return true;
            }
            return false;
        }
    }

    /** An account id: up to 24 digits without regex allocation. */
    private static boolean digits(String s) {
        if (s == null || s.isEmpty() || s.length() > 24) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < '0' || c > '9') return false;
        }
        return true;
    }

    private static String displayNameOf(Object user, String fallback) {
        if (user == null) return "";
        String nick = NativeRead.string(NativeRead.get(user, "getNickName"));
        if (nick.isEmpty()) nick = NativeRead.string(NativeRead.get(user, "getNickname"));
        String handle = NativeRead.string(NativeRead.get(user, "getUniqueId"));
        if (!nick.isEmpty()) {
            return !handle.isEmpty() && !handle.equals(nick) ? nick + " (@" + handle + ")" : nick;
        }
        if (!handle.isEmpty()) return "@" + handle;
        return fallback == null ? "" : fallback;
    }

    private static void collectUsers(List<?> users, String uid, Method convert,
                                     Set<String> foundIds, Map<String, String> names) {
        for (Object user : users) {
            if (!uid.equals(Account.liveId())) return;
            String friend = NativeRead.uid(user);
            if (!digits(friend) || friend.equals(uid)) continue;
            try {
                Object id = convert.invoke(null, friend);
                if (id instanceof String && !((String) id).isEmpty()) {
                    String convId = (String) id;
                    foundIds.add(convId);
                    String display = displayNameOf(user, friend);
                    if (!display.isEmpty()) names.put(convId, display);
                }
            } catch (Throwable ignored) {
            }
        }
    }

    /** Legacy entry point invoked from SocialLibrary when loading paginated friends. */
    static void friends(List<?> users, String uid) {
        if (users == null || users.isEmpty() || uid == null || !uid.equals(Account.liveId())) return;
        try {
            Class<?> svcClass = Compat.findClass("streaks", "X.06p9");
            Method svcGetter = svcClass == null ? null : Reflect.method(svcClass, "LIZ");
            Object value = svcGetter == null ? null : svcGetter.invoke(null);
            if (!(value instanceof IStreakService)) return;
            Class<?> convClass = Compat.findClass("streaks", "X.06WN");
            Method convert = convClass == null ? null : Reflect.method(convClass, "LJ", String.class);
            if (convert == null) return;
            IStreakService service = (IStreakService) value;
            Set<String> found = new LinkedHashSet<String>();
            Map<String, String> names = new LinkedHashMap<String, String>();
            collectUsers(users, uid, convert, found, names);
            if (!names.isEmpty()) Streaks.rememberFriendNames(names);
            if (!found.isEmpty()) Streaks.discoverBatch(service, new ArrayList<String>(found));
        } catch (Throwable e) {
            Diary.note("streak friend discovery: " + e.getClass().getSimpleName());
        }
    }
}
