package dev.tikflow;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;

/**
 * Reusable Material 3 widgets and number/time formatters
 * used by {@link SettingsActivity} and {@link SettingsPages}.
 */
final class SettingsUi {
    private SettingsUi() {}

    static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    static String whole(long n) {
        return String.format(Locale.ROOT, "%,d", n).replace(',', '\u00A0');
    }

    static String share(long part, long of) {
        if (of <= 0) return "—";
        return String.format(Locale.ROOT, "%.2f%%", part * 100.0 / of).replace('.', ',');
    }

    static String compact(long n) {
        if (n < 10_000) return whole(n);
        if (n < 1_000_000) return String.format(Locale.ROOT, "%.1f", n / 1000.0).replace('.', ',').replace(",0", "") + " " + Local.of("тыс.");
        if (n < 1_000_000_000) return String.format(Locale.ROOT, "%.1f", n / 1_000_000.0).replace('.', ',').replace(",0", "") + " " + Local.of("млн");
        return String.format(Locale.ROOT, "%.1f", n / 1_000_000_000.0).replace('.', ',').replace(",0", "") + " " + Local.of("млрд");
    }

    static String fmtDuration(long ms) {
        long totalSec = Math.max(0L, ms / 1000L);
        long hours = totalSec / 3600L;
        long mins = (totalSec % 3600L) / 60L;
        long secs = totalSec % 60L;
        if (hours > 0L) return hours + " " + Local.of("ч") + " " + mins + " " + Local.of("м");
        if (mins > 0L) return mins + " " + Local.of("м") + " " + secs + " " + Local.of("с");
        return secs + " " + Local.of("с");
    }

    static String fmtNum(double val, int decimals) {
        return String.format(Locale.ROOT, "%." + decimals + "f", val).replace('.', ',');
    }

    static View md3Card(Context context, Skin skin, View content, int radiusDp) {
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(context, radiusDp));
        bg.setColor(skin.card);
        box.setBackground(bg);
        box.addView(content, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return box;
    }

    static int onAccent() {
        int colour = Accent.colour();
        int red = (colour >> 16) & 0xFF, green = (colour >> 8) & 0xFF, blue = colour & 0xFF;
        int brightness = (red * 299 + green * 587 + blue * 114) / 1000;
        return brightness > 150 ? 0xFF1C2C24 : 0xFFFFFFFF;
    }

    static int accentInk(Skin skin) {
        return skin.dark() ? Expressive.mix(Accent.colour(), 0xFFFFFFFF, 0.45f)
                : Expressive.mix(Accent.colour(), 0xFF000000, 0.35f);
    }

    static TextView md3TonalPill(Context context, Skin skin, String text, boolean accent) {
        TextView pill = new TextView(context);
        pill.setText(text);
        pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        pill.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        pill.setTextColor(accent ? accentInk(skin) : skin.text);
        pill.setPadding(dp(context, 12), dp(context, 6), dp(context, 12), dp(context, 6));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(context, 14));
        bg.setColor(((accent ? Accent.colour() : skin.text) & 0x00FFFFFF) | 0x18000000);
        pill.setBackground(bg);
        return pill;
    }

    static TextView md3ActionPill(Context context, Skin skin, String text, boolean filled) {
        TextView btn = new TextView(context);
        btn.setText(text);
        btn.setGravity(Gravity.CENTER);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        btn.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        btn.setTextColor(filled ? accentInk(skin) : skin.text);
        btn.setPadding(dp(context, 16), dp(context, 13), dp(context, 16), dp(context, 13));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(context, 20));
        if (filled) {
            bg.setColor((Accent.colour() & 0x00FFFFFF) | 0x22000000);
        } else {
            bg.setColor(skin.card);
            bg.setStroke(Math.max(1, dp(context, 1)), (skin.text & 0x00FFFFFF) | 0x1F000000);
        }
        btn.setBackground(bg);
        Motion.touch(btn);
        return btn;
    }

    static TextView energyChip(Context context, Skin skin, String text, boolean selected) {
        TextView chip = new TextView(context);
        chip.setText(text);
        chip.setGravity(Gravity.CENTER);
        chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        chip.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        chip.setTextColor(selected ? onAccent() : skin.muted());
        chip.setPadding(dp(context, 12), dp(context, 8), dp(context, 12), dp(context, 8));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(context, 14));
        bg.setColor(selected ? Accent.colour() : 0);
        chip.setBackground(bg);
        Motion.touch(chip);
        return chip;
    }
}
