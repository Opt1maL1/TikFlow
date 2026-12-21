package dev.tikflow;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Central cached SharedPreferences store for hot-path hooks.
 * Keeps an in-memory ConcurrentHashMap mirror updated via OnSharedPreferenceChangeListener
 * so bytecode hooks never hit getSharedPreferences() on every frame or model read.
 */
final class Prefs {

    private static final Object NULL_SENTINEL = new Object();
    private static final ConcurrentHashMap<String, Store> STORES = new ConcurrentHashMap<>();

    private Prefs() {}

    static final class Store {
        final SharedPreferences sp;
        final ConcurrentHashMap<String, Object> cache = new ConcurrentHashMap<>();
        @SuppressWarnings("FieldCanBeLocal")
        private final SharedPreferences.OnSharedPreferenceChangeListener listener;

        Store(SharedPreferences sp) {
            this.sp = sp;
            try {
                Map<String, ?> all = sp.getAll();
                if (all != null) {
                    for (Map.Entry<String, ?> e : all.entrySet()) {
                        cache.put(e.getKey(), e.getValue() == null ? NULL_SENTINEL : e.getValue());
                    }
                }
            } catch (Throwable ignored) {
            }
            this.listener = (prefs, key) -> {
                if (key == null) {
                    cache.clear();
                    return;
                }
                try {
                    Map<String, ?> all = prefs.getAll();
                    Object val = all == null ? null : all.get(key);
                    cache.put(key, val == null ? NULL_SENTINEL : val);
                } catch (Throwable ignored) {
                    cache.remove(key);
                }
            };
            try {
                sp.registerOnSharedPreferenceChangeListener(this.listener);
            } catch (Throwable ignored) {
            }
        }

        boolean bool(String key, boolean def) {
            Object v = cache.get(key);
            if (v instanceof Boolean) return (Boolean) v;
            if (v == NULL_SENTINEL) return def;
            try {
                boolean actual = sp.getBoolean(key, def);
                cache.putIfAbsent(key, actual);
                return actual;
            } catch (Throwable ignored) {
                return def;
            }
        }

        int integer(String key, int def) {
            Object v = cache.get(key);
            if (v instanceof Integer) return (Integer) v;
            if (v == NULL_SENTINEL) return def;
            try {
                int actual = sp.getInt(key, def);
                cache.putIfAbsent(key, actual);
                return actual;
            } catch (Throwable ignored) {
                return def;
            }
        }

        long longVal(String key, long def) {
            Object v = cache.get(key);
            if (v instanceof Long) return (Long) v;
            if (v == NULL_SENTINEL) return def;
            try {
                long actual = sp.getLong(key, def);
                cache.putIfAbsent(key, actual);
                return actual;
            } catch (Throwable ignored) {
                return def;
            }
        }

        float floatVal(String key, float def) {
            Object v = cache.get(key);
            if (v instanceof Float) return (Float) v;
            if (v == NULL_SENTINEL) return def;
            try {
                float actual = sp.getFloat(key, def);
                cache.putIfAbsent(key, actual);
                return actual;
            } catch (Throwable ignored) {
                return def;
            }
        }

        String str(String key, String def) {
            Object v = cache.get(key);
            if (v instanceof String) return (String) v;
            if (v == NULL_SENTINEL) return def;
            try {
                String actual = sp.getString(key, def);
                cache.putIfAbsent(key, actual == null ? NULL_SENTINEL : actual);
                return actual;
            } catch (Throwable ignored) {
                return def;
            }
        }

        void putBool(String key, boolean val) {
            cache.put(key, val);
            sp.edit().putBoolean(key, val).apply();
        }

        void putInt(String key, int val) {
            cache.put(key, val);
            sp.edit().putInt(key, val).apply();
        }

        void putLong(String key, long val) {
            cache.put(key, val);
            sp.edit().putLong(key, val).apply();
        }

        void putFloat(String key, float val) {
            cache.put(key, val);
            sp.edit().putFloat(key, val).apply();
        }

        void putStr(String key, String val) {
            cache.put(key, val == null ? NULL_SENTINEL : val);
            sp.edit().putString(key, val).apply();
        }

        void remove(String key) {
            cache.put(key, NULL_SENTINEL);
            sp.edit().remove(key).apply();
        }

        void invalidate() {
            cache.clear();
        }
    }

    static Store store(String name) {
        Store s = STORES.get(name);
        if (s != null) return s;
        Context c = TikFlow.context();
        if (c == null) return null;
        try {
            SharedPreferences sp = c.getSharedPreferences(name, Context.MODE_PRIVATE);
            if (sp == null) return null;
            return STORES.computeIfAbsent(name, k -> new Store(sp));
        } catch (Throwable ignored) {
            return null;
        }
    }

    static Store main() {
        return store(TikFlow.PREFS);
    }

    static boolean bool(String key, boolean def) {
        Store s = main();
        return s == null ? def : s.bool(key, def);
    }

    static int integer(String key, int def) {
        Store s = main();
        return s == null ? def : s.integer(key, def);
    }

    static String str(String key, String def) {
        Store s = main();
        return s == null ? def : s.str(key, def);
    }

    static void invalidateAll() {
        for (Store s : STORES.values()) s.invalidate();
    }
}
