package dev.tikflow;

import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;

/**
 * Probes the solid background colour behind or beneath a view, plus shared
 * colour-luminance and mixing utilities.
 */
final class SurfaceProbe {

    private SurfaceProbe() {}

    static float bright(int colour) {
        return (((colour >> 16) & 0xFF) * 299f
                + ((colour >> 8) & 0xFF) * 587f
                + (colour & 0xFF) * 114f) / (255f * 1000f);
    }

    static int mix(int a, int b, float amount) {
        float t = Math.max(0f, Math.min(1f, amount));
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        int r = Math.round(ar + (br - ar) * t);
        int g = Math.round(ag + (bg - ag) * t);
        int bl = Math.round(ab + (bb - ab) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    /** The colour of the page a view lies on: the nearest solid ancestor background. */
    static int behind(View view) {
        Object parent = view == null ? null : view.getParent();
        for (int i = 0; i < 28 && parent instanceof View; i++) {
            Drawable back = ((View) parent).getBackground();
            if (back instanceof ColorDrawable) {
                int colour = ((ColorDrawable) back).getColor();
                if (Color.alpha(colour) == 255) return colour;
            }
            parent = ((View) parent).getParent();
        }
        if (Themes.isEnabled()) return Themes.backgroundInUse() | 0xFF000000;
        return Themes.isDark() ? 0xFF121212 : 0xFFFFFFFF;
    }

    /** The solid colour painted beneath a floating view (e.g. the bottom navigation bar). */
    static int under(View view) {
        if (view == null) return 0xFF121212;
        try {
            int[] at = new int[2];
            view.getLocationOnScreen(at);
            int x = at[0] + view.getWidth() / 2;
            int y = at[1] + view.getHeight() / 2;
            int[] left = {600, Math.round(view.getWidth() * 0.8f)};
            View child = view;
            Object parent = view.getParent();
            for (int level = 0; level < 28 && parent instanceof ViewGroup; level++) {
                ViewGroup group = (ViewGroup) parent;
                for (int i = group.indexOfChild(child) - 1; i >= 0; i--) {
                    int found = painted(group.getChildAt(i), x, y, 0, left, at);
                    if (found != 0) return found;
                }
                Drawable back = group.getBackground();
                if (back instanceof ColorDrawable) {
                    int colour = ((ColorDrawable) back).getColor();
                    if (Color.alpha(colour) == 255) return colour;
                }
                child = group;
                parent = group.getParent();
            }
        } catch (Throwable ignored) {
        }
        return behind(view);
    }

    private static int painted(View view, int x, int y, int depth, int[] left, int[] at) {
        if (view == null || depth > 24 || left[0]-- <= 0) return 0;
        if (view.getVisibility() != View.VISIBLE || view.getAlpha() < 0.9f || view.getWidth() == 0) return 0;
        view.getLocationOnScreen(at);
        if (x < at[0] || y < at[1] || x >= at[0] + view.getWidth() || y >= at[1] + view.getHeight()) return 0;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = group.getChildCount() - 1; i >= 0; i--) {
                int found = painted(group.getChildAt(i), x, y, depth + 1, left, at);
                if (found != 0) return found;
            }
        }
        Drawable back = view.getBackground();
        if (view.getWidth() >= left[1] && back instanceof ColorDrawable) {
            int colour = ((ColorDrawable) back).getColor();
            if (Color.alpha(colour) == 255) return colour;
        }
        return 0;
    }

    /** Readable ink colour for a solid background. */
    static int ink(int ground) {
        boolean dark = bright(ground) < 0.5f;
        int ink = dark ? 0xFFFFFFFF : 0xFF161823;
        if (Themes.isEnabled()) {
            int chosen = Themes.text() | 0xFF000000;
            if ((bright(chosen) < 0.5f) != dark) ink = chosen;
        }
        return ink;
    }
}
