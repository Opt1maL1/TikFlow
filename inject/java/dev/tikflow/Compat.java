package dev.tikflow;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Runtime compatibility gate for obfuscated TikTok classes (X.*).
 *
 * Keeps missing obfuscated classes from spamming repeated lookups or crashing
 * optional features across TikTok updates, and exposes missing lookups in
 * Diagnostics.
 */
public final class Compat {

    private static final Object MISSING_SENTINEL = new Object();
    private static final ConcurrentHashMap<String, Object> CACHE = new ConcurrentHashMap<>();
    private static final Map<String, Set<String>> SKIPPED = new ConcurrentHashMap<>();

    private Compat() {}

    /** Redirect Google OneTap / CredentialManager to classic Google -> google_web browser OAuth. */
    public static String authPlatform(String platform) {
        return "google_onetap".equals(platform) ? "google" : platform;
    }

    static Class<?> findClass(String feature, String name) {
        return findClass(feature, name, Compat.class.getClassLoader());
    }

    static Class<?> findClass(String feature, String name, ClassLoader loader) {
        if (name == null || name.isEmpty()) return null;
        String key = (loader == null ? "boot" : String.valueOf(System.identityHashCode(loader))) + ":" + name;
        Object cached = CACHE.get(key);
        if (cached == MISSING_SENTINEL) {
            noteMissing(feature, name);
            return null;
        }
        if (cached instanceof Class<?>) {
            return (Class<?>) cached;
        }
        try {
            Class<?> found = loader != null ? Class.forName(name, false, loader) : Class.forName(name);
            CACHE.put(key, found);
            return found;
        } catch (Throwable error) {
            CACHE.put(key, MISSING_SENTINEL);
            noteMissing(feature, name);
            try {
                Diary.note("compat missing [" + (feature == null ? "?" : feature) + "] " + name + ": " + error.getClass().getSimpleName());
            } catch (Throwable ignored) {
            }
            return null;
        }
    }

    static boolean hasAll(String feature, String... names) {
        if (names == null) return true;
        for (String name : names) {
            if (findClass(feature, name) == null) return false;
        }
        return true;
    }

    static String report() {
        if (SKIPPED.isEmpty()) return "ok";
        StringBuilder out = new StringBuilder();
        for (Map.Entry<String, Set<String>> entry : SKIPPED.entrySet()) {
            if (out.length() > 0) out.append("; ");
            out.append(entry.getKey()).append(": ").append(String.join(",", entry.getValue()));
        }
        return out.toString();
    }

    static void resetForTest() {
        CACHE.clear();
        SKIPPED.clear();
    }

    private static void noteMissing(String feature, String name) {
        String key = (feature == null || feature.isEmpty()) ? "runtime" : feature;
        Set<String> set = SKIPPED.get(key);
        if (set == null) {
            Set<String> created = Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());
            Set<String> existing = SKIPPED.putIfAbsent(key, created);
            set = existing != null ? existing : created;
        }
        set.add(name);
    }
}
