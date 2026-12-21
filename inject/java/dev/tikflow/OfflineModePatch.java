package dev.tikflow;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Expands TikTok's built-in Offline Videos ("Видео офлайн") options up to 2000 videos
 * with proportional time and storage estimates.
 */
public final class OfflineModePatch {

    private static final List<Integer> EXPANDED = Arrays.asList(50, 100, 250, 500, 1000, 2000);

    private OfflineModePatch() {}

    public static List<Integer> options(List<Integer> original) {
        List<Integer> out = new ArrayList<>(EXPANDED.size() + 1);
        if (original != null && !original.isEmpty()) {
            Integer first = original.get(0);
            if (first != null && first.intValue() == -1) {
                out.add(first);
            }
        }
        out.addAll(EXPANDED);
        return Collections.unmodifiableList(out);
    }

    public static int count(Enum<?> entry) {
        if (entry == null) return 50;
        switch (entry.name()) {
            case "DOWNLOAD_50_VIDEOS":
            case "DOWNLOAD_60_VIDEOS":
                return 50;
            case "DOWNLOAD_120_VIDEOS":
                return 100;
            case "DOWNLOAD_240_VIDEOS":
                return 250;
            case "DOWNLOAD_100_VIDEOS":
                return 500;
            case "DOWNLOAD_150_VIDEOS":
                return 1000;
            case "DOWNLOAD_200_VIDEOS":
            case "DOWNLOAD_480_VIDEOS":
                return 2000;
            default:
                return 50;
        }
    }

    public static int minutes(Enum<?> entry) {
        return Math.max(15, count(entry) / 2);
    }

    public static int sizeMb(Enum<?> entry) {
        return count(entry) * 2;
    }
}
