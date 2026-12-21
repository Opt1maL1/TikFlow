package dev.tikflow;

import java.util.ArrayList;
import java.util.List;

/**
 * Declarative shelf and section catalog for SettingsActivity.
 * Keeps navigation structure and search metadata separate from View rendering.
 */
final class SettingsCatalog {

    private SettingsCatalog() {}

    static final String BURN = Local.of("Защита экрана");
    static final String SNOW = Local.of("Падающий снег");
    static final String SNOW_NOTE = Local.of("Мелкие белые снежинки поверх всего интерфейса");
    static final String CLEAN_LINKS = Local.of("Чистые ссылки");
    static final String CLEAN_LINKS_NOTE = Local.of("Без метки «кто поделился»");
    static final String MOTION_BLUR = Local.of("Размытие в движении");
    static final String MOTION_BLUR_NOTE = Local.of("Лента, профиль, чаты и видео");
    static final String REPOSTS = Local.of("Репосты");
    static final String REPOSTS_NOTE = Local.of("Удалить все свои репосты");
    static final String GHOST = Local.of("Призрак");
    static final String GHOST_NOTE = Local.of("Без «в сети», «прочитано», «печатает» и просмотров");

    static final class Shelf {
        final int group;
        final String id, icon, title, note;
        final String[] sections;

        Shelf(int group, String id, String icon, String title, String note, String... sections) {
            this.group = group;
            this.id = id;
            this.icon = icon;
            this.title = title;
            this.note = note;
            this.sections = sections;
        }
    }

    private static volatile Shelf[] shelves;

    static Shelf[] shelves() {
        Shelf[] cached = shelves;
        if (cached != null) return cached;
        cached = new Shelf[] {
            new Shelf(1, "theme", "contrast", Text.THEME, Text.PAGE_THEME_NOTE, Text.THEME),
            new Shelf(1, "snow", "star", SNOW, SNOW_NOTE, SNOW),
            new Shelf(1, "motionblur", "animation", MOTION_BLUR, MOTION_BLUR_NOTE, MOTION_BLUR),
            new Shelf(2, "look", "account_circle", Text.PROFILE_VIEW, Text.PAGE_LOOK_NOTE, Text.PROFILE_VIEW),
            new Shelf(2, "account", "fingerprint", Text.ACCOUNT, Text.PAGE_ACCOUNT_NOTE, Text.ACCOUNT),
            new Shelf(2, "reposts", "repeat", REPOSTS, REPOSTS_NOTE, REPOSTS),
            new Shelf(3, "feed", "view_compact", Text.FEED, Text.PAGE_FEED_NOTE, Text.FEED, Text.SIMPLE_FEED, Text.DATE_FILTER),
            new Shelf(3, "video", "play_circle", Text.VIDEO, Text.PAGE_VIDEO_NOTE, Text.VIDEO, Text.FPS),
            new Shelf(3, "burn", "eye_open", BURN, Text.PAGE_BURN_NOTE, BURN),
            new Shelf(3, "region", "public", Text.REGION, Text.PAGE_REGION_NOTE, Text.REGION, Text.COUNTRY),
            new Shelf(4, "downloads", "download", Text.DOWNLOADS, Text.PAGE_DOWNLOADS_NOTE, Text.DOWNLOADS),
            new Shelf(4, "cleanlinks", "link", CLEAN_LINKS, CLEAN_LINKS_NOTE, CLEAN_LINKS),
            new Shelf(4, "backup", "restore", Text.BACKUP, Text.PAGE_BACKUP_NOTE, Text.BACKUP),
            new Shelf(4, "diagnostics", "bug_report", Text.DIAGNOSTICS, Text.PAGE_DIAGNOSTICS_NOTE, Text.DIAGNOSTICS),
            new Shelf(7, "ghost", "visibility_off", GHOST, GHOST_NOTE, GHOST),
            new Shelf(7, "streaks", "flare", Text.STREAKS, Text.PAGE_STREAKS_NOTE, Text.STREAKS),
            new Shelf(7, "notifications", "notifications", Text.NOTIFICATIONS, Text.PAGE_NOTIFICATIONS_NOTE, Text.NOTIFICATIONS),
        };
        shelves = cached;
        return cached;
    }

    static List<Shelf> shelvesOf(int group) {
        List<Shelf> out = new ArrayList<>();
        for (Shelf one : shelves()) {
            if (one.group != group) continue;
            if (Version.LITE) {
                boolean any = false;
                for (String section : one.sections) any |= inLite(section);
                if (!any) continue;
            }
            out.add(one);
        }
        return out;
    }

    static Shelf shelf(String id) {
        if (id == null) return null;
        for (Shelf one : shelves()) if (one.id.equals(id)) return one;
        return null;
    }

    static Shelf shelfOfSection(String section) {
        for (Shelf one : shelves()) {
            for (String name : one.sections) {
                if (name.equals(section)) return one;
            }
        }
        return null;
    }

    static boolean inLite(String section) {
        return section.equals(Text.REGION) || section.equals(Text.COUNTRY)
                || section.equals(Text.ACCENT) || section.equals(Text.THEME)
                || section.equals(Text.DOWNLOADS) || section.equals(Text.ACCOUNT)
                || section.equals(Text.DIAGNOSTICS) || section.equals(Text.DIARY)
                || section.equals(Text.FORK_NOTICE_TITLE)
                || section.equals(Text.THANKS) || section.equals(Text.LINKS);
    }
}
