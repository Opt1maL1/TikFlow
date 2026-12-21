package dev.tikflow;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Customizes TikTok's profile sidebar drawer and removes unused Balance / QR Code
 * rows from the sidebar and settings screens.
 */
public final class ProfileSidebarMenu {

    private static final int ATTACHED_TAG = TagIds.PROFILE_SIDEBAR_1;
    private static final int HEADER_TAG = TagIds.PROFILE_SIDEBAR_2;
    private static final int APPLYING_TAG = TagIds.PROFILE_SIDEBAR_3;

    private static final Set<String> REMOVE_LABELS = new HashSet<>(Arrays.asList(
            "баланс", "balance", "кошелек", "кошелёк", "wallet",
            "tiktok studio", "инструменты автора", "creator tools",
            "ваш qr-код", "ваш qr код", "мой qr-код", "мой qr код",
            "qr-код", "qr код", "your qr code", "my qr code", "qr code"
    ));

    private static final Set<String> SETTINGS_LABELS = new HashSet<>(Arrays.asList(
            "настройки и конфиденциальность",
            "налаштування та конфіденційність",
            "settings and privacy"
    ));

    private static final Set<String> CLEAN_LABELS = new HashSet<>(Arrays.asList(
            "баланс", "balance", "кошелек", "кошелёк", "wallet",
            "ваш qr-код", "ваш qr код", "мой qr-код", "мой qr код",
            "qr-код", "qr код", "your qr code", "my qr code", "qr code"
    ));

    private static final Set<String> EXTRA_SIDEBAR_LABELS = new HashSet<>(Arrays.asList(
            "центр активности", "центр активності", "activity center",
            "видео офлайн", "відео офлайн", "offline videos"
    ));

    private static WeakReference<View> originalSettingsRow = new WeakReference<>(null);
    private static WeakReference<View> activityCenterRow = new WeakReference<>(null);
    private static WeakReference<View> offlineVideosRow = new WeakReference<>(null);

    private ProfileSidebarMenu() {}

