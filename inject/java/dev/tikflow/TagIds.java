package dev.tikflow;

/**
 * Central registry of View.setTag(int, Object) keys so no two subsystems
 * ever collide on the same hardcoded resource-style integer.
 */
final class TagIds {

    private TagIds() {}

    static final int BASE = 0x54460000; // "TF"

    static final int COMMENT_STYLE_WATCH = BASE + 1;
    static final int TESTER_MARK         = BASE + 2;
    static final int OFFLINE_ATTACHED    = BASE + 3;
    static final int OFFLINE_ROW         = BASE + 4;
    static final int PROFILE_SIDEBAR_1   = BASE + 5;
    static final int PROFILE_SIDEBAR_2   = BASE + 6;
    static final int PROFILE_SIDEBAR_3   = BASE + 7;
    static final int WAVY_SEEK_WATCHED   = BASE + 8;
    static final int FEED_RAIL_KNOWN     = BASE + 9;
    static final int SETTINGS_CAPTION    = BASE + 10;
    static final int SETTINGS_INFO       = BASE + 11;
    static final int SETTINGS_ROW_TAG    = BASE + 12;
    static final int SETTINGS_SAVE_TAG   = BASE + 13;
    static final int SETTINGS_FOLDED_TAG = BASE + 14;
    static final int APPEARANCE_LOOKED   = BASE + 15;
    static final int ACCENT_LOOKED       = BASE + 16;
    static final int STICKERS_PLACED     = BASE + 17;
    static final int THEMES_WORE         = BASE + 18;
    static final int THEMES_UNDER        = BASE + 19;
    static final int THEMES_WATCHING     = BASE + 20;
    static final int NAV_BAR_WATCH       = BASE + 21;
}
