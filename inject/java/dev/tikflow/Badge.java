package dev.tikflow;

import android.widget.EditText;
import android.widget.TextView;

import com.ss.android.ugc.aweme.profile.model.User;
import com.ss.android.ugc.profile.platform.base.data.UserProfileInfo;

/**
 * Hooks around nickname getters and TextView.setText for chat folder uid
 * indexing and share-sheet folder naming.
 */
public final class Badge {

    private Badge() {}

    public static String getNickname(User user) {
        if (user == null) return null;
        return user.getNickname();
    }

    public static String nickname(User user) {
        if (user == null) return null;
        return user.nickname;
    }

    public static String getNickname(UserProfileInfo user) {
        if (user == null) return null;
        return user.getNickname();
    }

    public static String getDisplayName(Object contact) {
        return chatName(contact, "getDisplayName");
    }

    public static String getNickName(Object contact) {
        return chatName(contact, "getNickName");
    }

    private static String chatName(Object contact, String method) {
        if (contact == null) return null;
        String name = null;
        try {
            Object said = Reflect.call(contact, method);
            name = said instanceof String ? (String) said : null;
            Object uid = Reflect.call(contact, "getUid");
            if (name == null || !(uid instanceof String)) return name;
            String id = (String) uid;
            if (!isDigits(id)) return name;
            ChatFolders.seen(name, id);
            return name;
        } catch (Throwable ignored) {
            return name;
        }
    }

    private static boolean isDigits(String s) {
        int len = s.length();
        if (len == 0 || len > 24) return false;
        for (int i = 0; i < len; i++) {
            char c = s.charAt(i);
            if (c < '0' || c > '9') return false;
        }
        return true;
    }

    public static void setText(TextView view, CharSequence text) {
        if (text != null && !(view instanceof EditText)) {
            ShareFolders.named(view);
        }
        view.setText(text);
    }

    public static void setText(TextView view, CharSequence text, TextView.BufferType type) {
        if (text != null && !(view instanceof EditText)) {
            ShareFolders.named(view);
        }
        view.setText(text, type);
    }
}