    public static void attach(final View root) {
        if (root == null || root.getTag(ATTACHED_TAG) != null) return;
        root.setTag(ATTACHED_TAG, Boolean.TRUE);
        try {
            final ViewTreeObserver.OnGlobalLayoutListener listener =
                    new ViewTreeObserver.OnGlobalLayoutListener() {
                        @Override
                        public void onGlobalLayout() {
                            apply(root);
                        }
                    };
            root.getViewTreeObserver().addOnGlobalLayoutListener(listener);
            root.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override public void onViewAttachedToWindow(View v) {}
                @Override public void onViewDetachedFromWindow(View v) {
                    ViewTreeObserver tree = v.getViewTreeObserver();
                    if (tree.isAlive()) tree.removeOnGlobalLayoutListener(listener);
                    v.removeOnAttachStateChangeListener(this);
                    v.setTag(ATTACHED_TAG, null);
                }
            });
            root.post(new Runnable() {
                @Override
                public void run() {
                    apply(root);
                }
            });
        } catch (Throwable error) {
            Diary.note("sidebar attach failed: " + error);
        }
    }

    public static void cleanScreen(View root) {
        if (root == null) return;
        try {
            cleanWalk(root, root, 0);
        } catch (Throwable ignored) {
        }
    }

    private static void cleanWalk(View view, View root, int depth) {
        if (view == null || depth > 24 || view.getTag(HEADER_TAG) != null) return;
        if (view.getVisibility() == View.GONE) return;

        CharSequence desc = view.getContentDescription();
        if (desc != null) {
            String low = desc.toString().trim().toLowerCase(Locale.ROOT);
            if (low.contains("qr-код") || low.contains("qr code") || low.contains("qr код")) {
                view.setVisibility(View.GONE);
                return;
            }
        }
        if (view instanceof TextView) {
            CharSequence text = ((TextView) view).getText();
            if (text != null) {
                String low = text.toString().trim().toLowerCase(Locale.ROOT);
                if (CLEAN_LABELS.contains(low)) {
                    View row = findGenericRowContainer(view, root);
                    if (row != null && row != root) {
                        row.setVisibility(View.GONE);
                        return;
                    }
                }
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                cleanWalk(group.getChildAt(i), root, depth + 1);
            }
        }
    }

    private static void apply(View root) {
        if (root == null || root.getTag(APPLYING_TAG) != null) return;
        root.setTag(APPLYING_TAG, Boolean.TRUE);
        try {
            LinearLayout column = findSidebarColumn(root, 0);
            if (column == null) return;

            Set<View> hiddenSections = new HashSet<>();
            processTree(column, column, hiddenSections, 0);

            for (int i = 0; i < column.getChildCount(); i++) {
                View child = column.getChildAt(i);
                if (child.getTag(HEADER_TAG) != null) continue;
                if (child.getVisibility() != View.GONE) {
                    child.setVisibility(View.GONE);
                }
            }

            ensureTopHeader(column);
        } catch (Throwable error) {
            Diary.note("sidebar apply failed: " + error);
        } finally {
            root.setTag(APPLYING_TAG, null);
        }
    }

    private static void processTree(View view, LinearLayout column, Set<View> touchedContainers, int depth) {
        if (view == null || depth > 16 || view.getTag(HEADER_TAG) != null) return;
        if (view instanceof TextView) {
            CharSequence cs = ((TextView) view).getText();
            if (cs != null) {
                String label = cs.toString().trim().toLowerCase(Locale.ROOT);
                if (SETTINGS_LABELS.contains(label)) {
                    View row = findSidebarRowContainer(view, column);
                    if (row != null && row != column) {
                        originalSettingsRow = new WeakReference<>(findClickableTarget(view, row));
                        if (row.getVisibility() != View.GONE) {
                            row.setVisibility(View.GONE);
                            markAncestorSections(row, column, touchedContainers);
                        }
                        return;
                    }
                } else if (EXTRA_SIDEBAR_LABELS.contains(label)) {
                    View row = findSidebarRowContainer(view, column);
                    if (row != null && row != column) {
                        View clickable = findClickableTarget(view, row);
                        if (label.contains("офлайн") || label.contains("offline")) {
                            offlineVideosRow = new WeakReference<>(clickable);
                        } else {
                            activityCenterRow = new WeakReference<>(clickable);
                        }
                        if (row.getVisibility() != View.GONE) {
                            row.setVisibility(View.GONE);
                            markAncestorSections(row, column, touchedContainers);
                        }
                        return;
                    }
                } else if (REMOVE_LABELS.contains(label)) {
                    View row = findSidebarRowContainer(view, column);
                    if (row != null && row != column) {
                        if (row.getVisibility() != View.GONE) {
                            row.setVisibility(View.GONE);
                            markAncestorSections(row, column, touchedContainers);
                        }
                        return;
                    }
                }
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                processTree(group.getChildAt(i), column, touchedContainers, depth + 1);
            }
        }
    }

    private static View findClickableTarget(View leaf, View stopAt) {
        ViewParent p = leaf.getParent();
        while (p instanceof ViewGroup) {
            View v = (View) p;
            if (v.isClickable()) return v;
            if (v == stopAt) break;
            p = p.getParent();
        }
        return stopAt;
    }

    private static View findSidebarRowContainer(View leaf, LinearLayout column) {
        View clickable = null;
        ViewParent p = leaf.getParent();
        int hops = 0;
        while (p instanceof ViewGroup && p != column && hops < 8) {
            ViewGroup group = (ViewGroup) p;
            if (group.isClickable()) {
                clickable = group;
                break;
            }
            p = group.getParent();
            hops++;
        }
        if (clickable == null) {
            return findGenericRowContainer(leaf, column);
        }
        // If the clickable Button sits inside a single-row wrapper directly under a section child of `column`,
        // hide that wrapper too so no empty row height/padding remains.
        ViewParent wrapperParent = clickable.getParent();
        if (wrapperParent instanceof ViewGroup && wrapperParent != column) {
            ViewGroup wrapper = (ViewGroup) wrapperParent;
            ViewParent sectionParent = wrapper.getParent();
            if (sectionParent instanceof ViewGroup && sectionParent != column
                    && sectionParent.getParent() == column
                    && countClickables(wrapper, 0) <= 1) {
                return wrapper;
            }
        }
        return clickable;
    }

    private static int countClickables(View view, int depth) {
        if (view == null || depth > 4) return 0;
        if (view.isClickable()) return 1;
        int total = 0;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                total += countClickables(group.getChildAt(i), depth + 1);
                if (total > 1) return total;
            }
        }
        return total;
    }

    private static View findGenericRowContainer(View leaf, View root) {
        View best = leaf;
        ViewParent p = leaf.getParent();
        int hops = 0;
        while (p instanceof ViewGroup && p != root && hops < 8) {
            ViewGroup group = (ViewGroup) p;
            if (group instanceof ScrollView || group instanceof HorizontalScrollView
                    || group.getClass().getName().contains("NestedScrollView")
                    || group.getClass().getName().contains("RecyclerView")) {
                break;
            }
            if (group.isClickable()) {
                return group;
            }
            best = group;
            p = group.getParent();
            hops++;
        }
        return best;
    }

    private static void markAncestorSections(View row, LinearLayout column, Set<View> out) {
        ViewParent p = row.getParent();
        int hops = 0;
        while (p instanceof ViewGroup && p != column && hops < 8) {
            out.add((View) p);
            p = p.getParent();
            hops++;
        }
    }

    private static boolean hasVisibleMenuItems(View section, int depth) {
        if (section == null || section.getVisibility() != View.VISIBLE || depth > 10) return false;
        if (section.getTag(HEADER_TAG) != null) return false;
        if (section.isClickable()) return hasVisibleText(section, 0);
        if (section instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) section;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (hasVisibleMenuItems(group.getChildAt(i), depth + 1)) return true;
            }
        }
        return false;
    }

    private static boolean hasVisibleText(View view, int depth) {
        if (view == null || view.getVisibility() != View.VISIBLE || depth > 6) return false;
        if (view instanceof TextView) {
            CharSequence t = ((TextView) view).getText();
            return t != null && t.toString().trim().length() > 0;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (hasVisibleText(group.getChildAt(i), depth + 1)) return true;
            }
        }
        return false;
    }

    private static LinearLayout findSidebarColumn(View view, int depth) {
        if (view == null || depth > 20) return null;
        if (view instanceof ScrollView || view.getClass().getName().contains("NestedScrollView")) {
            ViewGroup scroller = (ViewGroup) view;
            if (scroller.getChildCount() > 0 && scroller.getChildAt(0) instanceof LinearLayout) {
                LinearLayout ll = (LinearLayout) scroller.getChildAt(0);
                if (ll.getOrientation() == LinearLayout.VERTICAL && containsAnyText(ll, 0)) {
                    return ll;
                }
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                LinearLayout found = findSidebarColumn(group.getChildAt(i), depth + 1);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static boolean containsAnyText(View view, int depth) {
        if (view == null || depth > 10) return false;
        if (view.getTag(HEADER_TAG) != null) return true;
        if (view instanceof TextView) {
            CharSequence t = ((TextView) view).getText();
            if (t != null) {
                String low = t.toString().trim().toLowerCase(Locale.ROOT);
                if (SETTINGS_LABELS.contains(low) || REMOVE_LABELS.contains(low)
                        || EXTRA_SIDEBAR_LABELS.contains(low)) {
                    return true;
                }
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (containsAnyText(group.getChildAt(i), depth + 1)) return true;
            }
        }
        return false;
    }

    private static void ensureTopHeader(LinearLayout column) {
        if (column.getChildCount() > 0 && column.getChildAt(0).getTag(HEADER_TAG) != null) {
            return;
        }
        for (int i = column.getChildCount() - 1; i >= 0; i--) {
            if (column.getChildAt(i).getTag(HEADER_TAG) != null) {
                column.removeViewAt(i);
            }
        }
        Context context = column.getContext();
        Skin skin = Skin.of(column);
        boolean dark = skin.dark();

        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setTag(HEADER_TAG, Boolean.TRUE);
        header.setPadding(0, dp(context, 4), 0, dp(context, 8));

        // Top compact brand bar: TikFlow (no version badge)
        LinearLayout brandBar = new LinearLayout(context);
        brandBar.setOrientation(LinearLayout.HORIZONTAL);
        brandBar.setGravity(Gravity.CENTER_VERTICAL);
        brandBar.setPadding(dp(context, 20), dp(context, 8), dp(context, 20), dp(context, 10));

        TextView brandTitle = new TextView(context);
        brandTitle.setText(Version.BRAND);
        brandTitle.setTextColor(skin.text);
        brandTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        brandTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        brandBar.addView(brandTitle, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        header.addView(brandBar);

        int cardBgColor = dark ? 0xFF161618 : 0xFFF3F3F6;
        int strokeColor = dark ? 0x14FFFFFF : 0x10000000;
        int badgeColor = (skin.text & 0x00FFFFFF) | 0x1A000000;

        // Grouped MD3 card 1: TikFlow, Settings, Power
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setColor(cardBgColor);
        cardBg.setCornerRadius(dp(context, 18));
        cardBg.setStroke(Math.max(1, dp(context, 1)), strokeColor);
        card.setBackground(cardBg);
        card.setClipToOutline(true);

        // 1. Настройки TikFlow (custom TikFlow smiley-note glyph)
        card.addView(buildRowDrawable(
                context,
                skin,
                TikFlowGlyph.make(skin.text, cardBgColor),
                badgeColor,
                pick("Настройки " + Version.BRAND,
                        "Налаштування " + Version.BRAND,
                        Version.BRAND + " settings"),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        openModSettings(v.getContext());
                    }
                }
        ));

        card.addView(insetDivider(context, dark));

        // 2. Настройки (TikTok)
        card.addView(buildRow(
                context,
                skin,
                "settings",
                skin.text,
                badgeColor,
                pick("Настройки", "Налаштування", "Settings"),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        openTikTokSettings(v.getContext());
                    }
                }
        ));

        card.addView(insetDivider(context, dark));

        // 3. Энергопотребление
        card.addView(buildRow(
                context,
                skin,
                "bolt",
                skin.text,
                badgeColor,
                pick("Энергопотребление",
                        "Енергоспоживання",
                        "Battery"),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        openPowerSettings(v.getContext());
                    }
                }
        ));

        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardLp.setMargins(dp(context, 14), dp(context, 4), dp(context, 14), dp(context, 10));
        header.addView(card, cardLp);

        // Section label: Личные инструменты
        TextView toolsLabel = new TextView(context);
        toolsLabel.setText(pick("Личные инструменты", "Особисті інструменти", "Personal tools"));
        toolsLabel.setTextColor(skin.muted());
        toolsLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        toolsLabel.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        LinearLayout.LayoutParams toolsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        toolsLp.setMargins(dp(context, 20), dp(context, 6), dp(context, 20), dp(context, 8));
        header.addView(toolsLabel, toolsLp);

        // Grouped MD3 card 2: Центр активности, Видео офлайн
        LinearLayout card2 = new LinearLayout(context);
        card2.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable card2Bg = new GradientDrawable();
        card2Bg.setColor(cardBgColor);
        card2Bg.setCornerRadius(dp(context, 18));
        card2Bg.setStroke(Math.max(1, dp(context, 1)), strokeColor);
        card2.setBackground(card2Bg);
        card2.setClipToOutline(true);

        card2.addView(buildRow(
                context,
                skin,
                "schedule",
                skin.text,
                badgeColor,
                pick("Центр активности", "Центр активності", "Activity center"),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        triggerCapturedRow(activityCenterRow);
                    }
                }
        ));

        card2.addView(insetDivider(context, dark));

        card2.addView(buildRow(
                context,
                skin,
                "download",
                skin.text,
                badgeColor,
                pick("Видео офлайн", "Відео офлайн", "Offline videos"),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        triggerCapturedRow(offlineVideosRow);
                    }
                }
        ));

        LinearLayout.LayoutParams card2Lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        card2Lp.setMargins(dp(context, 14), 0, dp(context, 14), dp(context, 10));
        header.addView(card2, card2Lp);

        column.addView(header, 0, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private static View insetDivider(Context context, boolean dark) {
        View divider = new View(context);
        divider.setBackgroundColor(dark ? 0x14FFFFFF : 0x10000000);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(context, 1)));
        lp.setMargins(dp(context, 64), 0, dp(context, 16), 0);
        LinearLayout wrap = new LinearLayout(context);
        wrap.addView(divider, lp);
        return wrap;
    }

    private static View buildRow(Context context, Skin skin, String glyphName, int glyphColor,
                                 int badgeBgColor, String titleText, View.OnClickListener onClick) {
        return buildRowDrawable(context, skin, SettingsGlyph.make(glyphName, glyphColor),
                badgeBgColor, titleText, onClick);
    }

    private static View buildRowDrawable(Context context, Skin skin, android.graphics.drawable.Drawable glyphDrawable,
                                         int badgeBgColor, String titleText, View.OnClickListener onClick) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setClickable(true);
        row.setFocusable(true);
        row.setMinimumHeight(dp(context, 54));
        row.setPadding(dp(context, 14), dp(context, 10), dp(context, 14), dp(context, 10));
        row.setOnClickListener(onClick);
        Motion.touch(row);

        TypedValue outValue = new TypedValue();
        if (context.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, outValue, true)) {
            row.setBackgroundResource(outValue.resourceId);
        }

        android.widget.FrameLayout badge = new android.widget.FrameLayout(context);
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setColor(badgeBgColor);
        badgeBg.setCornerRadius(dp(context, 11));
        badge.setBackground(badgeBg);

        ImageView icon = new ImageView(context);
        icon.setImageDrawable(glyphDrawable);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        android.widget.FrameLayout.LayoutParams icLp = new android.widget.FrameLayout.LayoutParams(
                dp(context, 18), dp(context, 18), Gravity.CENTER);
        badge.addView(icon, icLp);
        row.addView(badge, new LinearLayout.LayoutParams(dp(context, 34), dp(context, 34)));

        TextView title = new TextView(context);
        title.setText(titleText);
        title.setTextColor(skin.text);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        titleParams.leftMargin = dp(context, 14);
        row.addView(title, titleParams);

        ImageView chevron = new ImageView(context);
        chevron.setImageDrawable(SettingsGlyph.make("chevron_right", skin.muted()));
        chevron.setScaleType(ImageView.ScaleType.FIT_CENTER);
        row.addView(chevron, new LinearLayout.LayoutParams(dp(context, 16), dp(context, 16)));

        return row;
    }

    private static void triggerCapturedRow(WeakReference<View> ref) {
        try {
            View target = ref.get();
            if (target != null) {
                target.performClick();
            }
        } catch (Throwable ignored) {}
    }

    private static void openModSettings(Context context) {
        try {
            Intent intent = new Intent(context, SettingsActivity.class);
            if (unwrapActivity(context) == null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            }
            context.startActivity(intent);
        } catch (Throwable error) {
            Diary.note("sidebar open mod settings failed: " + error);
        }
    }

    private static void openPowerSettings(Context context) {
        try {
            Intent intent = new Intent(context, SettingsActivity.class);
            intent.putExtra(PowerStats.EXTRA_OPEN, true);
            if (unwrapActivity(context) == null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            }
            context.startActivity(intent);
        } catch (Throwable error) {
            Diary.note("sidebar open power settings failed: " + error);
        }
    }

    private static void openTikTokSettings(Context context) {
        try {
            View target = originalSettingsRow.get();
            if (target != null && target.isAttachedToWindow() && target.performClick()) {
                return;
            }
        } catch (Throwable ignored) {
        }
        try {
            Intent intent = new Intent();
            intent.setClassName(context, SettingsRow.SETTINGS_ACTIVITY);
            if (unwrapActivity(context) == null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            }
            context.startActivity(intent);
        } catch (Throwable error) {
            Diary.note("sidebar open tiktok settings failed: " + error);
        }
    }

    private static Activity unwrapActivity(Context context) {
        while (context instanceof ContextWrapper) {
            if (context instanceof Activity) return (Activity) context;
            context = ((ContextWrapper) context).getBaseContext();
        }
        return null;
    }

    private static String pick(String ru, String uk, String en) {
        int lang = Text.language3();
        if (lang == 1) return uk;
        if (lang == 2) return en;
        return ru;
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
