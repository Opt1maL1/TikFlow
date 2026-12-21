package dev.tikflow;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.view.Window;

/** Material 3 appearance constants and page/dialog dressing shared by mod-owned surfaces. */
final class Design {

    static final float CARD_DP = 24f;
    static final float INNER_DP = 4f;
    static final float SHEET_DP = 28f;
    static final float SMALL_DP = 24f;
    static final float GAP_DP = 2f;
    static final int DURATION_MS = 300;
    static final float BOUNCE = 1.6f;
    static final float PRESS_SCALE = 0.985f;
    static final float CARD_LIFT = 0.045f;

    private Design() {}

    static int pageColour(Context context) {
        int custom = AppearanceColors.get(AppearanceColors.BACKGROUND);
        if (custom != 0) return custom;
        if (Themes.isEnabled()) return Themes.backgroundInUse();
        return Skin.remembered(context).page;
    }

    static int cardColour(Context context) {
        int custom = AppearanceColors.get(AppearanceColors.SURFACE);
        if (custom != 0) return custom;
        int page = pageColour(context);
        return SurfaceProbe.mix(page, SurfaceProbe.bright(page) < .5f ? 0xffffffff : 0xff000000, CARD_LIFT);
    }

    static void page(Activity activity, View root, int colour) {
        colour = pageColour(activity);
        root.setBackground(ViceGradient.wanted(colour)
                ? new ViceGradient(root, colour, null)
                : new ColorDrawable(colour));
        window(activity.getWindow(), colour);
    }

    static void window(Window window, int colour) {
        // Pure Material 3 uses solid window backgrounds; nothing to blur.
    }

    static void dialog(Dialog dialog, int colour) {
        // Pure Material 3 dialogs keep their standard dim and surface.
    }

    /** Marker drawable for colour swatches. */
    static final class ColourSample extends GradientDrawable {
        ColourSample() { super(); }
        ColourSample(Orientation orientation, int[] colours) { super(orientation, colours); }
    }
}
