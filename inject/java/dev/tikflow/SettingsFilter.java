package dev.tikflow;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Filters unwanted entries out of TikTok's native Compose settings groups
 * and drops orphaned section headers if an entire group becomes empty.
 */
public final class SettingsFilter {

    private static final Set<String> HIDDEN_TAGS = new HashSet<>(Arrays.asList(
            "live",
            "family_pairing",
            "share_profile",
            "audience control",
            "live_wallpaper",
            "privacy_center_settings",
            "privacy_checkup_settings",
            "about_settings",
            "policy_update",
            "setting_ads",
            "my_wallet",
            "order_center",
            "my_qr_code",
            "tiktok_plus_benefits",
            "referral_invite_friends",
            "check_update"
    ));

    private static final Set<String> HIDDEN_NAMES = new HashSet<>(Arrays.asList(
            "LIVE_SETTINGS",
            "FAMILY_PAIRING",
            "SHARE_PROFILE",
            "AUDIENCE_CONTROL",
            "LOCAL_LIVE_WALLPAPER",
            "PRIVACY_CENTER",
            "PRIVACY_CHECKUP",
            "ABOUT",
            "POLICY_UPDATE",
            "ADS_SETTINGS",
            "WALLET",
            "ORDERS",
            "QRCODE",
            "TIKTOK_PLUS",
            "REFERRAL_INVITE_FRIENDS",
            "CHECK_UPDATE"
    ));

    private static final Method NO_METHOD;

    static {
        Method sentinel = null;
        try {
            sentinel = Object.class.getMethod("toString");
        } catch (Throwable ignored) {
        }
        NO_METHOD = sentinel;
    }

    private static final ConcurrentHashMap<Class<?>, Method> TAG_METHODS =
            new ConcurrentHashMap<>();

    private SettingsFilter() {}

    public static List<?> filter(List<?> items) {
        if (items == null || items.isEmpty()) {
            return items;
        }
        try {
            ArrayList<Object> filtered = new ArrayList<>(items.size());
            for (Object item : items) {
                if (item == null || isHidden(item)) {
                    continue;
                }
                filtered.add(item);
            }
            if (filtered.size() == 1 && isSectionHeader(filtered.get(0))) {
                return Collections.emptyList();
            }
            return filtered;
        } catch (Throwable ignored) {
            return items;
        }
    }

    private static boolean isHidden(Object item) {
        String tag = readTag(item);
        if (tag != null && HIDDEN_TAGS.contains(tag)) {
            return true;
        }
        if (item instanceof Enum<?>) {
            return HIDDEN_NAMES.contains(((Enum<?>) item).name());
        }
        return false;
    }

    private static boolean isSectionHeader(Object item) {
        if (item == null) {
            return false;
        }
        String tag = readTag(item);
        if (tag != null && tag.endsWith("_group")) {
            return true;
        }
        return item instanceof Enum<?> && "SECTION_HEADER".equals(((Enum<?>) item).name());
    }

    private static String readTag(Object item) {
        try {
            Class<?> cls = item.getClass();
            Method method = TAG_METHODS.get(cls);
            if (method == null) {
                try {
                    method = cls.getMethod("getTag");
                    method.setAccessible(true);
                } catch (Throwable ignored) {
                    method = NO_METHOD;
                }
                if (method != null) {
                    TAG_METHODS.putIfAbsent(cls, method);
                }
            }
            if (method == null || method == NO_METHOD) {
                return null;
            }
            Object result = method.invoke(item);
            return result instanceof String ? (String) result : null;
        } catch (Throwable ignored) {
            return null;
        }
    }
}
