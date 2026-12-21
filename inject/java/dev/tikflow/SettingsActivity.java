package dev.tikflow;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.Spannable;
import android.text.SpannableString;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;
import java.util.Locale;

/**
 * TikFlow's own screen, drawn in TikTok's settings language.
 *
 * Page, cards, title, grey section labels: the shapes are TikTok's, and so are
 * the colours -- not copied out of a screenshot but the ones the row measured
 * off the real settings screen and kept. Opened from the launcher with TikTok
 * never having been on screen, it falls back to plain black or white.
 *
 * Every view is built here in code. Adding a layout or a style would mean
 * adding resources, and adding resources means rewriting a 25 MB resource
 * table -- the one thing this build refuses to do.
 */
public class SettingsActivity extends Activity {
    void accountAppearanceChanged() {
        skin = Skin.forSettings(this);
        dressTheWindow();
        if (root != null) {
            root.setBackgroundColor(skin.page);
            Design.page(this, root, skin.page);
        }
        rebuild();
    }

    Skin skin;
    private FrameLayout root;
    private final java.util.Map<String,View> settingTargets=new java.util.HashMap<>();
    LinearLayout column;
    private View restartBar;
    private RestartSymbol restartSymbol;
    private TextView restartWhy, restartAction;
    private GradientDrawable restartBackground;
    private boolean rebuildQueued;
    private String disclosureKey,renderDisclosureKey;
    private boolean collapsing;
    private final java.util.Map<String,java.util.List<DisclosureBody>> disclosureBodies=new java.util.HashMap<>();
    private final java.util.Map<String,Chevron> disclosureArrows=new java.util.HashMap<>();
    private boolean revealAnimationRequested;
    private boolean revealAnimationUsed;
    private Runnable scrollRestore;
    private android.view.ViewTreeObserver.OnPreDrawListener scrollRestoreListener;
    private int requestedScrollY;
    private final Runnable delayedRebuild = new Runnable() {
        @Override
        public void run() {
            rebuildQueued = false;
            rebuild();
        }
    };

    /**
     * Whether a setting was changed in this process.
     *
     * Static, because the bar is about the process and not about the screen:
     * leaving the settings and coming back does not un-change what was changed,
     * and only a restart -- which is a new process, where this is false again --
     * does.
     */
    private static boolean pending;

    /** Where the mod lives. */
    private static final String FORUM = "https://t.me/tik_flow";
    private static final String GIT = "https://github.com/Opt1maL1/TikFlow";

    private boolean countriesOpen;
    private boolean accentOpen;
    private Dot accentCustomSwatch;
    private boolean textOpen;
    private boolean backgroundOpen;
    private boolean themeColoursOpen;
    private boolean fontOpen;
    ScrollView page;
    int settingsGroup;
    /** The page open inside a shelf, or null for the shelf's own list of pages. */
    private String settingsPage;
    private boolean streakOpen;
    private long streaksRefreshedAt;
    private boolean diaryOpen;
    /** The card the donation button brings the screen down to. */
    private View donateAnchor;
    private String searchQuery = "";
    private final java.util.Map<String, View> sectionTargets =
            new java.util.HashMap<String, View>();

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        TikFlow.attach(this);
        // drawn in what TikTok's own settings were last seen wearing, which is
        // the theme when one is on: this screen is opened from that one
        skin = Skin.forSettings(this);
        Unsaved.look(this);
        dressTheWindow();

        ScrollView scroll = page = new ScrollView(this);
        scroll.setBackgroundColor(Color.TRANSPARENT);
        scroll.setFillViewport(true);

        column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(0, statusBar(), 0, dp(32));
        scroll.addView(column, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        root=new FrameLayout(this);
        root.setBackgroundColor(skin.page);
        root.addView(scroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        setContentView(root);
        Design.page(this, root, skin.page);
        rebuild();
        openStats(getIntent());
        openPower(getIntent());
        openEnergy(getIntent());
    }

    Bundle stats;
    boolean powerFromEnergy;
    boolean powerFromSettings;
    boolean chartWeekly;
    int chartSelected = -1;

    /** Opened from the button beside a video's share button: that video's numbers. */
    private void openStats(Intent intent) {
        Bundle given = intent == null ? null : intent.getBundleExtra(VideoStats.EXTRA);
        if (given == null) return;
        stats = given;
        settingsGroup = STATS_PAGE;
        settingsPage = null;
        searchQuery = "";
        rebuild();
    }

    private void openPower(Intent intent) {
        if (intent == null || !intent.getBooleanExtra(PowerSaver.EXTRA_OPEN, false)) return;
        intent.removeExtra(PowerSaver.EXTRA_OPEN);
        powerFromEnergy = false;
        powerFromSettings = false;
        settingsGroup = POWER_PAGE;
        settingsPage = null;
        searchQuery = "";
        rebuild();
    }

    private void openEnergy(Intent intent) {
        if (intent == null || !intent.getBooleanExtra(PowerStats.EXTRA_OPEN, false)) return;
        intent.removeExtra(PowerStats.EXTRA_OPEN);
        powerFromEnergy = false;
        chartSelected = -1;
        settingsGroup = ENERGY_PAGE;
        settingsPage = null;
        searchQuery = "";
        rebuild();
    }

    private static final int EXTRAS_PAGE = 93;
    private static final int ENERGY_PAGE = 94;
    static final int POWER_PAGE = 95;
    private static final int STATS_PAGE = 96;
    private static final int ABOUT_DETAILS_PAGE = 99;

    void addGap(int dpVal) {
        View v = new View(this);
        column.addView(v, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(dpVal)));
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        openStats(intent);
        openPower(intent);
        openEnergy(intent);
    }

    void tutorialStep(int step) {
        settingsGroup=step==1 ? 1 : step==2 ? 3 : step==3 ? 7 : 0;
        if(step==1)accentOpen=true;
        searchQuery="";rebuild();
        String section=step==1 ? Text.ACCENT : step==2 ? BURN : step==3 ? GHOST : null;
        View target=section==null ? null : sectionTargets.get(section);
        if(target!=null)page.post(()->page.smoothScrollTo(0,Math.max(0,target.getTop()-dp(20))));
    }

    @Override
    protected void onResume() {
        super.onResume();
        skin = Skin.forSettings(this);
        dressTheWindow();
        if (root != null) {
            root.setBackgroundColor(skin.page);
            Design.page(this, root, skin.page);
        }
        if (Streaks.isEnabled()) { Streaks.round(this); }
        if (root != null && column != null) rebuild();
    }

    @Override protected void onPause(){
        navigating=false;
        if(column!=null){column.animate().withEndAction(null).cancel();column.setAlpha(1f);column.setTranslationX(0f);}
        super.onPause();
    }

    private void dressTheWindow() {
        try {
            android.view.Window window = getWindow();
            if (window == null) return;
            window.setStatusBarColor(skin.page);
            window.setNavigationBarColor(skin.page);
            boolean light = !skin.dark();
            View decor = window.getDecorView();
            if (decor != null) {
                int flags = decor.getSystemUiVisibility();
                int lightStatus = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                int lightNav = 0x00000010; // View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR (API 26)
                if (light) {
                    flags |= lightStatus;
                    if (android.os.Build.VERSION.SDK_INT >= 26) flags |= lightNav;
                } else {
                    flags &= ~lightStatus;
                    if (android.os.Build.VERSION.SDK_INT >= 26) flags &= ~lightNav;
                }
                decor.setSystemUiVisibility(flags);
            }
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                try {
                    Object controller = window.getClass().getMethod("getInsetsController").invoke(window);
                    if (controller != null) {
                        int mask = 0x00000008 | 0x00000010; // APPEARANCE_LIGHT_STATUS_BARS | APPEARANCE_LIGHT_NAVIGATION_BARS
                        int appearance = light ? mask : 0;
                        controller.getClass()
                                .getMethod("setSystemBarsAppearance", int.class, int.class)
                                .invoke(controller, appearance, mask);
                    }
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
    }

    // --------------------------------------------------------- the screen

    void rebuild() {
        navigating=false;
        collapsing=false;
        column.animate().withEndAction(null).cancel(); column.setAlpha(1f); column.setTranslationX(0f);
        revealAnimationUsed = false;
        boolean animateReveal = revealAnimationRequested;
        revealAnimationRequested = false;
        revealAnimationUsed = !animateReveal;
        final int previousScroll = page == null ? 0 : page.getScrollY();
        // a plain rebuild is asked for by a change: the pages are built again. Moving
        // between them (navigate()) keeps them
        if (!keepPages) built = null;
        keepPages = false;
        renderDisclosureKey=null;
        column.removeAllViews();
        topBar = null;
        column.addView(backArrow());
        if (settingsGroup == EXTRAS_PAGE) {
            column.addView(title(Local.of("Дополнительно")));
            extrasPage();
            showRestartBar();
            restoreScroll(previousScroll);
            return;
        }
        if (settingsGroup == ENERGY_PAGE) {
            column.addView(title(Local.of("Энергопотребление")));
            SettingsPages.energyStats(this);
            showRestartBar();
            restoreScroll(previousScroll);
            return;
        }
        if (settingsGroup == POWER_PAGE) {
            column.addView(title(Local.of("Оптимизация")));
            SettingsPages.power(this);
            showRestartBar();
            restoreScroll(previousScroll);
            return;
        }
        if (settingsGroup == STATS_PAGE) {
            column.addView(title(Local.of("Статистика видео")));
            SettingsPages.stats(this);
            showRestartBar();
            restoreScroll(0);
            return;
        }
        if (settingsGroup == COUNTRY_PAGE) {
            column.addView(title(Local.of("Страна")));
            countriesPage();
            showRestartBar();
            restoreScroll(0);
            return;
        }
        if (settingsGroup == FLAGS_PAGE) {
            column.addView(title(Text.DEV_FLAGS));
            flagsPage();
            showRestartBar();
            restoreScroll(previousScroll);
            return;
        }
        if (settingsGroup == 5) {
            column.addView(title(Local.of("О TikFlow")));
            aboutModPage();
            showRestartBar();
            restoreScroll(0);
            return;
        }
        if (settingsGroup == ABOUT_DETAILS_PAGE) {
            column.addView(title(Local.of("Подробнее о моде")));
            aboutDetailsPage();
            showRestartBar();
            restoreScroll(0);
            return;
        }
        // a shelf with one page opens on it straight away
        if (settingsGroup != 0 && settingsPage == null && searchQuery.length() == 0) {
            java.util.List<SettingsCatalog.Shelf> pages = SettingsCatalog.shelvesOf(settingsGroup);
            if (pages.size() == 1) settingsPage = pages.get(0).id;
        }
        if ("streaks".equals(settingsPage)) {
            long nowUp = android.os.SystemClock.uptimeMillis();
            if (nowUp - streaksRefreshedAt > 10000L) {
                streaksRefreshedAt = nowUp;
                Streaks.refreshStreaksAsync(() -> {
                    if (!isFinishing() && "streaks".equals(settingsPage)) rebuild();
                });
                FavouriteStickers.load(() -> {
                    if (!isFinishing() && "streaks".equals(settingsPage)) rebuild();
                });
            }
        }
        SettingsCatalog.Shelf open = SettingsCatalog.shelf(settingsPage);
        if (open != null && open.group != settingsGroup) { settingsPage = null; open = null; }
        column.addView(title(settingsGroup == 0 ? Version.BRAND + (Version.LITE ? " Lite" : "") : open != null ? open.title : groupName(settingsGroup)));
        if(settingsGroup==0 || searchQuery.length()>0)column.addView(searchBox());
        if (open != null && open.note.length() > 0) { View lead = lead(open.note); lead.setTag(LEAD, Boolean.TRUE); column.addView(lead); }
        // a search builds every page as if to show it, reads them, and shows what it found instead
        final boolean searching = searchQuery.length() > 0;
        if (settingsGroup == 0 && !searching) {
            column.addView(groupNavigation());
            showRestartBar();
            restoreScroll(0);
            // the pages are built while this one is looked at, so the first one opened comes at once
            if (built == null) android.os.Looper.myQueue().addIdleHandler(() -> { prebuild(); return false; });
            return;
        }

        final int contentStart = column.getChildCount();
        if (built != null) {
            // the pages were built already: going from one to another only shows a different part
            for (View page : built) {
                if (page.getParent() instanceof ViewGroup) ((ViewGroup) page.getParent()).removeView(page);
                column.addView(page);
            }
        } else {
            sectionTargets.clear();settingTargets.clear();
            disclosureBodies.clear();disclosureArrows.clear();
            buildContent();
            built = new java.util.ArrayList<>();
            for (int i = contentStart; i < column.getChildCount(); i++) built.add(column.getChildAt(i));
        }

        if (searchQuery.length() > 0) {
            java.util.List<Found> index = harvest(contentStart);
            while (column.getChildCount() > contentStart) column.removeViewAt(contentStart);
            searchResults(index);
            showRestartBar();
            restoreScroll(previousScroll);
            return;
        }
        if (settingsGroup != 0 && open == null) {
            // a shelf's page: the long pages are rows that open them, the pages of one or two
            // switches are right here, so nothing short is a tap away behind a page of its own
            java.util.Set<String> small = smallSections(contentStart);
            java.util.List<SettingsCatalog.Shelf> long_ = new java.util.ArrayList<>();
            java.util.Set<String> inline = new java.util.HashSet<>();
            for (SettingsCatalog.Shelf one : SettingsCatalog.shelvesOf(settingsGroup)) {
                boolean allSmall = one.sections.length > 0;
                for (String name : one.sections) allSmall &= small.contains(name);
                if (allSmall) java.util.Collections.addAll(inline, one.sections);
                else long_.add(one);
            }
            int from = contentStart;
            if (!long_.isEmpty()) { column.addView(shelfList(long_), contentStart); from++; }
            filterSections(from, inline);
        } else filterGroup(contentStart);

        showRestartBar();
        restoreScroll(previousScroll);
    }

    /**
     * Every page of the settings, one after another; filterGroup() then shows
     * the one that is open. Built once and kept in `built`: moving between
     * pages reuses it, and only a change of a setting (a plain rebuild())
     * builds it again.
     */
    private void buildContent() {
        column.addView(section(Text.THEME));
        LinearLayout theme = card();
        theme.addView(liveToggleRow("contrast", Text.AMOLED, Themes.amoledChosen() && Themes.isDark(), on -> {
            if (on && !Themes.isDark()) {
                Panel.with(this, skin, Text.AMOLED).text(Text.AMOLED_LIGHT).primary(Local.of("Понятно"), null).show();
                rebuildAfterSwitchAnimation();
                return;
            }
            Themes.setAmoled(on);
            markChanged();
            rebuildAfterSwitchAnimation();
        }));
        theme.addView(quiet(Themes.isDark() ? Text.AMOLED_NOTE : Text.AMOLED_LIGHT));
        theme.addView(line());
        if (Themes.available()) {
            // on, and wearing the phone's own colours: one switch for both,
            // because the other way to be on is to pick a preset below
            theme.addView(toggleRow("wallpaper", Text.THEME_MATERIAL,
                    Themes.isEnabled() && Themes.isMaterial(), on -> {
                        Themes.setMaterial(on);
                        Themes.setEnabled(on);
                        markChanged();
                        rebuildAfterSwitchAnimation();
                    }));
            theme.addView(quiet(Text.THEME_NOTE));
            if (Themes.isEnabled() && Themes.isMaterial()) theme.addView(seedPicker());
        } else {
            theme.addView(quiet(Text.THEME_OLD));
        }
        theme.addView(line());
        theme.addView(actionRow("palette", Text.THEME_PRESETS, Text.THEME_PRESETS_NOTE,
                this::chooseThemePreset));
        theme.addView(line());
        theme.addView(themeColoursHead());
        if (themeColoursOpen) {
            theme.addView(line());
            for (String role : AppearanceColors.ROLES) {
                theme.addView(appearanceColourRow(role));
                theme.addView(line());
            }
        }
        theme.addView(line());
        theme.addView(liveToggleRow("add", Local.of("Чёрно-белый плюсик"), NavBar.isMonoPlus(), on -> {
            NavBar.setMonoPlus(on);
            rebuildAfterSwitchAnimation();
        }));
        theme.addView(quiet(Local.of("Делает кнопку «+» в нижней панели чёрно-белой")));
        column.addView(wrap(theme));

        column.addView(section(SNOW));
        LinearLayout snowCard = card();
        snowCard.addView(liveToggleRow("star", SNOW, SnowOverlay.isEnabled(), on -> {
            SnowOverlay.setEnabled(this, on);
            rebuildAfterSwitchAnimation();
        }));
        snowCard.addView(quiet(SNOW_NOTE));
        if (SnowOverlay.isEnabled()) {
            snowCard.addView(line());
            snowCard.addView(segmented(
                    new String[]{Local.of("Крупный"), Local.of("Быстрый"), Local.of("Настраиваемый")},
                    SnowOverlay.mode(),
                    idx -> {
                        SnowOverlay.setMode(idx);
                        rebuild();
                    }));
            if (SnowOverlay.mode() == SnowOverlay.MODE_CUSTOM) {
                snowCard.addView(line());
                snowCard.addView(liveSlider("tune", Local.of("Количество частиц"),
                        SnowOverlay.count() - 10, 140, 10, "",
                        v -> SnowOverlay.setCount(v + 10)));
                snowCard.addView(line());
                snowCard.addView(liveSlider("tune", Local.of("Размер снежинок"),
                        SnowOverlay.size() - 30, 170, 30, "%",
                        v -> SnowOverlay.setSize(v + 30)));
                snowCard.addView(line());
                snowCard.addView(liveSlider("speed", Local.of("Скорость"),
                        SnowOverlay.speed() - 20, 280, 20, "%",
                        v -> SnowOverlay.setSpeed(v + 20)));
                snowCard.addView(line());
                snowCard.addView(quiet(Local.of("Направление")));
                int dirSeg = SnowOverlay.direction() == SnowOverlay.DIR_LEFT ? 0
                        : SnowOverlay.direction() == SnowOverlay.DIR_RIGHT ? 2 : 1;
                snowCard.addView(segmented(
                        new String[]{Local.of("Влево"), Local.of("Вниз"), Local.of("Вправо")},
                        dirSeg,
                        idx -> SnowOverlay.setDirection(idx == 0 ? SnowOverlay.DIR_LEFT
                                : idx == 2 ? SnowOverlay.DIR_RIGHT : SnowOverlay.DIR_DOWN)));
                snowCard.addView(line());
                snowCard.addView(liveToggleRow("swap_horiz", Local.of("Качание из стороны в сторону"),
                        SnowOverlay.sway(), SnowOverlay::setSway));
                snowCard.addView(line());
                snowCard.addView(liveSlider("schedule", Local.of("Время жизни частицы"),
                        SnowOverlay.lifetime() - 1, 11, 1, Local.of(" с"),
                        v -> SnowOverlay.setLifetime(v + 1)));
            }
        }
        View snowWrap = wrap(snowCard);
        snowWrap.setPadding(edge(), dp(12), edge(), dp(6));
        column.addView(snowWrap);

        column.addView(section(Text.ACCOUNT));
        LinearLayout account = card();
        account.addView(idRow(Text.ACCOUNT_ID, Account.id()));
        account.addView(line());
        account.addView(idRow(Text.ACCOUNT_SEC_ID, Account.secId()));
        column.addView(wrap(account));

        column.addView(section(Text.PROFILE_VIEW));
        LinearLayout look = card();
        look.addView(toggleRow("view_compact", Text.NEW_PROFILE, Flags.isOn(Flags.KEY_NEW_PROFILE), on -> {
            Flags.set(Flags.KEY_NEW_PROFILE, on);
        }));
        look.addView(quiet(Text.NEW_PROFILE_NOTE));
        column.addView(wrap(look));

        column.addView(section(Text.REGION));
        LinearLayout head = card();
        head.addView(switchRow());
        column.addView(wrap(head));

        column.addView(section(Text.COUNTRY));
        LinearLayout countries = card();
        countries.addView(countryHead());
        column.addView(wrap(countries));

        column.addView(section(Text.FEED));
        LinearLayout feed = card();
        feed.addView(toggleRow("visibility_off", Text.HIDE_LIVE, Feed.hides(Feed.KEY_LIVE), on -> {
            Feed.setHides(Feed.KEY_LIVE, on);
        }));
        feed.addView(line());
        feed.addView(toggleRow("image", Text.HIDE_PHOTOS, Feed.hides(Feed.KEY_PHOTOS), on -> {
            Feed.setHides(Feed.KEY_PHOTOS, on);
        }));
        feed.addView(line());
        feed.addView(liveToggleRow("visibility_off",Text.HIDE_STORIES,Feed.hides(Feed.KEY_STORIES),on->{
            Feed.setHides(Feed.KEY_STORIES,on);
        }));
        column.addView(wrap(feed));

        column.addView(section(Text.SIMPLE_FEED));
        LinearLayout simpler = card();
        simpler.addView(liveToggleRow("view_compact", Text.SIMPLE_FEED, SimpleFeed.isOn(), on -> {
            SimpleFeed.set(this, on);
        }));
        simpler.addView(quiet(Text.SIMPLE_FEED_NOTE));
        column.addView(wrap(simpler));

        column.addView(section(Text.DATE_FILTER));
        LinearLayout dates = card();
        LinearLayout datesHead = row();
        datesHead.addView(icon("schedule"));
        datesHead.addView(label(Text.DATE_FILTER), grow());
        final TextView datesNow = detail(FeedDates.describe(FeedDates.hours()));
        datesNow.setTextColor(skin.text);
        datesHead.addView(datesNow);
        dates.addView(sized(datesHead, 52));
        String[] limits = new String[FeedDates.HOURS.length];
        int limitAt = 0;
        for (int i = 0; i < limits.length; i++) {
            limits[i] = FeedDates.describe(FeedDates.HOURS[i]);
            if (FeedDates.HOURS[i] == FeedDates.hours()) limitAt = i;
        }
        dates.addView(chips(limits, limitAt, index -> {
            FeedDates.setHours(FeedDates.HOURS[index]);
            datesNow.setText(FeedDates.describe(FeedDates.HOURS[index]));
        }));
        dates.addView(caption(Text.DATE_FILTER_NOTE));
        column.addView(wrap(dates));

        column.addView(section(Text.VIDEO));
        LinearLayout video = card();
        LinearLayout speedHead = row();
        speedHead.addView(icon("speed"));
        speedHead.addView(label(Text.PLAYER_SPEED), grow());
        final TextView speedNow = detail(PlayerTools.speed() + "\u00D7");
        speedNow.setTextColor(skin.text);
        speedHead.addView(speedNow);
        video.addView(sized(speedHead, 52));
        final float[] speeds = {1f, 1.5f, 2f, 3f};
        int speedAt = 4;
        for (int i = 0; i < speeds.length; i++) if (Math.abs(PlayerTools.speed() - speeds[i]) < 0.01f) speedAt = i;
        video.addView(segmented(new String[] {"1\u00D7", "1.5\u00D7", "2\u00D7", "3\u00D7", "\u2026"}, speedAt, index -> {
            if (index == 4) { PlayerTools.choose(this, this::rebuild); return; }
            PlayerTools.setSpeed(speeds[index]);
            speedNow.setText(speeds[index] + "\u00D7");
        }));
        video.addView(toggleRow("lock", Text.SPEED_LOCK, Flags.isOn(Flags.KEY_SPEED_LOCK), on -> {
            Flags.set(Flags.KEY_SPEED_LOCK, on);
        }));

        column.addView(wrap(video));

        column.addView(section(Text.FPS));
        LinearLayout fps = card();
        String rate = Rate.name();
        String[] rates = new String[Rate.CHOICES.length];
        int rateAt = 0;
        for (int i = 0; i < Rate.CHOICES.length; i++) {
            rates[i] = Rate.CHOICES[i].length() == 0 ? Text.FPS_AUTO : Rate.CHOICES[i];
            if (Rate.CHOICES[i].equals(rate)) rateAt = i;
        }
        fps.addView(segmented(rates, rateAt, index -> {
            Rate.choose(Rate.CHOICES[index]);
            markChanged();
        }));
        fps.addView(quiet(Text.FPS_ABOUT));
        if (!Rate.reachable(this)) fps.addView(quiet(Text.FPS_UNSUPPORTED));
        column.addView(wrap(fps));

        // copying part of a comment and links in comments are simply on: whoever doesn't want them doesn't use them
        column.addView(section(BURN));
        LinearLayout burn = card();
        burn.addView(liveToggleRow("eye_open", Text.DIM, Dim.isConfigured(), on -> {
            Dim.setEnabled(on);
            rebuildAfterSwitchAnimation();
        }));
        if (Dim.isConfigured()) {
            burn.addView(line());
            burn.addView(slider("contrast", Text.DIM_HOW, Dim.strength(), 100, 0, "%", value -> Dim.setStrength(value)));
            burn.addView(line());
            burn.addView(toggleRow("visibility_off", Text.KEEP_BAR, NavBar.isKept(), on -> {
                NavBar.setKept(on);
            }));
        }
        burn.addView(quiet(Local.of("Иконка в ленте включает и выключает приглушение на лету.")));
        column.addView(wrap(burn));

        column.addView(section(Text.DOWNLOADS));
        LinearLayout downloads = card();
        downloads.addView(liveToggleRow("download", Text.DOWNLOAD_WINDOW, VideoActions.windowOn(), VideoActions::setWindow));
        downloads.addView(quiet(Text.DOWNLOAD_WINDOW_NOTE));
        downloads.addView(line());
        LinearLayout qualityHead = row();
        qualityHead.addView(icon("image"));
        qualityHead.addView(label(Text.FRAME_QUALITY), grow());
        downloads.addView(sized(qualityHead, 52));
        final int[] qualities = {480, 720, 1080};
        int qualityAt = FrameCapture.quality() == 480 ? 0 : FrameCapture.quality() == 1080 ? 2 : 1;
        downloads.addView(segmented(new String[] {"480p", "720p", "1080p"}, qualityAt, index ->
                AccountAppearance.prefs(this).edit().putInt(FrameCapture.KEY, qualities[index]).apply()));
        downloads.addView(toggleRow("image", Text.NO_WATERMARK, Download.isEnabled(), on -> {
            Download.setEnabled(on);
        }));
        downloads.addView(line());
        downloads.addView(toggleRow("download", Text.DOWNLOAD_ALWAYS, Download.isAlways(),
                Download::setAlways));
        downloads.addView(line());
        downloads.addView(toggleRow("place", Text.SAVE_AVATARS_ON, Avatars.isEnabled(),
                Avatars::setEnabled));
        downloads.addView(line());
        downloads.addView(toggleRow("star", Text.SAVE_STICKERS_ON, Stickers.isEnabled(),
                Stickers::setEnabled));
        column.addView(wrap(downloads));

        column.addView(section(Text.BACKUP));
        LinearLayout backup = card();
        backup.addView(actionRow("upload", Text.BACKUP_EXPORT, Text.BACKUP_EXPORT_NOTE,
                this::createBackup));
        backup.addView(line());
        backup.addView(actionRow("download", Text.BACKUP_IMPORT, Text.BACKUP_IMPORT_NOTE,
                this::pickBackup));
        backup.addView(line());
        backup.addView(actionRow("restore", Text.BACKUP_RESET, Text.BACKUP_RESET_NOTE,
                this::pickResetGroup));
        column.addView(wrap(backup));

        column.addView(section(Text.STREAKS));
        final java.util.List<Streaks.StreakInfo> activeStreaks = Streaks.listStreaks();
        int greyStreaks = 0;
        int excludedStreaks = 0;
        for (Streaks.StreakInfo s : activeStreaks) {
            if ("SECONDARY_ACTIVE".equals(s.state)) greyStreaks++;
            if (s.excluded) excludedStreaks++;
        }

        LinearLayout streakHero = card();
        streakHero.addView(streakHeroRow());
        streakHero.addView(line());
        streakHero.addView(streakActiveRow(activeStreaks, greyStreaks, excludedStreaks));
        column.addView(wrap(streakHero));

        LinearLayout streakSettings = card();
        streakSettings.addView(actionRow("schedule", Local.of("Время отправки"),
                StreakSchedule.label(), () -> StreakSchedule.choose(this, this::rebuild)));
        streakSettings.addView(line());
        streakSettings.addView(liveToggleRow("tune", Local.of("Только серые огоньки"),
                Streaks.isGreyOnly(), on -> {
                    Streaks.setGreyOnly(on);
                    rebuildAfterSwitchAnimation();
                }));
        streakSettings.addView(line());
        streakSettings.addView(liveToggleRow("repeat", Local.of("Случайный стикер"),
                Streaks.isRandomSticker(), on -> {
                    Streaks.setRandomSticker(on);
                    rebuildAfterSwitchAnimation();
                }));
        streakSettings.addView(line());
        streakSettings.addView(stickerHead());
        if (streakOpen) {
            streakSettings.addView(line());
            streakSettings.addView(stickerChoices());
        }
        View streakSettingsWrap = wrap(streakSettings);
        streakSettingsWrap.setPadding(edge(), dp(6), edge(), dp(6));
        column.addView(streakSettingsWrap);

        LinearLayout streakAction = card();
        streakAction.addView(actionRow("bolt", Text.STREAK_ALL, null,
                () -> Popup.ask(this, Text.STREAK_ALL, Text.STREAK_ALL_ASK,
                        Text.STREAK_ALL_SEND, () -> Streaks.sendAll(this),
                        Text.CANCEL, null, null, null)));
        View streakActionWrap = wrap(streakAction);
        streakActionWrap.setPadding(edge(), dp(6), edge(), dp(6));
        column.addView(streakActionWrap);

        column.addView(section(Text.NOTIFICATIONS));
        LinearLayout notifications=card();
        notifications.addView(liveToggleRow("chat",Text.NOTIFY_MESSAGES,ModNotifications.option(0),on->{ModNotifications.set(ModNotifications.MESSAGES,on);if(!on)rebuildAfterSwitchAnimation();}));
        notifications.addView(liveToggleRow("notifications",Text.NOTIFY_PROMOS,ModNotifications.option(1),on->{ModNotifications.set(ModNotifications.PROMOS,on);if(!on)rebuildAfterSwitchAnimation();}));
        notifications.addView(liveToggleRow("notifications",Text.NOTIFY_OTHER,ModNotifications.option(2),on->{ModNotifications.set(ModNotifications.OTHER,on);if(!on)rebuildAfterSwitchAnimation();}));
        notifications.addView(liveToggleRow("notifications_off",Text.NOTIFY_NO_PROMPTS,ModNotifications.noPrompts(),on->{AccountAppearance.prefs(this).edit().putBoolean(ModNotifications.NO_PROMPTS,on).apply();ModNotifications.reload();}));
        notifications.addView(actionRow("settings",Text.NOTIFY_SETTINGS,null,()->ModNotifications.settings(this)));
        column.addView(wrap(notifications));

        column.addView(section(Text.DIAGNOSTICS));
        LinearLayout diagnostics = card();
        diagnostics.addView(liveToggleRow("bug_report", Local.of("Краш-репорт"), CrashReports.enabled(this),
                on -> CrashReports.set(this, on)));
        diagnostics.addView(quiet(Local.of("Если включено, при вылете сохраняет причину краша в папку Загрузки/TikFlow и показывает уведомление.")));
        diagnostics.addView(line());
        final boolean logActive = FullLogger.isRunning();
        diagnostics.addView(actionRow("article",
                logActive ? Local.of("Полный лог - Стоп") : Local.of("Полный лог - Старт"),
                null,
                () -> {
                    if (FullLogger.isRunning()) FullLogger.stop(this);
                    else FullLogger.start(this);
                    rebuild();
                }));
        if (DevMode.isOn()) addDeveloperRows(diagnostics);
        column.addView(wrap(diagnostics));

        // from LotusTok (@saintcursed), with the ghost and long comments from the TT Extras plugin
        // the interface editor is held back until it is reliable: built, not shown
        if (EDITOR_READY) column.addView(section(EDITOR));
        LinearLayout editor = card();
        editor.addView(actionRow("tune", Local.of("Открыть редактор"), Local.of("Нажми на что угодно в TikTok, чтобы спрятать, сдвинуть или перекрасить"), () -> {
            ViewEditor.begin();
            Toast.makeText(this, Local.of("Откройте нужный экран TikTok"), Toast.LENGTH_LONG).show();
            finish();
        }));
        editor.addView(line());
        editor.addView(actionRow("block", Local.of("Сбросить все правки"), Integer.toString(ViewEditor.count()), () -> {
            ViewEditor.resetAll();
            rebuild();
        }));
        if (EDITOR_READY) column.addView(wrap(editor));

        column.addView(section(CLEAN_LINKS));
        LinearLayout clean = card();
        clean.addView(toggleRow("link", Local.of("Ссылки без слежки"), ShareLinks.enabled(), on -> ShareLinks.setEnabled(on)));
        clean.addView(quiet(Local.of("«Копировать ссылку» даёт голый адрес видео: без метки, кто поделился, и без «ответь другу» у того, кто откроет.")));
        column.addView(wrap(clean));

        column.addView(section(MOTION_BLUR));
        LinearLayout blur = card();
        blur.addView(liveToggleRow("animation", MOTION_BLUR, MotionBlur.on(), on -> {
            MotionBlur.set(on);
            markChanged();
            rebuildAfterSwitchAnimation();
        }));
        blur.addView(quiet(android.os.Build.VERSION.SDK_INT >= 31
                ? Local.of("Всё, что листается, размывается по направлению движения: лента, профиль, чаты, комментарии. Видео после включения размывается со следующего запуска TikTok.")
                : Local.of("Нужен Android 12 или новее.")));
        if (MotionBlur.on()) blur.addView(slider("tune", Local.of("Сила"), MotionBlur.strength(), 100, 0, "%",
                value -> MotionBlur.setStrength(value)));
        View blurWrap = wrap(blur);
        blurWrap.setPadding(edge(), dp(12), edge(), dp(6));
        column.addView(blurWrap);

        column.addView(section(REPOSTS));
        LinearLayout reposts = card();
        reposts.addView(actionRow("repeat", Local.of("Удалить все мои репосты"), Local.of("Все репосты пропадут из профиля"), () -> RepostPurge.begin(this)));
        column.addView(wrap(reposts));

        column.addView(section(GHOST));
        LinearLayout ghost = card();
        ghost.addView(liveToggleRow("visibility_off", Local.of("Режим призрака"), Ghost.on(Ghost.KEY), on -> {
            Ghost.set(Ghost.KEY, on);
            markChanged();
            rebuildAfterSwitchAnimation();
        }));
        ghost.addView(quiet(Local.of("Никто не увидит, что ты в сети, читаешь или печатаешь, смотрел историю или профиль. «В сети» спрячется после перезапуска TikTok.")));
        if (Ghost.on(Ghost.KEY)) {
            String[][] parts = {
                    {Ghost.ONLINE, Local.of("Не показывать «в сети»")},
                    {Ghost.READ, Local.of("Не отправлять «прочитано»")},
                    {Ghost.TYPING, Local.of("Не отправлять «печатает»")},
                    {Ghost.STORIES, Local.of("Не отмечать просмотр историй")},
                    {Ghost.PROFILES, Local.of("Не отмечать посещение профилей")}};
            for (String[] part : parts) {
                final String key = part[0];
                ghost.addView(line());
                ghost.addView(liveToggleRow("eye_open", part[1], Ghost.on(key), on -> {
                    Ghost.set(key, on);
                    markChanged();
                }));
            }
        }
        column.addView(wrap(ghost));

    }

    /** A row that opens something, with a word or two beside its name saying what kind of thing it is. */
    private View chipRow(String picture, String title, String[] chips, final Runnable action) {
        LinearLayout row = row();
        row.addView(icon(picture));
        row.addView(label(title));
        LinearLayout marks = new LinearLayout(this);
        marks.setGravity(Gravity.CENTER_VERTICAL);
        for (String word : chips) {
            TextView chip = new TextView(this);
            chip.setText(word);
            chip.setTextColor(onAccent());
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
            chip.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            chip.setPadding(dp(8), dp(3), dp(8), dp(3));
            GradientDrawable back = new GradientDrawable();
            back.setColor(Accent.colour());
            back.setCornerRadius(dp(12));
            chip.setBackground(back);
            LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            place.rightMargin = dp(6);
            marks.addView(chip, place);
        }
        row.addView(marks, grow());
        ImageView chevron = new ImageView(this);
        chevron.setImageDrawable(SettingsGlyph.make("chevron_right", skin.muted()));
        row.addView(chevron, new LinearLayout.LayoutParams(dp(24), dp(24)));
        row.setOnClickListener(v -> action.run());
        return sized(row, 56);
    }

    private void restoreScroll(final int scrollY) {
        if (page == null) return;
        requestedScrollY = Math.max(0, scrollY);
        if (scrollRestore != null) page.removeCallbacks(scrollRestore);
        if (scrollRestoreListener != null && page.getViewTreeObserver().isAlive()) {
            page.getViewTreeObserver().removeOnPreDrawListener(scrollRestoreListener);
            scrollRestoreListener = null;
        }
        if (requestedScrollY == 0) {
            page.scrollTo(0, 0);
            scrollRestore = null;
            return;
        }
        // Restore before the next frame is drawn. A posted scroll runs after
        // the new list has briefly appeared at the top of the screen.
        scrollRestoreListener = new android.view.ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                page.getViewTreeObserver().removeOnPreDrawListener(this);
                scrollRestoreListener = null;
                page.scrollTo(0, requestedScrollY);
                return true;
            }
        };
        page.getViewTreeObserver().addOnPreDrawListener(scrollRestoreListener);
    }

    /**
     * The bar that says a restart is due, pinned to the foot of the screen.
     *
     * It sits in the root frame rather than in the column, so it stays put
     * while the page scrolls under it, and it is built again on every rebuild
     * because the accent it is painted with may be what just changed.
     */
    private void showRestartBar() {
        if (pending && restartBar == null) {
            restartBar = restartBar();
            FrameLayout.LayoutParams floating = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
            floating.setMargins(dp(12), 0, dp(12), dp(12) + navigationBar());
            root.addView(restartBar, floating);
            Motion.rise(restartBar);
        }
        if (pending && restartBar instanceof LinearLayout) {
            LinearLayout bar = (LinearLayout)restartBar;
            styleRestartBar(bar);
            restartSymbol.colour(Accent.colour());
            restartWhy.setTextColor(skin.text);
            restartAction.setTextColor(onAccent());
            restartBackground.setColor(Accent.colour());
        }
        // Keep an existing bar in place: rebuilding rows must not replay its entrance.
        if (!pending && restartBar != null) {
            restartBar.animate().withEndAction(null).cancel();
            root.removeView(restartBar);
            restartBar = null;
            restartSymbol=null;restartWhy=null;restartAction=null;restartBackground=null;
        }
        column.setPadding(0, statusBar(), 0,
                dp(32) + (pending ? dp(92) + navigationBar() : 0));
    }

    /** The restart bar floats: a rounded tonal container with the accent laid over it. */
    private void styleRestartBar(LinearLayout bar) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(Expressive.mix(skin.card, Accent.colour(), 0.22f));
        shape.setCornerRadius(dp(28));
        bar.setBackground(shape);
        bar.setElevation(dp(6));
    }

    /** A setting changed: redraw, and from now on the bar is up. */
    /** Something that needs a restart was changed on another screen: the store, say. */
    static void restartOwed() {
        pending = true;
        Unsaved.other();
    }

    void markChanged() {
        // not simply "yes": put everything back as it was and there is
        // nothing left for a restart to apply
        pending = Unsaved.after(this);
        showRestartBar();
    }

    @Override
    public boolean dispatchTouchEvent(android.view.MotionEvent event) {
        // what the settings were before this tap changed any of them
        if (event != null && event.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) {
            Unsaved.look(this);
        }
        return super.dispatchTouchEvent(event);
    }

    /** A live preview based on the identity TikTok has loaded for this account. */

    private static String fpsName(String which) {
        if (which == null || which.length() == 0) return Text.FPS_AUTO;
        return String.format(Text.FPS_LOCKED, which + " FPS");
    }

    private void rebuildAfterSwitchAnimation() {
        if (rebuildQueued) column.removeCallbacks(delayedRebuild);
        else rebuildQueued = true;
        column.postDelayed(delayedRebuild, M3Switch.ANIMATION_DURATION_MS);
    }

    // ----------------------------------------------------------- the rows

    private View switchRow() {
        LinearLayout row = row();
        final View lead = icon("language", true, 40);
        if (lead instanceof Expressive.Badge) ((Expressive.Badge) lead).set(TikFlow.isEnabled(), false);
        row.addView(lead);
        row.addView(label(Text.CHANGE_REGION), grow());

        final M3Switch toggle = new M3Switch(this);
        toggle.colours(Accent.colour(), skin.muted(), skin.card);
        toggle.setChecked(TikFlow.isEnabled());
        toggle.setOnChanged(checked -> {
            if (lead instanceof Expressive.Badge) ((Expressive.Badge) lead).set(checked, true);
            TikFlow.setEnabled(checked);
            markChanged();
            rebuildAfterSwitchAnimation();
        });
        row.addView(toggle);

        row.setOnClickListener(v -> {
            toggle.performClick();
        });
        return sized(row, 52);
    }

    private View countryHead() {
        String[] current = TikFlow.current();
        LinearLayout row = row();
        row.addView(flag(current[TikFlow.ISO]));
        row.setAlpha(TikFlow.isEnabled() ? 1f : 0.4f);

        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        text.addView(label(TikFlow.name(current)));
        text.addView(detail(current[TikFlow.CARRIER] + "  ·  " + current[TikFlow.MCCMNC]
                + "  ·  " + current[TikFlow.ISO].toUpperCase(Locale.US)));
        row.addView(text, grow());
        row.addView(away());

        // the countries are a screen of their own, with a search, not a list unfolding here
        if (TikFlow.isEnabled()) row.setOnClickListener(v -> showCountries());
        return sized(row, 60);
    }

    private View countryRow(final String[] country) {
        boolean selected = country[TikFlow.ISO].equals(TikFlow.iso());
        LinearLayout row = row();
        row.addView(flag(country[TikFlow.ISO]));

        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        text.addView(label(TikFlow.name(country)));
        text.addView(detail(country[TikFlow.CARRIER] + "  ·  " + country[TikFlow.MCCMNC]
                + "  ·  " + country[TikFlow.ISO].toUpperCase(Locale.US)));
        row.addView(text, grow());

        if (selected) row.addView(new Check(this, Accent.colour()));

        row.setOnClickListener(v -> {
            TikFlow.setIso(country[TikFlow.ISO]);
            markChanged();
            goBack();
        });
        return sized(row, 60);
    }

    /**
     * A country's flag, spelled rather than drawn.
     *
     * The two letters of a country's code have twin characters in the regional
     * indicator block, and a pair of those is a flag -- so `ru` becomes the
     * Russian flag with no picture involved, in whichever emoji font is on.
     * Which is also why it is worth having: with an emoji pack chosen in the
     * settings above, these are that pack's flags.
     */
    private View flag(String iso) {
        TextView view = new TextView(this);
        StringBuilder out = new StringBuilder();
        String code = iso.toUpperCase(Locale.US);
        // the land of unlearned lessons flies a book
        if ("XX".equals(code)) { out.append("\uD83D\uDCDA"); code = ""; }
        // Atlantis under the sea, the pirates under their own flag
        if ("XA".equals(code)) { out.append("\uD83D\uDD31"); code = ""; }
        if ("XP".equals(code)) { out.append("\uD83C\uDFF4\u200D\u2620\uFE0F"); code = ""; }
        for (int i = 0; i < code.length() && i < 2; i++) {
            int letter = code.charAt(i) - 'A';
            if (letter < 0 || letter > 25) return spacer();
            out.appendCodePoint(0x1F1E6 + letter);
        }
        view.setText(out.toString());
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        view.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams size =
                new LinearLayout.LayoutParams(dp(34), ViewGroup.LayoutParams.WRAP_CONTENT);
        size.rightMargin = dp(10);
        view.setLayoutParams(size);
        return view;
    }

    private View spacer() {
        View view = new View(this);
        view.setLayoutParams(new LinearLayout.LayoutParams(dp(34), 1));
        return view;
    }

    private View disclosure(boolean expanded, String key) {
        renderDisclosureKey=expanded ? key : null;
        Chevron arrow=new Chevron(this,skin.muted(),expanded,key.equals(disclosureKey));
        disclosureArrows.put(key,arrow);return arrow;
    }

    private View accentHead() {
        LinearLayout row = row();
        row.addView(icon("palette"));
        row.addView(label(Text.ACCENT_COLOUR), grow());
        row.addView(new Dot(this, Accent.colour(), false));

        row.addView(disclosure(accentOpen,"accentOpen"));

        row.setOnClickListener(v -> {
            disclosureKey = "accentOpen";
            accentOpen = !accentOpen;
            rebuildAfterReveal(accentOpen);
        });
        return sized(row, 52);
    }

    private View themeColoursHead() {
        LinearLayout row = row();
        row.addView(icon("tune"));
        row.addView(label(Text.THEME_COLOURS), grow());
        row.addView(disclosure(themeColoursOpen,"themeColoursOpen"));
        row.setContentDescription(Text.THEME_COLOURS);
        row.setFocusable(true);
        row.setOnClickListener(v -> {
            disclosureKey = "themeColoursOpen";
            themeColoursOpen = !themeColoursOpen;
            rebuildAfterReveal(themeColoursOpen);
        });
        return sized(row, 52);
    }

    /** Something to press, rather than a row that happens to do something. */
    private View button(String title, final Runnable action) {
        TextView view = new TextView(this);
        view.setText(title);
        view.setTextColor(onAccent());
        view.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        view.setGravity(Gravity.CENTER);
        view.setOnClickListener(v -> action.run());
        LinearLayout holder = new LinearLayout(this);
        // 40dp, fully round, label large; the margin around it still answers the finger
        M3Type.line(view, 14, 0.1f);
        view.setPadding(dp(16), 0, dp(16), 0);
        view.setBackground(Expressive.tile(this, Accent.colour(), 0x33FFFFFF, dp(20), dp(20), dp(8)));
        holder.setPadding(edge(), dp(12), edge(), dp(16));
        holder.setOnClickListener(v -> action.run());
        holder.addView(view, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(40)));
        return holder;
    }

    private View mover(boolean up, boolean can, final Runnable action) {
        android.widget.FrameLayout target=new android.widget.FrameLayout(this);
        Chevron arrow=new Chevron(this,can?skin.text:skin.muted(),up,false);
        android.widget.FrameLayout.LayoutParams image=new android.widget.FrameLayout.LayoutParams(dp(24),dp(24),Gravity.CENTER);
        target.addView(arrow,image);
        target.setLayoutParams(new LinearLayout.LayoutParams(dp(48),dp(48)));
        target.setContentDescription(up ? Local.of("Выше") : Local.of("Ниже"));
        target.setEnabled(can);
        if (can) {Motion.press(target);target.setOnClickListener(v -> action.run());}
        return target;
    }

    // ------------------------------------------- the typing animation's own settings

    private android.content.SharedPreferences animPrefs() {
        return getSharedPreferences("tikflow_text_animation", MODE_PRIVATE);
    }

    private static String ta(String ru) {
        return dev.tikflow.textanim.Strings.t(ru);
    }

    /** A small heading inside the typing section; not a section of its own, so it is not on the shelves. */
    private TextView subhead(String words) {
        TextView view = new TextView(this);
        view.setText(words);
        view.setTextColor(accentInk());
        M3Type.titleSmall(view);
        view.setPadding(dp(32), dp(18), dp(24), dp(8));
        return view;
    }

    private View animToggle(String picture, String key, String title, boolean fallback) {
        return toggleRow(picture, title, animPrefs().getBoolean(key, fallback),
                on -> animPrefs().edit().putBoolean(key, on).apply());
    }

    private View animSlider(String picture, String key, String title, int least, int most, int fallback, String unit) {
        int now = Math.max(least, Math.min(most, animPrefs().getInt(key, fallback)));
        return slider(picture, title, now - least, most - least, least, unit,
                value -> animPrefs().edit().putInt(key, value + least).apply());
    }

    private View animChoice(String picture, String key, String title, final String[] names, int fallback) {
        int now = Math.max(0, Math.min(names.length - 1, animPrefs().getInt(key, fallback)));
        return actionRow(picture, title, names[now], () -> new ModDialog.Builder(this).setItems(names, (dialog, index) -> {
            animPrefs().edit().putInt(key, index).apply();
            rebuild();
        }).show());
    }

    /** What the animation's own screen had, as rows of this one, in its look and theme. */
    private void textAnimationCards() {
        column.addView(subhead(ta("Свечение текста (Glow)")));
        LinearLayout glow = card();
        glow.addView(animToggle("flare", "glow", ta("Свечение недавних букв (1.5 сек)"), false));
        glow.addView(animChoice("palette", "glow_mode", ta("Цвет / Режим свечения"), new String[] {
                ta("Радужный перелив (Rainbow)"), ta("Розовый TikTok (#FE2C55)"), ta("Бирюзовый TikTok (#25F4EE)"),
                Local.of("Цвет акцента"), ta("Золотой неоновый"), ta("Белый неоновый"), ta("Зеленый неоновый"),
                ta("Фиолетовый неоновый")}, 0));
        glow.addView(animToggle("format_color_fill", "gradient_text", ta("Градиентный текст"), false));
        column.addView(wrap(glow));

        column.addView(subhead(ta("Появление букв")));
        LinearLayout come = card();
        come.addView(animToggle("expand_more", "slide", ta("Въезд букв сверху"), true));
        come.addView(animToggle("add", "scale", ta("Плавное появление (масштаб)"), true));
        come.addView(animSlider("speed", "duration", ta("Скорость падения буквы (мс)"), 80, 500, 260, ""));
        come.addView(animSlider("animation", "tilt", ta("Наклон при появлении (°)"), 0, 40, 0, "°"));
        come.addView(animToggle("visibility_off", "blur", ta("Размытие при появлении"), true));
        come.addView(animSlider("tune", "blur_dp", ta("Сила размытия"), 1, 30, 6, ""));
        come.addView(animChoice("timeline", "easing", ta("Кривая движения"), new String[] {ta("Мягкая"), ta("Линейная"),
                ta("Кубическая"), ta("С перелётом"), ta("Пружина"), ta("Отскок")}, 4));
        column.addView(wrap(come));

        column.addView(subhead(ta("Курсор")));
        LinearLayout caret = card();
        caret.addView(animToggle("edit", "caret", ta("Плавающий курсор"), true));
        caret.addView(animToggle("animation", "liquid", ta("Жидкий режим (растяжение и прыжки)"), true));
        caret.addView(animSlider("speed", "caret_speed", ta("Скорость курсора"), 5, 100, 25, ""));
        caret.addView(animToggle("visibility", "blink", ta("Мягкое мигание курсора"), true));
        column.addView(wrap(caret));

        column.addView(subhead(ta("Искры и стирание символов")));
        LinearLayout sparks = card();
        sparks.addView(animToggle("flare", "particles", ta("Искры при стирании"), true));
        sparks.addView(animChoice("star", "style", ta("Стиль искр"), new String[] {ta("Пыль / Искры"), ta("Снежинки"),
                ta("Лепестки сакуры"), ta("Буквы"), ta("Падение с физикой"), ta("Песок по форме буквы"), ta("Дым"),
                ta("Пузыри"), ta("Штрихи-искры")}, 0));
        sparks.addView(animChoice("palette", "spark_palette", ta("Цвета искр"), new String[] {
                ta("TikTok (Розовый + Бирюзовый)"), ta("Неон (Фиолетовый + Синий)"), ta("Огонь (Красный + Золотой)"),
                ta("Радужные искры"), ta("Цвет текста")}, 0));
        sparks.addView(animSlider("tune", "amount", ta("Количество искр"), 1, 12, 6, ""));
        sparks.addView(animToggle("restore", "ghosts", ta("Плавное исчезновение буквы"), true));
        sparks.addView(animToggle("bolt", "haptic", ta("Виброотклик при удалении"), false));
        column.addView(wrap(sparks));

        column.addView(subhead(ta("Искры при отправке")));
        LinearLayout send = card();
        send.addView(animToggle("upload", "send_particles", ta("Искры при отправке"), true));
        send.addView(animToggle("check", "send_guess", ta("Угадывать отправку по очистке поля"), true));
        send.addView(animChoice("flare", "send_preset", ta("Эффект отправки"), dev.tikflow.textanim.Particles.sendPresetNames(true), 1));
        send.addView(animChoice("palette", "send_palette", ta("Цвета отправки"), dev.tikflow.textanim.Particles.sendPaletteNames(true), 0));
        send.addView(animChoice("text_fields", "send_shape", ta("Во что превращаются буквы"), dev.tikflow.textanim.Particles.sendShapeNames(true), 0));
        send.addView(animSlider("tune", "send_amount", ta("Частиц с буквы при отправке"), 1, 8, 4, ""));
        send.addView(animSlider("speed", "send_speed", ta("Скорость частиц отправки (%)"), 40, 300, 100, "%"));
        send.addView(animSlider("animation", "send_swirl", ta("Закрутка вихря (%)"), 0, 250, 100, "%"));
        send.addView(animChoice("swap_horiz", "send_dir", ta("Направление вихря"), new String[] {ta("По часовой"),
                ta("Против часовой"), ta("Вперемешку")}, 0));
        column.addView(wrap(send));
    }

    /** Where the colour circles were scrolled: kept across the rebuild a pick causes. */
    private static int seedScroll;

    /** Material colours like the phone's wallpaper picker: the wallpaper's first, then seeds. */
    private View seedPicker() {
        android.widget.HorizontalScrollView scroll = new android.widget.HorizontalScrollView(this) {
            @Override
            protected void onScrollChanged(int l, int t, int oldl, int oldt) {
                super.onScrollChanged(l, t, oldl, oldt);
                seedScroll = l;
            }
        };
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout circles = new LinearLayout(this);
        circles.setPadding(dp(12), dp(10), dp(12), dp(10));
        final boolean dark = Themes.isDark();
        final int chosen = MaterialSeeds.seed();
        for (final int seed : MaterialSeeds.SEEDS) {
            final int[] colours = MaterialSeeds.swatch(seed, dark);
            View circle = new View(this) {
                final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
                final android.graphics.RectF box = new android.graphics.RectF();
                @Override
                protected void onDraw(android.graphics.Canvas canvas) {
                    float cx = getWidth() / 2f, cy = getHeight() / 2f;
                    boolean on = chosen == seed;
                    float r = dp(on ? 20 : 24);
                    box.set(cx - r, cy - r, cx + r, cy + r);
                    paint.setStyle(android.graphics.Paint.Style.FILL);
                    paint.setColor(colours[0]); canvas.drawArc(box, 180, 180, true, paint);
                    paint.setColor(colours[1]); canvas.drawArc(box, 90, 90, true, paint);
                    paint.setColor(colours[2]); canvas.drawArc(box, 0, 90, true, paint);
                    if (on) {
                        paint.setStyle(android.graphics.Paint.Style.STROKE);
                        paint.setStrokeWidth(dp(2));
                        paint.setColor(skin.text);
                        canvas.drawCircle(cx, cy, dp(25), paint);
                    }
                    if (seed == 0) {
                        // the wallpaper's circle: a dot in the middle
                        paint.setStyle(android.graphics.Paint.Style.FILL);
                        paint.setColor(skin.card);
                        canvas.drawCircle(cx, cy, dp(5), paint);
                    }
                }
            };
            circle.setContentDescription(seed == 0 ? Text.ACCENT_WALLPAPER : String.format("#%06X", seed & 0xFFFFFF));
            circle.setOnClickListener(v -> {
                if (MaterialSeeds.seed() == seed) return;
                MaterialSeeds.choose(seed);
                markChanged();
                rebuild();
            });
            LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(dp(56), dp(56));
            size.leftMargin = size.rightMargin = dp(4);
            circles.addView(circle, size);
        }
        scroll.addView(circles);
        scroll.post(() -> scroll.scrollTo(seedScroll, 0));
        return scroll;
    }

    private static int blend(int colour, int into, float how) {
        int red = (int) (((colour >> 16) & 0xFF) * (1 - how) + ((into >> 16) & 0xFF) * how);
        int green = (int) (((colour >> 8) & 0xFF) * (1 - how) + ((into >> 8) & 0xFF) * how);
        int blue = (int) ((colour & 0xFF) * (1 - how) + (into & 0xFF) * how);
        return 0xFF000000 | (red << 16) | (green << 8) | blue;
    }

    // -------------------------------------------------------- the colours

    private View wallpaperRow() {
        final int colour = Accent.fromWallpaper();
        LinearLayout row = row();
        row.addView(icon("wallpaper"));
        row.addView(label(Text.ACCENT_WALLPAPER), grow());
        row.addView(new Dot(this, colour, Accent.isMaterial()));
        row.setOnClickListener(v -> {
            Accent.setMaterial(true);
            markChanged();
            rebuild();
        });
        return sized(row, 52);
    }

    private View aboutInfoRow(String leftTitle, String pillText, String rightSub) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(20), dp(14), dp(20), dp(14));

        TextView left = label(leftTitle);
        left.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        left.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        row.addView(left, grow());

        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setGravity(Gravity.END);

        TextView pill = new TextView(this);
        pill.setText(pillText);
        pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        pill.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        pill.setTextColor(skin.text);
        pill.setGravity(Gravity.CENTER);
        pill.setPadding(dp(12), dp(5), dp(12), dp(5));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(skin.dark() ? 0xFF222224 : 0xFFE8E8EC);
        bg.setCornerRadius(dp(999));
        pill.setBackground(bg);
        LinearLayout.LayoutParams pillLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pillLp.gravity = Gravity.END;
        right.addView(pill, pillLp);

        if (rightSub != null && !rightSub.isEmpty()) {
            TextView sub = new TextView(this);
            sub.setText(rightSub);
            sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            sub.setTextColor(skin.muted());
            sub.setGravity(Gravity.END);
            LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            subLp.gravity = Gravity.END;
            subLp.topMargin = dp(4);
            right.addView(sub, subLp);
        }

        row.addView(right);
        return row;
    }

    private View aboutDivider() {
        View v = new View(this);
        v.setBackgroundColor(skin.dark() ? 0x1AFFFFFF : 0x1A000000);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
        lp.leftMargin = dp(20);
        lp.rightMargin = dp(20);
        v.setLayoutParams(lp);
        return v;
    }

    private void aboutModPage() {
        AboutHeroCard hero = new AboutHeroCard(this);
        LinearLayout.LayoutParams heroLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(220));
        heroLp.leftMargin = dp(16);
        heroLp.rightMargin = dp(16);
        heroLp.topMargin = dp(4);
        heroLp.bottomMargin = dp(14);
        column.addView(hero, heroLp);

        LinearLayout infoCard = card();
        infoCard.addView(aboutInfoRow(Version.BRAND, "v" + Version.MOD, Version.BUILD_DATE));
        infoCard.addView(line());
        infoCard.addView(aboutInfoRow(Local.of("Версия TikTok"), Version.TIKTOK, "TikTok for Android"));
        infoCard.addView(line());
        infoCard.addView(aboutInfoRow(Local.of("Автор"), "Art3x3 / Opt1maL", Version.BRAND));
        column.addView(wrap(infoCard));

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams btnRowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        btnRowLp.leftMargin = dp(16);
        btnRowLp.rightMargin = dp(16);
        btnRowLp.topMargin = dp(14);

        btnRow.addView(aboutPillButton("link", "Telegram", () -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://t.me/tik_flow")));
            } catch (Throwable ignored) {}
        }), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        View gap = new View(this);
        btnRow.addView(gap, new LinearLayout.LayoutParams(dp(10), 1));

        btnRow.addView(aboutPillButton("info", Local.of("О моде"), () -> {
            if (navigating) return;
            navigating = true;
            Motion.navigate(column, 1f, () -> {
                settingsGroup = ABOUT_DETAILS_PAGE;
                settingsPage = null;
                page.scrollTo(0, 0);
                rebuild();
                navigating = false;
            });
        }), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        column.addView(btnRow, btnRowLp);
    }

    private View aboutPillButton(String iconName, String titleText, Runnable action) {
        LinearLayout btn = new LinearLayout(this);
        btn.setOrientation(LinearLayout.HORIZONTAL);
        btn.setGravity(Gravity.CENTER);
        btn.setMinimumHeight(dp(52));
        btn.setPadding(dp(14), dp(12), dp(14), dp(12));

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(skin.card);
        bg.setCornerRadius(dp(20));
        btn.setBackground(bg);

        View ic = icon(iconName, false, 20);
        LinearLayout.LayoutParams icLp = new LinearLayout.LayoutParams(dp(20), dp(20));
        icLp.rightMargin = dp(8);
        btn.addView(ic, icLp);

        TextView tv = label(titleText);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tv.setSingleLine(true);
        tv.setMaxLines(1);
        tv.setGravity(Gravity.CENTER);
        tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        btn.addView(tv);

        Motion.touch(btn);
        btn.setOnClickListener(v -> action.run());
        return btn;
    }

    private View aboutBulletRow(String text) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.TOP);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        row.setLayoutParams(lp);

        TextView dot = new TextView(this);
        dot.setText("•");
        dot.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        dot.setTextColor(Accent.colour());
        dot.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dotLp.rightMargin = dp(8);
        row.addView(dot, dotLp);

        TextView body = new TextView(this);
        body.setText(text);
        body.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        body.setTextColor(skin.text);
        body.setLineSpacing(dp(2), 1.0f);
        row.addView(body, grow());

        return row;
    }

    private View aboutDetailsSection(String heading, String[] items) {
        LinearLayout c = card();
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(18), dp(20), dp(18));

        TextView head = label(heading);
        head.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        head.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        box.addView(head);

        for (String item : items) {
            box.addView(aboutBulletRow(item));
        }

        c.addView(box);
        return wrap(c);
    }

    private void aboutDetailsPage() {
        column.addView(aboutDetailsSection(Local.of("Что нового"), new String[]{
                Local.of("Улучшенная система оптимизации и контроль расхода батареи."),
                Local.of("Улучшенная система «Видео офлайн»: теперь можно скачивать больше 200 видео за раз, автозагрузка комментариев к скачанным видео."),
                Local.of("Базовые функции: выбор региона, блокировка рекламы, чёрный список, перемотка и скорость, копирование комментариев, сохранение аватаров, защита экрана от выгорания, настройка темы и акцента.")
        }));

        View cut = aboutDetailsSection(Local.of("Что вырезано"), new String[]{
                Local.of("Полностью удалены магазин (TikTok Shop), эфиры (Live), платёжные модули, виджеты и лишние пункты настроек."),
                Local.of("Отключено 121 фоновый сервис, трекер и виджет (телеметрия, KeepAlive, KeepWarm, AppsFlyer, Cast, Live/Shop/PIPO)."),
                Local.of("Удалено 19 лишних нативных .so библиотек, сканер карт Microblink и 195 неиспользуемых языковых пакетов.")
        });
        LinearLayout.LayoutParams cutLp = (LinearLayout.LayoutParams) cut.getLayoutParams();
        if (cutLp == null) cutLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cutLp.topMargin = dp(12);
        column.addView(cut, cutLp);
    }

    /** The inline body expands with the disclosure arrow, as one group. */
    private View appear(View view) {
        boolean animated=!revealAnimationUsed && Motion.enabled(this);
        if(animated)revealAnimationUsed=true;
        DisclosureBody body=new DisclosureBody(this,view,animated);
        if(renderDisclosureKey!=null) {
            java.util.List<DisclosureBody> list=disclosureBodies.get(renderDisclosureKey);
            if(list==null){list=new java.util.ArrayList<>();disclosureBodies.put(renderDisclosureKey,list);}
            list.add(body);
        }
        return body;
    }

    private void rebuildAfterReveal(boolean expanded) {
        if(collapsing)return;
        java.util.List<DisclosureBody> bodies=disclosureBodies.get(disclosureKey);
        if(!expanded && bodies!=null && !bodies.isEmpty() && Motion.enabled(this)) {
            collapsing=true;
            Chevron arrow=disclosureArrows.get(disclosureKey);
            if(arrow!=null)arrow.animate().rotation(0f).setDuration(180L).start();
            final int[] remaining={bodies.size()};
            for(DisclosureBody body:new java.util.ArrayList<>(bodies))body.collapse(()->{
                if(--remaining[0]==0){collapsing=false;revealAnimationRequested=false;disclosureKey=null;rebuild();}
            });
            return;
        }
        revealAnimationRequested=expanded;rebuild();disclosureKey=null;
    }







    private static final int CREATE_BACKUP = 0x4D42; // "MB"
    private static final int PICK_BACKUP = 0x4D49;   // "MI"

    private void createBackup() {
        try {
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("application/json");
            intent.putExtra(Intent.EXTRA_TITLE, "tikflow-settings.json");
            startActivityForResult(intent, CREATE_BACKUP);
        } catch (Throwable error) {
            Toast.makeText(this, String.valueOf(error), Toast.LENGTH_LONG).show();
        }
    }

    private void pickBackup() {
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("application/json");
            startActivityForResult(intent, PICK_BACKUP);
        } catch (Throwable error) {
            Toast.makeText(this, String.valueOf(error), Toast.LENGTH_LONG).show();
        }
    }

    private void reviewBackup(final Uri source) {
        Screen.progress(Text.BACKUP_READING, 0);
        Net.away("backup", () -> {
            final Backup.Review review = Backup.review(this, source);
            if (review.fits()) Screen.progressDone(); else Screen.progressGone();
            runOnUiThread(() -> {
                if (!review.fits()) {
                    Screen.say(Text.BACKUP_FAILED);
                    return;
                }
                new ModDialog.Builder(this, skin)
                        .setTitle(Text.BACKUP_IMPORT)
                        .setMessage(Text.backupPreview(review.count()))
                        .setNegativeButton(Text.CANCEL, null)
                        .setPositiveButton(Text.BACKUP_APPLY, (dialog, which) -> {
                            if (Backup.apply(this, review)) {
                                markChanged();
                                rebuild();
                                Screen.say(Text.BACKUP_DONE);
                            } else Screen.say(Text.BACKUP_FAILED);
                        })
                        .show();
            });
        });
    }

    private void pickResetGroup() {
        final String[] groups = {
                Text.RESET_APPEARANCE, Text.RESET_PLAYER, Text.RESET_FEED, Text.RESET_ALL
        };
        try {
            new ModDialog.Builder(this, skin)
                    .setTitle(Text.BACKUP_RESET)
                    .setMessage(Text.BACKUP_RESET_ASK)
                    .setItems(groups, (dialog, chosen) -> askToReset(chosen + 1))
                    .setNegativeButton(Text.CANCEL, null)
                    .show();
        } catch (Throwable error) {
            Toast.makeText(this, String.valueOf(error), Toast.LENGTH_LONG).show();
        }
    }

    private void askToReset(final int group) {
        new ModDialog.Builder(this, skin)
                .setTitle(Text.BACKUP_RESET)
                .setMessage(Text.BACKUP_RESET_ASK)
                .setNegativeButton(Text.CANCEL, null)
                .setPositiveButton(Text.BACKUP_APPLY, (dialog, which) -> {
                    Backup.reset(this, group);
                    markChanged();
                    rebuild();
                })
                .show();
    }

    /** A value between nothing and something, set by dragging. */
    private interface Chosen {
        void at(int value);
    }

    private View slider(String title, int now, int most, final Chosen chosen) {
        return slider(title, now, most, 0, "", chosen);
    }

    /** Ползунок с живым числом: показывает (положение + shift) и единицу измерения. */
    private View slider(String title, int now, int most, final int shift, final String unit, final Chosen chosen) {
        return slider("tune", title, now, most, shift, unit, chosen);
    }

    /** The same, with its own icon in front so no row of the list is left bare. */
    private View slider(String picture, String title, int now, int most, final int shift, final String unit, final Chosen chosen) {
        return slider(picture,title,now,most,shift,unit,chosen,false);
    }
    private View liveSlider(String picture,String title,int now,int most,int shift,String unit,Chosen chosen){
        return slider(picture,title,now,most,shift,unit,chosen,true);
    }
    private View slider(String picture, String title, int now, int most, final int shift, final String unit, final Chosen chosen, final boolean live) {
        return slider(picture, title, now, most, shift, unit, chosen, live, null);
    }

    /** `moving` hears every position while the finger is on it: for a picture that follows. */
    private View slider(String picture, String title, int now, int most, final int shift, final String unit,
                        final Chosen chosen, final boolean live, final Chosen moving) {
        LinearLayout rows = new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        rows.setPadding(dp(16), dp(10), dp(20), dp(10));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(icon(picture));
        head.addView(label(title), new LinearLayout.LayoutParams(0,
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final TextView number = new TextView(this);
        number.setTextColor(accentInk());
        number.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 15);
        number.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        number.setText((Math.min(now, most) + shift) + unit);
        head.addView(number);
        rows.addView(head);

        android.widget.SeekBar bar = new android.widget.SeekBar(this);
        bar.setMax(most);
        bar.setProgress(Math.min(now, most));
        Expressive.slider(bar, Accent.colour(), Expressive.mix(skin.card, skin.text, 0.2f));
        bar.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(android.widget.SeekBar seek, int value, boolean human) {
                number.setText((value + shift) + unit);
                if(human)HapticEngine.playExtended(SettingsActivity.this, HapticEngine.SLIDER_STEP);
                if(live && human)chosen.at(value);
                if(moving != null && human)moving.at(value);
            }

            @Override
            public void onStartTrackingTouch(android.widget.SeekBar seek) {
            }

            @Override
            public void onStopTrackingTouch(android.widget.SeekBar seek) {
                if(!live)chosen.at(seek.getProgress());
            }
        });
        LinearLayout.LayoutParams barSize = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        barSize.leftMargin = dp(56);
        rows.addView(bar, barSize);
        return rows;
    }


    private static final int PICK_PROFILE_BADGE = 0x5450; // "TP"

    private GradientDrawable colourPreview(int colour) {
        GradientDrawable preview = new Design.ColourSample();
        preview.setColor(colour);
        preview.setCornerRadius(dp(12));
        preview.setStroke(dp(1), skin.muted());
        return preview;
    }

    private int contrastingText(int colour) {
        float luminance = (0.299f * Color.red(colour) + 0.587f * Color.green(colour)
                + 0.114f * Color.blue(colour)) / 255f;
        return luminance > 0.55f ? Color.BLACK : Color.WHITE;
    }

    /**
     * A row that is one of several answers to one question.
     *
     * `preview` is null or a typeface name to write the row in.
     */
    private View pickRow(String title, boolean chosen, String preview, final Runnable action) {
        LinearLayout row = row();
        row.setPadding(edge(), 0, edge(), 0);

        TextView name = label(title);
        if (preview != null) {
            try {
                name.setTypeface(android.graphics.Typeface.create(
                        preview, android.graphics.Typeface.NORMAL));
            } catch (Throwable ignored) {
            }
        }
        row.addView(name, grow());
        if (chosen) row.addView(new Check(this, Accent.colour()));
        row.setOnClickListener(v -> action.run());
        return sized(row, 52);
    }

    // ---------------------------------------------------------- the icon

    // ------------------------------------------------------------ choosing

    /** A choice with its name over it, as one tile of the card: the name is not a tile of its own. */
    private View labeled(String words, View control) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        TextView name = new TextView(this);
        name.setText(words);
        name.setTextColor(skin.muted());
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        name.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        name.setPadding(edge() + dp(4), dp(14), edge(), 0);
        tile.addView(name);
        tile.addView(control);
        return tile;
    }

    /**
     * The tilcayo's skins as tiles to scroll through: the picture, its name and who drew it, the one
     * worn ringed. Gold is for supporters: for anybody else it is shown dimmed and says so.
     */
    /** Told which of several was picked. */
    private interface Picked { void picked(int index); }

    /**
     * Material 3 segmented buttons: one outlined row, the chosen part filled
     * and ticked. For a choice of a few, in place of a list or a window.
     */
    private View segmented(final String[] labels, int chosen, final Picked picked) {
        LinearLayout box = new LinearLayout(this);
        box.setPadding(edge(), dp(6), edge(), dp(14));
        final LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        final TextView[] parts = new TextView[labels.length];
        for (int i = 0; i < labels.length; i++) {
            final int index = i;
            TextView part = new TextView(this);
            part.setGravity(Gravity.CENTER);
            part.setSingleLine(true);
            part.setEllipsize(android.text.TextUtils.TruncateAt.END);
            M3Type.line(part, 14, 0.1f);
            part.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            part.setPadding(dp(6), 0, dp(6), 0);
            parts[i] = part;
            part.setOnClickListener(v -> {
                HapticEngine.playExtended(this, HapticEngine.TAB_SWITCH);
                paintSegments(parts, labels, index);
                picked.picked(index);
            });
            LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(0, dp(40), 1f);
            if (i > 0) place.leftMargin = -dp(1);
            row.addView(part, place);
        }
        paintSegments(parts, labels, chosen);
        box.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(40)));
        return box;
    }

    private void paintSegments(TextView[] parts, String[] labels, int chosen) {
        for (int i = 0; i < parts.length; i++) {
            boolean on = i == chosen, first = i == 0, last = i == parts.length - 1;
            GradientDrawable back = new GradientDrawable();
            float r = dp(20);
            back.setCornerRadii(new float[] {first ? r : 0, first ? r : 0, last ? r : 0, last ? r : 0,
                    last ? r : 0, last ? r : 0, first ? r : 0, first ? r : 0});
            back.setColor(on ? accentTonal() : 0);
            back.setStroke(dp(1), skin.muted());
            parts[i].setBackground(back);
            parts[i].setTextColor(on ? skin.text : skin.muted());
            parts[i].setText(on ? "\u2713 " + labels[i] : labels[i]);
        }
    }

    /** Filter chips in a row that scrolls: for a choice of more than fit across. */
    private View chips(final String[] labels, int chosen, final Picked picked) {
        LinearLayout strip = new LinearLayout(this);
        final java.util.List<TextView> all = new java.util.ArrayList<TextView>();
        View chosenChip = null;
        for (int i = 0; i < labels.length; i++) {
            final int index = i;
            TextView chip = new TextView(this);
            chip.setText(labels[i]);
            M3Type.line(chip, 14, 0.1f);
            chip.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(16), 0, dp(16), 0);
            all.add(chip);
            if (i == chosen) chosenChip = chip;
            chip.setOnClickListener(v -> {
                paintChips(all, index);
                picked.picked(index);
            });
            LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(32));
            place.rightMargin = dp(8);
            strip.addView(chip, place);
        }
        paintChips(all, chosen);
        android.widget.HorizontalScrollView scroll = carousel(strip);
        strip.setPadding(edge(), dp(4), edge(), dp(14));
        centre(scroll, chosenChip);
        return scroll;
    }

    private void paintChips(java.util.List<TextView> all, int chosen) {
        for (int i = 0; i < all.size(); i++) {
            boolean on = i == chosen;
            GradientDrawable back = new GradientDrawable();
            back.setCornerRadius(dp(8));
            back.setColor(on ? accentTonal() : 0);
            if (!on) back.setStroke(dp(1), skin.muted());
            all.get(i).setBackground(back);
            all.get(i).setTextColor(on ? skin.text : skin.muted());
        }
    }

    /** The switch inside a row, to move it from somewhere else on the page. */
    private static M3Switch switchIn(View row) {
        if (row instanceof M3Switch) return (M3Switch) row;
        if (row instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) row;
            for (int i = 0; i < group.getChildCount(); i++) {
                M3Switch found = switchIn(group.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    // ------------------------------------------------------------ carousels

    /** A row that scrolls sideways, for choosing one of many by its picture. */
    private android.widget.HorizontalScrollView carousel(LinearLayout strip) {
        final android.widget.HorizontalScrollView scroll = new android.widget.HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        strip.setOrientation(LinearLayout.HORIZONTAL);
        strip.setPadding(dp(10), dp(2), dp(10), dp(14));
        scroll.addView(strip);
        return scroll;
    }

    /** Brought to the middle once laid out, so the chosen one is in sight. */
    private void centre(final android.widget.HorizontalScrollView scroll, final View chosen) {
        if (chosen == null) return;
        scroll.post(() -> scroll.scrollTo(Math.max(0,
                chosen.getLeft() - (scroll.getWidth() - chosen.getWidth()) / 2), 0));
    }

    /** The avatar shapes to choose from. */
    private View avatarShapes() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        LinearLayout head = row();
        head.addView(icon("account_circle"));
        head.addView(label(Text.AVATAR_SHAPE), grow());
        final TextView named = detail(AvatarShape.nameOf(AvatarShape.chosen()));
        named.setTextColor(skin.text);
        head.addView(named);
        box.addView(sized(head, 52));

        LinearLayout strip = new LinearLayout(this);
        final java.util.List<View> chips = new java.util.ArrayList<View>();
        View chosen = null;
        for (final String shape : AvatarShape.ALL) {
            LinearLayout chip = new LinearLayout(this);
            chip.setOrientation(LinearLayout.VERTICAL);
            chip.setGravity(Gravity.CENTER_HORIZONTAL);
            chip.setPadding(dp(10), dp(10), dp(10), dp(8));
            chip.setTag(shape);
            ImageView picture = new ImageView(this);
            picture.setTag("picture");
            chip.addView(picture, new LinearLayout.LayoutParams(dp(36), dp(36)));
            TextView name = new TextView(this);
            name.setText(AvatarShape.nameOf(shape));
            M3Type.line(name, 12, 0.4f);
            name.setGravity(Gravity.CENTER);
            name.setMaxLines(2);
            name.setTag("name");
            name.setPadding(0, dp(6), 0, 0);
            // a width of its own: wrapped to the word, letter spacing cut the last letter off
            chip.addView(name, new LinearLayout.LayoutParams(dp(76), ViewGroup.LayoutParams.WRAP_CONTENT));
            chips.add(chip);
            if (shape.equals(AvatarShape.chosen())) chosen = chip;
            chip.setOnClickListener(v -> {
                if (shape.equals(AvatarShape.chosen())) return;
                AvatarShape.choose(this, shape);
                named.setText(AvatarShape.nameOf(shape));
                shapeChips(chips);
                // a picture already cut keeps its shape until it is cut again
                markChanged();
            });
            Motion.press(chip);
            LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            place.rightMargin = dp(4);
            strip.addView(chip, place);
        }
        shapeChips(chips);
        android.widget.HorizontalScrollView scroll = carousel(strip);
        box.addView(scroll);
        centre(scroll, chosen);
        box.addView(liveToggleRow("animation", Text.AVATAR_SPIN, AvatarShape.spins(), on -> {
            AvatarShape.setSpin(this, on);
        }));
        return box;
    }

    private void shapeChips(java.util.List<View> chips) {
        String now = AvatarShape.chosen();
        for (View chip : chips) {
            boolean on = now.equals(chip.getTag());
            GradientDrawable back = new GradientDrawable();
            back.setCornerRadius(dp(18));
            back.setColor(on ? accentTonal() : 0);
            chip.setBackground(back);
            View picture = chip.findViewWithTag("picture");
            if (picture instanceof ImageView) ((ImageView) picture).setImageBitmap(
                    AvatarShape.picture((String) chip.getTag(), dp(36), on ? Accent.colour() : skin.muted()));
            View name = chip.findViewWithTag("name");
            if (name instanceof TextView) ((TextView) name).setTextColor(on ? skin.text : skin.muted());
        }
    }


    /**
     * What a text colour and a background colour may be.
     *
     * Two ramps rather than one palette: what a background wants is a set of
     * near-blacks and near-whites, and what text wants is the other end. The
     * accent's own dots are bright colours and would be no use for either.
     */
    private static final int[] DARKS = {
            0xFF000000, 0xFF0B0B0F, 0xFF121212, 0xFF161823, 0xFF1B1B1B,
            0xFF0D1B2A, 0xFF12232E, 0xFF1A1423, 0xFF14261C, 0xFF241A1A,
    };

    private static final int[] LIGHTS = {
            0xFFFFFFFF, 0xFFF6F6F6, 0xFFEDEDED, 0xFFE8E4DA, 0xFFDCDCDC,
            0xFFCFD8DC, 0xFFB0B8C4, 0xFF8A8A8A, 0xFF5A5A5A, 0xFF2E2E2E,
    };


    private interface ColourPicked { void set(int colour); }

    private View appearanceColourRow(final String role) {
        final int selected = AppearanceColors.ACCENT.equals(role)
                ? Accent.colour() : AppearanceColors.get(role);
        LinearLayout row = row();
        row.setPadding(edge(), 0, edge(), 0);
        row.addView(label(AppearanceColors.label(role)), grow());
        row.addView(new Dot(this, selected == 0 ? skin.muted() : selected, false));
        TextView value = detail(selected == 0 ? "TikTok" : String.format(Locale.US,
                "#%06X", selected & 0xFFFFFF));
        value.setTextColor(skin.muted());
        LinearLayout.LayoutParams valueParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        valueParams.leftMargin = dp(10);
        row.addView(value, valueParams);
        row.setOnClickListener(v -> askColour(AppearanceColors.label(role),
                selected == 0 ? Accent.TIKTOK : selected, colour -> {
                    AppearanceColors.set(role, colour);
                    markChanged();
                    rebuild();
                }));
        return sized(row, 52);
    }

    private void askColour(String title, int initial, ColourPicked picked) {
        final int[] current = {0xFF000000 | initial};
        final boolean[] syncing = {false};

        android.widget.ScrollView scroller = new android.widget.ScrollView(this);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(8), dp(20), dp(8));
        scroller.addView(content);

        final TextView preview = new TextView(this);
        preview.setGravity(Gravity.CENTER);
        preview.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        preview.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        final android.graphics.drawable.GradientDrawable previewBg = new android.graphics.drawable.GradientDrawable();
        previewBg.setCornerRadius(dp(12));
        previewBg.setStroke(dp(1), (skin.text & 0x00FFFFFF) | 0x33000000);
        preview.setBackground(previewBg);
        LinearLayout.LayoutParams previewParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        previewParams.bottomMargin = dp(8);
        content.addView(preview, previewParams);

        final AccentColourPicker picker = new AccentColourPicker(this, current[0]);
        content.addView(picker, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(220)));

        android.widget.HorizontalScrollView swatches = new android.widget.HorizontalScrollView(this);
        swatches.setHorizontalScrollBarEnabled(false);
        LinearLayout strip = new LinearLayout(this);
        strip.setOrientation(LinearLayout.HORIZONTAL);
        strip.setPadding(0, dp(6), 0, dp(8));
        final java.util.List<Dot> swatchDots = new java.util.ArrayList<>();
        for (int preset : new int[]{0xFFFE2C55, 0xFF1A73E8, 0xFF34A853, 0xFFFBBC04, 0xFF8E24AA, 0xFF00ACC1, 0xFFFFFFFF, 0xFF121212, 0xFF000000}) {
            Dot dot = new Dot(this, preset, (preset & 0xFFFFFF) == (current[0] & 0xFFFFFF));
            swatchDots.add(dot);
            Motion.touch(dot);
            LinearLayout.LayoutParams dotSize = new LinearLayout.LayoutParams(dp(40), dp(40));
            dotSize.rightMargin = dp(6);
            strip.addView(dot, dotSize);
        }
        swatches.addView(strip);
        content.addView(swatches);

        final LinearLayout hexBox = new LinearLayout(this);
        hexBox.setOrientation(LinearLayout.VERTICAL);
        hexBox.setPadding(0, dp(8), 0, dp(4));
        final EditText hexInput = new EditText(this);
        hexInput.setHint("#RRGGBB");
        hexInput.setSingleLine(true);
        hexInput.setTextColor(skin.text);
        hexInput.setHintTextColor(skin.muted());
        hexBox.addView(hexInput);

        final LinearLayout rgbBox = new LinearLayout(this);
        rgbBox.setOrientation(LinearLayout.HORIZONTAL);
        rgbBox.setPadding(0, dp(8), 0, dp(4));
        rgbBox.setVisibility(View.GONE);
        final EditText[] rgbInputs = new EditText[3];
        String[] rgbLabels = {"R", "G", "B"};
        for (int i = 0; i < 3; i++) {
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            TextView lbl = detail(rgbLabels[i]);
            lbl.setTextColor(skin.muted());
            col.addView(lbl);
            EditText et = new EditText(this);
            et.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
            et.setSingleLine(true);
            et.setTextColor(skin.text);
            rgbInputs[i] = et;
            col.addView(et);
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i < 2) cp.rightMargin = dp(8);
            rgbBox.addView(col, cp);
        }

        final LinearLayout hsvBox = new LinearLayout(this);
        hsvBox.setOrientation(LinearLayout.HORIZONTAL);
        hsvBox.setPadding(0, dp(8), 0, dp(4));
        hsvBox.setVisibility(View.GONE);
        final EditText[] hsvInputs = new EditText[3];
        String[] hsvLabels = {"H (0-360)", "S (%)", "V (%)"};
        for (int i = 0; i < 3; i++) {
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            TextView lbl = detail(hsvLabels[i]);
            lbl.setTextColor(skin.muted());
            col.addView(lbl);
            EditText et = new EditText(this);
            et.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
            et.setSingleLine(true);
            et.setTextColor(skin.text);
            hsvInputs[i] = et;
            col.addView(et);
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i < 2) cp.rightMargin = dp(8);
            hsvBox.addView(col, cp);
        }

        content.addView(segmented(new String[]{"HEX", "RGB", "HSV"}, 0, idx -> {
            hexBox.setVisibility(idx == 0 ? View.VISIBLE : View.GONE);
            rgbBox.setVisibility(idx == 1 ? View.VISIBLE : View.GONE);
            hsvBox.setVisibility(idx == 2 ? View.VISIBLE : View.GONE);
        }));
        content.addView(hexBox);
        content.addView(rgbBox);
        content.addView(hsvBox);

        final Runnable refreshAll = () -> {
            syncing[0] = true;
            int c = current[0];
            previewBg.setColor(c);
            int r = Color.red(c), g = Color.green(c), b = Color.blue(c);
            boolean light = (r * 299 + g * 587 + b * 114) / 1000 > 150;
            preview.setTextColor(light ? 0xFF111111 : 0xFFFFFFFF);
            preview.setText(String.format(Locale.US, "#%06X  •  rgb(%d, %d, %d)", c & 0xFFFFFF, r, g, b));
            hexInput.setText(String.format(Locale.US, "#%06X", c & 0xFFFFFF));
            rgbInputs[0].setText(Integer.toString(r));
            rgbInputs[1].setText(Integer.toString(g));
            rgbInputs[2].setText(Integer.toString(b));
            float[] hsv = new float[3];
            Color.colorToHSV(c, hsv);
            hsvInputs[0].setText(Integer.toString(Math.round(hsv[0])));
            hsvInputs[1].setText(Integer.toString(Math.round(hsv[1] * 100f)));
            hsvInputs[2].setText(Integer.toString(Math.round(hsv[2] * 100f)));
            syncing[0] = false;
        };
        refreshAll.run();

        picker.onColourChanged(colour -> {
            if (syncing[0]) return;
            current[0] = 0xFF000000 | colour;
            refreshAll.run();
        });

        for (int i = 0; i < swatchDots.size(); i++) {
            final Dot dot = swatchDots.get(i);
            final int preset = new int[]{0xFFFE2C55, 0xFF1A73E8, 0xFF34A853, 0xFFFBBC04, 0xFF8E24AA, 0xFF00ACC1, 0xFFFFFFFF, 0xFF121212, 0xFF000000}[i];
            dot.setOnClickListener(v -> {
                current[0] = preset;
                syncing[0] = true;
                picker.setColour(preset);
                for (Dot other : swatchDots) other.choose(other == dot, true);
                syncing[0] = false;
                refreshAll.run();
            });
        }

        hexInput.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(android.text.Editable s) {
                if (syncing[0]) return;
                String raw = s.toString().trim();
                if (!raw.startsWith("#")) raw = "#" + raw;
                if (raw.length() != 7) return;
                try {
                    int parsed = 0xFF000000 | Color.parseColor(raw);
                    current[0] = parsed;
                    syncing[0] = true;
                    picker.setColour(parsed);
                    previewBg.setColor(parsed);
                    int r = Color.red(parsed), g = Color.green(parsed), b = Color.blue(parsed);
                    boolean light = (r * 299 + g * 587 + b * 114) / 1000 > 150;
                    preview.setTextColor(light ? 0xFF111111 : 0xFFFFFFFF);
                    preview.setText(String.format(Locale.US, "#%06X  •  rgb(%d, %d, %d)", parsed & 0xFFFFFF, r, g, b));
                    rgbInputs[0].setText(Integer.toString(r));
                    rgbInputs[1].setText(Integer.toString(g));
                    rgbInputs[2].setText(Integer.toString(b));
                    float[] hsv = new float[3];
                    Color.colorToHSV(parsed, hsv);
                    hsvInputs[0].setText(Integer.toString(Math.round(hsv[0])));
                    hsvInputs[1].setText(Integer.toString(Math.round(hsv[1] * 100f)));
                    hsvInputs[2].setText(Integer.toString(Math.round(hsv[2] * 100f)));
                    syncing[0] = false;
                } catch (IllegalArgumentException ignored) {}
            }
        });

        android.text.TextWatcher rgbWatcher = new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(android.text.Editable s) {
                if (syncing[0]) return;
                try {
                    int r = Integer.parseInt(rgbInputs[0].getText().toString().trim());
                    int g = Integer.parseInt(rgbInputs[1].getText().toString().trim());
                    int b = Integer.parseInt(rgbInputs[2].getText().toString().trim());
                    if (r < 0 || r > 255 || g < 0 || g > 255 || b < 0 || b > 255) return;
                    int parsed = Color.rgb(r, g, b);
                    current[0] = parsed;
                    syncing[0] = true;
                    picker.setColour(parsed);
                    previewBg.setColor(parsed);
                    boolean light = (r * 299 + g * 587 + b * 114) / 1000 > 150;
                    preview.setTextColor(light ? 0xFF111111 : 0xFFFFFFFF);
                    preview.setText(String.format(Locale.US, "#%06X  •  rgb(%d, %d, %d)", parsed & 0xFFFFFF, r, g, b));
                    hexInput.setText(String.format(Locale.US, "#%06X", parsed & 0xFFFFFF));
                    float[] hsv = new float[3];
                    Color.colorToHSV(parsed, hsv);
                    hsvInputs[0].setText(Integer.toString(Math.round(hsv[0])));
                    hsvInputs[1].setText(Integer.toString(Math.round(hsv[1] * 100f)));
                    hsvInputs[2].setText(Integer.toString(Math.round(hsv[2] * 100f)));
                    syncing[0] = false;
                } catch (NumberFormatException ignored) {}
            }
        };
        for (EditText et : rgbInputs) et.addTextChangedListener(rgbWatcher);

        android.text.TextWatcher hsvWatcher = new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(android.text.Editable s) {
                if (syncing[0]) return;
                try {
                    int h = Integer.parseInt(hsvInputs[0].getText().toString().trim());
                    int sat = Integer.parseInt(hsvInputs[1].getText().toString().trim());
                    int val = Integer.parseInt(hsvInputs[2].getText().toString().trim());
                    if (h < 0 || h > 360 || sat < 0 || sat > 100 || val < 0 || val > 100) return;
                    int parsed = Color.HSVToColor(new float[]{h, sat / 100f, val / 100f});
                    current[0] = parsed;
                    syncing[0] = true;
                    picker.setColour(parsed);
                    previewBg.setColor(parsed);
                    int r = Color.red(parsed), g = Color.green(parsed), b = Color.blue(parsed);
                    boolean light = (r * 299 + g * 587 + b * 114) / 1000 > 150;
                    preview.setTextColor(light ? 0xFF111111 : 0xFFFFFFFF);
                    preview.setText(String.format(Locale.US, "#%06X  •  rgb(%d, %d, %d)", parsed & 0xFFFFFF, r, g, b));
                    hexInput.setText(String.format(Locale.US, "#%06X", parsed & 0xFFFFFF));
                    rgbInputs[0].setText(Integer.toString(r));
                    rgbInputs[1].setText(Integer.toString(g));
                    rgbInputs[2].setText(Integer.toString(b));
                    syncing[0] = false;
                } catch (NumberFormatException ignored) {}
            }
        };
        for (EditText et : hsvInputs) et.addTextChangedListener(hsvWatcher);

        new ModDialog.Builder(this, skin)
                .setTitle(title)
                .setView(scroller)
                .setNegativeButton(Text.CANCEL, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> picked.set(current[0]))
                .show();
    }

    /** Keep theme presets together in one menu row instead of three buttons. */
    private void chooseThemePreset() {
        final String[] choices = {Text.THEME_PRESET_DARK, Text.THEME_PRESET_BLUE,
                Text.THEME_PRESET_VICE, Text.THEME_RESET};
        // the one that is on is ticked; with none on, "TikTok's own" is
        int on = Themes.currentPreset();
        new ModDialog.Builder(this, skin)
                .setTitle(Text.THEME_PRESETS)
                .setSingleChoiceItems(choices, on < 0 ? choices.length - 1 : on, (dialog, index) -> {
                    if (index <= 2) Themes.preset(index);
                    else Themes.reset();
                    dialog.dismiss();
                    markChanged();
                    rebuild();
                })
                .setNegativeButton(Text.CANCEL, null)
                .show();
    }

    private void chooseAccentColour() {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(8), dp(20), dp(8));
        final AccentColourPicker picker = new AccentColourPicker(this, Accent.colour());
        final View sample = new View(this);
        LinearLayout.LayoutParams sampleParams = new LinearLayout.LayoutParams(dp(56), dp(28));
        sampleParams.gravity = Gravity.CENTER_HORIZONTAL;
        content.addView(sample, sampleParams);
        content.addView(picker, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(238)));
        picker.onColourChanged(colour -> sample.setBackgroundColor(colour));
        sample.setBackgroundColor(Accent.colour());
        android.widget.HorizontalScrollView extras=new android.widget.HorizontalScrollView(this);extras.setHorizontalScrollBarEnabled(false);LinearLayout strip=new LinearLayout(this);strip.setOrientation(LinearLayout.HORIZONTAL);strip.setPadding(0,dp(8),0,dp(8));
        final java.util.List<Dot> extraDots=new java.util.ArrayList<>();for(int colour:new int[]{0xFFFFA726,0xFF44D65B,0xFFAA45EE,0xFFF343C9,0xFF405FE8,0xFF35B8E5,0xFFFA4654}){Dot dot=new Dot(this,colour,colour==Accent.colour());extraDots.add(dot);dot.setContentDescription(String.format(Locale.ROOT,"#%06X",colour&0xffffff));Motion.touch(dot);dot.setOnClickListener(v->{picker.setColour(colour);for(Dot other:extraDots)other.choose(other==dot,true);});LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(dp(44),dp(44));size.rightMargin=dp(8);strip.addView(dot,size);}extras.addView(strip);content.addView(extras);
        new ModDialog.Builder(this, skin).setTitle(Text.ACCENT_PICKER)
                .setView(content).setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    Accent.setCustom(picker.colour());
                    if(accentCustomSwatch!=null)accentCustomSwatch.reveal(picker.colour());
                    markChanged();
                    if(rebuildQueued)column.removeCallbacks(delayedRebuild);rebuildQueued=true;column.postDelayed(delayedRebuild,260L);
                }).show();
    }

    private View palette() {
        android.widget.HorizontalScrollView scroll=new android.widget.HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);scroll.setClipToPadding(false);
        LinearLayout strip=new LinearLayout(this);strip.setOrientation(LinearLayout.HORIZONTAL);strip.setPadding(dp(16),dp(12),dp(16),dp(16));
        int[] colours=Accent.palette();final java.util.List<Dot> swatches=new java.util.ArrayList<>();
        for(int colour:colours){Dot dot=new Dot(this,colour,!Accent.isMaterial()&&colour==Accent.colour());swatches.add(dot);Motion.touch(dot);
            dot.setContentDescription(String.format(Locale.US,"#%06X",colour&0xFFFFFF));
            dot.setOnClickListener(v->{Accent.set(colour);for(Dot swatch:swatches)swatch.choose(swatch.fill.getColor()==colour,true);if(accentCustomSwatch!=null)accentCustomSwatch.choose(false,true);markChanged();rebuildAfterSwitchAnimation();});
            LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(dp(48),dp(48));size.rightMargin=dp(8);strip.addView(dot,size);
        }
        int custom=Accent.custom();
        Dot picker=new Dot(this,custom==0?Accent.colour():custom,custom!=0 && !Accent.isMaterial() && custom==Accent.colour());
        if(custom==0)picker.fill.setShader(new android.graphics.SweepGradient(dp(24),dp(24),new int[]{0xFFE53935,0xFFFFB300,0xFF43A047,0xFF00ACC1,0xFF1E88E5,0xFF8E24AA,0xFFE53935},null));
        accentCustomSwatch=picker;Motion.touch(picker);picker.setContentDescription(Text.ACCENT_PICKER);picker.setOnClickListener(v->chooseAccentColour());
        strip.addView(picker,new LinearLayout.LayoutParams(dp(48),dp(48)));scroll.addView(strip);return scroll;
    }

    /**
     * A Material icon, tinted to whatever this screen turned out to be.
     *
     * Decoded once per name and kept: the settings screen is rebuilt on every
     * tap, and decoding a dozen pngs each time would be felt.
     */
    View icon(String name) {
        return icon(name, false, 40);
    }

    /** The shapes the first icons of the main list get; the rest are picked by name. */
    private static final java.util.Map<String, Integer> SHAPES = new java.util.HashMap<String, Integer>();
    static {
        SHAPES.put("palette", Expressive.COOKIE9);
        SHAPES.put("group", Expressive.CLOVER4);
        SHAPES.put("play_circle", Expressive.SUNNY);
        SHAPES.put("tune", Expressive.FLOWER6);
        SHAPES.put("info", Expressive.PENTAGON);
        SHAPES.put("extension", Expressive.COOKIE7);
        SHAPES.put("chat", Expressive.BURST12);
    }

    private static int shapeFor(String name) {
        Integer fixed = SHAPES.get(name);
        return fixed != null ? fixed : (name.hashCode() & 0x7FFFFFFF) % Expressive.KINDS;
    }

    /**
     * An icon inside an expressive shape.
     *
     * A toggle's shape is quiet when it is off and fills with the accent, turning
     * by a lobe, when it is on; anything else is a tonal shape that stays put.
     */
    View icon(String name, boolean toggle, int sizeDp) {
        // Material 3: a plain 24dp symbol in the on-surface-variant colour, no shape under it
        android.graphics.drawable.Drawable plain = name.equals("search")
                ? new Expressive.Magnifier(iconInk()) : SettingsGlyph.make(name, iconInk());
        if (plain != null) {
            android.widget.ImageView view = new android.widget.ImageView(this);
            view.setImageDrawable(plain);
            view.setScaleType(android.widget.ImageView.ScaleType.CENTER_INSIDE);
            int pad = dp(Math.max(0, (Math.min(sizeDp, 40) - 24) / 2));
            view.setPadding(pad, pad, pad, pad);
            LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(dp(Math.min(sizeDp, 40)), dp(Math.min(sizeDp, 40)));
            size.leftMargin = dp(4);
            size.rightMargin = dp(16);
            view.setLayoutParams(size);
            return view;
        }
        android.graphics.drawable.Drawable vector = name.equals("search")
                ? new Expressive.Magnifier(0xFFFFFFFF) : SettingsGlyph.make(name, 0xFFFFFFFF);
        if (vector == null) {
            Bitmap picture = pictureFor(name);
            if (picture != null) vector = new android.graphics.drawable.BitmapDrawable(getResources(), picture);
        }
        int accent = Accent.colour();
        int tonal = accentTonal();
        int ink = accentInk();
        Expressive.Badge badge = toggle
                ? new Expressive.Badge(this, shapeFor(name), vector, sizeDp,
                        Expressive.mix(skin.card, skin.text, 0.14f), accent, skin.muted(), onAccent())
                : new Expressive.Badge(this, shapeFor(name), vector, sizeDp, tonal, tonal, ink, ink);
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp));
        size.rightMargin = dp(12);
        badge.setLayoutParams(size);
        return badge;
    }

    private Bitmap pictureFor(String name) {
        Bitmap bitmap = ICONS.get(name);
        if (bitmap == null) {
            try {
                String data = Icons.PNG.get(name);
                if (data != null) {
                    byte[] png = android.util.Base64.decode(data, android.util.Base64.DEFAULT);
                    bitmap = android.graphics.BitmapFactory.decodeByteArray(png, 0, png.length);
                    if (bitmap != null) ICONS.put(name, bitmap);
                }
            } catch (Throwable ignored) {
            }
        }
        return bitmap;
    }

    private static final java.util.Map<String, Bitmap> ICONS =
            new java.util.HashMap<String, Bitmap>();

    /** What is set by a setting: one line and a switch, wherever it lives. */
    interface Setting {
        void set(boolean on);
    }

    View toggleRow(String picture, String title, boolean on, final Setting setting) {
        return toggleRow(picture,title,on,setting,true);
    }

    private View liveToggleRow(String picture, String title, boolean on, final Setting setting) {
        return toggleRow(picture,title,on,setting,false);
    }

    View toggleRow(String picture, String title, boolean on, final Setting setting,
                           final boolean requiresRestart) {
        LinearLayout row = row();
        final View lead = icon(picture, true, 40);
        if (lead instanceof Expressive.Badge) ((Expressive.Badge) lead).set(on, false);
        row.addView(lead);
        row.addView(label(title), grow());

        settingTargets.put(title,row);
        final M3Switch toggle = new M3Switch(this);
        toggle.colours(Accent.colour(), skin.muted(), skin.card);
        toggle.setContentDescription(title);
        toggle.setChecked(on);
        toggle.setOnChanged(checked -> {
            if (lead instanceof Expressive.Badge) ((Expressive.Badge) lead).set(checked, true);
            setting.set(checked);
            if (requiresRestart) markChanged();
        });
        row.addView(toggle);

        row.setOnClickListener(v -> {
            toggle.performClick();
        });
        return sized(row, 48);
    }

    /**
     * An identifier, and a tap to copy it.
     *
     * The long one does not fit on a phone, so what is shown is the ends of it
     * and what is copied is all of it.
     */
    /**
     * A switch with a word beside it saying not to trust it yet.
     *
     * The only thing in the mod that acts on its own and the only one that
     * sends anything, so it says so on the row rather than in a note nobody
     * reads.
     */
    private View streakHeroRow() {
        boolean on = Streaks.isEnabled();
        LinearLayout row = row();
        row.setPadding(dp(16), dp(14), dp(16), dp(14));

        android.widget.FrameLayout badgeBox = new android.widget.FrameLayout(this);
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setCornerRadius(dp(14));
        badgeBg.setColor(on ? accentTonal() : Expressive.mix(skin.card, skin.text, 0.08f));
        badgeBox.setBackground(badgeBg);
        android.widget.ImageView glyph = new android.widget.ImageView(this);
        glyph.setImageDrawable(SettingsGlyph.make("flare", on ? accentInk() : skin.muted()));
        glyph.setScaleType(android.widget.ImageView.ScaleType.CENTER_INSIDE);
        badgeBox.addView(glyph, new android.widget.FrameLayout.LayoutParams(
                dp(22), dp(22), Gravity.CENTER));
        LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(dp(40), dp(40));
        badgeLp.leftMargin = dp(4);
        badgeLp.rightMargin = dp(16);
        row.addView(badgeBox, badgeLp);

        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        TextView title = label(Text.STREAK_AUTO);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        text.addView(title);
        String lastRun = Streaks.lastRunSummary();
        String statusText = on
                ? (lastRun != null ? lastRun : Local.of("Активно"))
                : Local.of("Выключено");
        TextView sub = detail(statusText);
        if (on) sub.setTextColor(accentInk());
        text.addView(sub);
        row.addView(text, grow());

        settingTargets.put(Text.STREAK_AUTO, row);
        final M3Switch toggle = new M3Switch(this);
        toggle.colours(Accent.colour(), skin.muted(), skin.card);
        toggle.setContentDescription(Text.STREAK_AUTO);
        toggle.setChecked(on);
        toggle.setOnChanged(checked -> {
            Streaks.setEnabled(checked);
            rebuildAfterSwitchAnimation();
        });
        LinearLayout.LayoutParams togglePlace = new LinearLayout.LayoutParams(dp(52), dp(32));
        togglePlace.leftMargin = dp(12);
        row.addView(toggle, togglePlace);
        row.setOnClickListener(v -> toggle.performClick());
        return sized(row, 64);
    }

    private View streakActiveRow(final java.util.List<Streaks.StreakInfo> activeStreaks,
                                 int greyStreaks, int excludedStreaks) {
        LinearLayout row = row();
        row.addView(icon("people"));

        String activeTitle = Local.of("Активные серии");
        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        text.addView(label(activeTitle));
        if (excludedStreaks > 0) {
            text.addView(detail(Local.of("Исключено: ") + excludedStreaks));
        }
        row.addView(text, grow());

        LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        chips.setGravity(Gravity.CENTER_VERTICAL);
        if (activeStreaks.isEmpty()) {
            TextView none = detail(Local.of("Нет"));
            none.setPadding(0, 0, dp(6), 0);
            chips.addView(none);
        } else {
            chips.addView(streakChip("🔥 " + activeStreaks.size(),
                    skin.text, Expressive.mix(skin.card, skin.text, 0.08f)));
            if (greyStreaks > 0) {
                View greyChip = streakChip(greyStreaks + " " + Local.of("сер."),
                        accentInk(), accentTonal());
                LinearLayout.LayoutParams gp = (LinearLayout.LayoutParams) greyChip.getLayoutParams();
                gp.leftMargin = dp(6);
                chips.addView(greyChip);
            }
        }
        android.widget.ImageView arrow = new android.widget.ImageView(this);
        arrow.setImageDrawable(SettingsGlyph.make("chevron_right", skin.muted()));
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(dp(20), dp(20));
        ap.leftMargin = dp(6);
        chips.addView(arrow, ap);

        row.addView(chips);
        settingTargets.put(activeTitle, row);
        row.setOnClickListener(v -> showStreaksPanel(activeStreaks));
        return sized(row, excludedStreaks > 0 ? 60 : 56);
    }

    private TextView streakChip(String text, int textColor, int bgColor) {
        TextView chip = new TextView(this);
        chip.setText(text);
        chip.setTextColor(textColor);
        chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        chip.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        chip.setIncludeFontPadding(false);
        chip.setPadding(dp(9), dp(4), dp(9), dp(4));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(bgColor);
        bg.setCornerRadius(dp(12));
        chip.setBackground(bg);
        chip.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return chip;
    }

    private void showStreaksPanel(java.util.List<Streaks.StreakInfo> items) {
        Panel panel = Panel.with(this, skin, Local.of("Активные серии"));
        if (items.isEmpty()) {
            panel.text(Local.of("Активных серий пока нет"));
            Streaks.refreshStreaksAsync(() -> {
                if (!isFinishing() && "streaks".equals(settingsPage)) rebuild();
            });
            panel.quiet(Text.CLOSE, null);
            panel.show();
            return;
        }
        panel.text(Local.of("Переключатели управляют автопродлением"));
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < items.size(); i++) {
            final Streaks.StreakInfo item = items.get(i);
            if (i > 0) list.addView(line());
            LinearLayout itemRow = new LinearLayout(this);
            itemRow.setOrientation(LinearLayout.HORIZONTAL);
            itemRow.setGravity(Gravity.CENTER_VERTICAL);
            itemRow.setPadding(dp(4), dp(8), dp(4), dp(8));

            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.addView(label(item.name));
            String badge = "SECONDARY_ACTIVE".equals(item.state)
                    ? Local.of("🩶 ждёт")
                    : ("ACTIVE".equals(item.state) ? Local.of("🔥 активен") : Local.of("•"));
            String infoLine = badge + " • " + item.days + " " + Local.of("дн.")
                    + (item.sentToday ? " • " + Local.of("✓ сегодня") : "");
            col.addView(detail(infoLine));
            itemRow.addView(col, grow());

            final M3Switch toggle = new M3Switch(this);
            toggle.colours(Accent.colour(), skin.muted(), skin.card);
            toggle.setChecked(!item.excluded);
            toggle.setOnChanged(checked -> Streaks.setExcluded(item.convId, !checked));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(52), dp(32));
            lp.leftMargin = dp(10);
            itemRow.addView(toggle, lp);
            itemRow.setOnClickListener(v -> toggle.performClick());
            list.addView(itemRow);
        }
        panel.view(list);
        panel.quiet(Text.CLOSE, () -> rebuild());
        panel.show();
    }

    private View stickerHead() {
        LinearLayout row = row();
        row.addView(icon("star"));

        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        text.addView(label(Text.STREAK_STICKER));
        int many = Streaks.offered().size();
        String chosenId = Streaks.chosen();
        boolean random = Streaks.isRandomSticker();
        String sub;
        if (random) sub = many > 0 ? Local.of("Случайный • ") + many : Local.of("Загрузка…");
        else if (many == 0) sub = Local.of("Загрузка…");
        else if (chosenId.length() == 0) sub = Local.of("Не выбран");
        else sub = Local.of("Выбран");
        text.addView(detail(sub));
        row.addView(text, grow());

        if (!random && chosenId.length() > 0) {
            final ImageView preview = new ImageView(this);
            preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
            preview.setPadding(dp(3), dp(3), dp(3), dp(3));
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(Expressive.mix(skin.card, skin.text, 0.06f));
            bg.setCornerRadius(dp(10));
            preview.setBackground(bg);
            final java.lang.ref.WeakReference<ImageView> target =
                    new java.lang.ref.WeakReference<ImageView>(preview);
            Bitmap bmp = Streaks.thumbnail(this, chosenId, () -> {
                ImageView iv = target.get();
                if (iv != null && iv.isAttachedToWindow()) {
                    Bitmap loaded = Streaks.thumbnail(iv.getContext(), chosenId);
                    if (loaded != null) iv.setImageBitmap(loaded);
                }
            });
            if (bmp != null) preview.setImageBitmap(bmp);
            LinearLayout.LayoutParams pvLp = new LinearLayout.LayoutParams(dp(34), dp(34));
            pvLp.rightMargin = dp(8);
            row.addView(preview, pvLp);
        }

        row.addView(disclosure(streakOpen, "streakOpen"));

        row.setOnClickListener(v -> {
            disclosureKey = "streakOpen";
            streakOpen = !streakOpen;
            rebuildAfterReveal(streakOpen);
        });
        return sized(row, 60);
    }

    /** The stickers the app has drawn so far, rendered in a recycled GridView. */
    private View stickerChoices() {
        final java.util.List<String> ids = Streaks.offered();
        if (ids.isEmpty()) {
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setPadding(dp(14), dp(8), dp(14), dp(12));
            FavouriteStickers.load(() -> {
                if (!isFinishing() && !isDestroyed() && "streaks".equals(settingsPage)) rebuild();
            });
            box.addView(quiet(Text.STREAK_NOTHING));
            return box;
        }

        final int total = Math.min(ids.size(), 120);
        final String[] chosenHolder = new String[] { Streaks.chosen() };
        final int radius = dp(12);
        final int strokeW = dp(2);
        final int accent = Accent.colour();
        final int selectedBg = Expressive.mix(skin.card, accent, 0.16f);
        final int normalBg = Expressive.mix(skin.card, skin.text, 0.05f);
        final int tileSize = dp(56);
        final int pad = dp(5);

        android.widget.GridView grid = new android.widget.GridView(this);
        grid.setNumColumns(5);
        grid.setHorizontalSpacing(dp(6));
        grid.setVerticalSpacing(dp(6));
        grid.setPadding(dp(14), dp(8), dp(14), dp(12));
        grid.setClipToPadding(false);
        grid.setSelector(android.R.color.transparent);
        grid.setVerticalScrollBarEnabled(false);
        grid.setNestedScrollingEnabled(true);
        grid.setOnTouchListener((v, event) -> {
            int action = event.getActionMasked();
            if (action == android.view.MotionEvent.ACTION_DOWN
                    || action == android.view.MotionEvent.ACTION_MOVE) {
                if (v.getParent() != null) v.getParent().requestDisallowInterceptTouchEvent(true);
            }
            return false;
        });

        final android.widget.BaseAdapter adapter = new android.widget.BaseAdapter() {
            @Override public int getCount() { return total; }
            @Override public Object getItem(int position) { return ids.get(position); }
            @Override public long getItemId(int position) { return position; }

            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                ImageView tile;
                if (convertView instanceof ImageView) {
                    tile = (ImageView) convertView;
                } else {
                    tile = new ImageView(SettingsActivity.this);
                    tile.setLayoutParams(new android.widget.AbsListView.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, tileSize));
                    tile.setScaleType(ImageView.ScaleType.FIT_CENTER);
                    tile.setPadding(pad, pad, pad, pad);
                    GradientDrawable bg = new GradientDrawable();
                    bg.setCornerRadius(radius);
                    tile.setBackground(bg);
                }

                final String id = ids.get(position);
                boolean isChosen = id.equals(chosenHolder[0]);
                android.graphics.drawable.Drawable bgRaw = tile.getBackground();
                if (bgRaw instanceof GradientDrawable) {
                    GradientDrawable bg = (GradientDrawable) bgRaw;
                    if (isChosen) {
                        bg.setColor(selectedBg);
                        bg.setStroke(strokeW, accent);
                    } else {
                        bg.setColor(normalBg);
                        bg.setStroke(0, 0);
                    }
                }

                tile.setTag(id);
                final java.lang.ref.WeakReference<ImageView> target =
                        new java.lang.ref.WeakReference<ImageView>(tile);
                Bitmap picture = Streaks.thumbnail(SettingsActivity.this, id, () -> {
                    ImageView iv = target.get();
                    if (iv != null && iv.isAttachedToWindow() && id.equals(iv.getTag())) {
                        Bitmap loaded = Streaks.thumbnail(iv.getContext(), id);
                        if (loaded != null) iv.setImageBitmap(loaded);
                    }
                });
                tile.setImageBitmap(picture);
                return tile;
            }
        };
        grid.setAdapter(adapter);
        grid.setOnItemClickListener((parent, view, position, rowId) -> {
            String id = ids.get(position);
            Streaks.choose(id);
            chosenHolder[0] = id;
            adapter.notifyDataSetChanged();
            rebuild();
        });

        int rowsCount = (total + 4) / 5;
        int gridHeight = Math.min(dp(340), rowsCount * dp(62) + dp(20));
        grid.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, gridHeight));
        return grid;
    }

    /** A row that does something at once, rather than setting anything. */
    View actionRow(String picture, String title, String detail, final Runnable action) {
        LinearLayout row = row();
        row.addView(icon(picture));
        boolean value = detail != null && detail.length() <= 14;

        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        if (NewChip.marked(title)) {
            // a title with a NEW plate beside it
            LinearLayout line = new LinearLayout(this);
            line.setOrientation(LinearLayout.HORIZONTAL);
            line.setGravity(Gravity.CENTER_VERTICAL);
            line.addView(label(NewChip.plain(title)));
            LinearLayout.LayoutParams chipWhere = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            chipWhere.leftMargin = dp(8);
            line.addView(NewChip.make(this), chipWhere);
            text.addView(line);
        } else {
            text.addView(label(title));
        }
        if (detail != null && !value) text.addView(detail(detail));
        row.addView(text, grow());

        if (value) {
            TextView shown = detail(detail);
            shown.setGravity(Gravity.CENTER_VERTICAL);
            shown.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);shown.setPadding(dp(8), 0, dp(6), 0);
            row.addView(shown);
        }

        row.setOnClickListener(v -> action.run());
        return sized(row, detail == null || value ? 48 : 60);
    }

    /**
     * What this is and what it was built from, at the very bottom.
     *
     * Small and grey on purpose: nobody needs it until something has gone
     * wrong, and then it is the first thing anybody will ask for.
     */
    private View versions() {
        TextView view = new TextView(this);
        // the author and the licence live here as well: the licence asks that
        // a fork keep this line and the card that asks for support, rather
        // than moving the name into print nobody reads
        // a named update reads "TikFlow Fun Update (2.2.1)": a name is easier to remember than numbers
        String mod = Version.NAME.length() > 0 ? Version.NAME + " (" + Version.MOD + ")" : Version.MOD;
        view.setText(Version.BRAND + (Version.LITE ? " Lite " : " ") + mod
                + (Version.LITE ? " beta  ·  TikTok Lite " : "  ·  TikTok ") + Version.TIKTOK
                + "\n" + Text.MADE_BY);
        view.setTextColor(skin.muted());
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(20), dp(24), dp(20), dp(8));
        return view;
    }

    private View idRow(String title, final String value) {
        LinearLayout row = row();
        row.addView(icon("fingerprint"));

        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        text.addView(label(title));

        TextView shown = detail(value == null ? Text.ACCOUNT_UNKNOWN : shorten(value));
        if (value != null) shown.setTextColor(skin.text);
        text.addView(shown);
        row.addView(text, grow());

        if (value != null) {
            row.addView(away());
            row.setOnClickListener(v -> copy(title, value));
        }
        return sized(row, 60);
    }

    private static String shorten(String value) {
        if (value.length() <= 26) return value;
        return value.substring(0, 14) + "…" + value.substring(value.length() - 8);
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null) return;
        Uri source = data.getData();
        if (source == null) return;

        if (request == CREATE_BACKUP) {
            Screen.progress(Text.BACKUP_WRITING, 0);
            Net.away("backup", () -> {
                boolean done = Backup.write(this, source);
                if (done) Screen.progressDone(); else Screen.progressGone();
                runOnUiThread(() -> Screen.say(done ? Text.BACKUP_DONE : Text.BACKUP_FAILED));
            });
            return;
        }
        if (request == PICK_BACKUP) {
            reviewBackup(source);
        }
    }

    // ------------------------------------------------------------- the links

    private View linkRow(String picture, String title, String handle, final String url) {
        LinearLayout row = row();
        row.addView(icon(picture));

        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        text.addView(label(title));
        text.addView(detail(handle));
        row.addView(text, grow());
        row.addView(away());

        row.setOnClickListener(v -> open(url));
        return sized(row, 60);
    }

    /** The mark on a row that leaves the app. */
    private View away() {
        View none = new View(this);
        none.setVisibility(View.GONE);
        return none;
    }

    /** A paragraph that is there to be read once and then ignored. */
    private TextView quiet(String message) {
        TextView view = new TextView(this);
        view.setText(message);
        view.setTag(CAPTION, message);
        view.setTextColor(skin.muted());
        M3Type.bodySmall(view);
        view.setPadding(dp(16), dp(2), dp(16), dp(8));
        return view;
    }

    /** A card number is read off the screen by a person, so it is grouped. */


    private void open(String url) {
        // a tiktok.com link belongs to the app this is running inside, so it is
        // offered there first: without this the browser opens, recognises the
        // link and hands it straight back, which is two screens for nothing
        url = inApp(url);
        if (url.contains("tiktok.com") && openWith(url, getPackageName())) return;
        if (openWith(url, null)) return;
        Toast.makeText(this, Text.NO_BROWSER, Toast.LENGTH_SHORT).show();
    }

    /**
     * The spelling of a link the app answers to.
     *
     * TikTok claims `www.tiktok.com` and a dozen others in its manifest, and
     * does not claim the bare domain -- so a link written without the `www`
     * resolves to nothing in the app, falls through to the browser, and the
     * browser hands it straight back. One prefix is the whole difference.
     */
    private static String inApp(String url) {
        if (url.startsWith("https://tiktok.com/")) {
            return "https://www.tiktok.com/" + url.substring("https://tiktok.com/".length());
        }
        return url;
    }

    private boolean openWith(String url, String packageName) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            if (packageName != null) intent.setPackage(packageName);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private void copy(String what, String text) {
        try {
            ClipboardManager clipboard =
                    (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            clipboard.setPrimaryClip(ClipData.newPlainText(what, text));
            Toast.makeText(this, Text.COPIED, Toast.LENGTH_SHORT).show();
        } catch (Throwable error) {
            Toast.makeText(this, String.valueOf(error), Toast.LENGTH_LONG).show();
        }
    }

    /** Five taps in a row on the heading switch the developer tools on. */
    private void developerTap() {
        if (!DevMode.tapped()) return;
        if (DevMode.isOn()) {
            Toast.makeText(this, Text.DEV_ALREADY, Toast.LENGTH_SHORT).show();
            return;
        }
        DevMode.set(true);
        Diary.note("developer mode on");
        Toast.makeText(this, Text.DEV_ON, Toast.LENGTH_SHORT).show();
        rebuild();
    }

    /** Under the diary: the full report to copy, TikTok's flags, and the way back out. */
    private void addDeveloperRows(LinearLayout into) {
        into.addView(line());
        into.addView(actionRow("tune", Text.DEV_FLAGS, Text.DEV_FLAGS_NOTE, this::showFlags));
        into.addView(line());
        into.addView(liveToggleRow("tune", Text.DEV_SWITCH, true, on -> {
            if (!on) {
                DevMode.set(false);
                rebuildAfterSwitchAnimation();
            }
        }));
    }

    /** Every shape as a picture of itself, four to a row. */
    private void chooseAvatarShape() {
        final Panel panel = Panel.with(this, skin, Text.AVATAR_SHAPE);
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        final String now = AvatarShape.chosen();
        LinearLayout line = null;
        for (int i = 0; i < AvatarShape.ALL.length; i++) {
            final String shape = AvatarShape.ALL[i];
            if (i % 4 == 0) {
                line = new LinearLayout(this);
                grid.addView(line, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            LinearLayout tile = Panel.tile(this, skin, AvatarShape.picture(shape, dp(36), 0xFFFFFFFF),
                    shape.equals(now) ? Accent.colour() : skin.text, AvatarShape.nameOf(shape),
                    shape.equals(now));
            tile.setOnClickListener(v -> {
                panel.close();
                if (shape.equals(now)) return;
                AvatarShape.choose(this, shape);
                // a picture already cut keeps its shape until it is cut again
                markChanged();
                rebuild();
            });
            Motion.press(tile);
            LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            place.setMargins(dp(3), dp(3), dp(3), dp(3));
            line.addView(tile, place);
        }
        // the last row is not full: keep its tiles the width of the others
        for (int i = AvatarShape.ALL.length; i % 4 != 0; i++) {
            line.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
            ((LinearLayout.LayoutParams) line.getChildAt(line.getChildCount() - 1).getLayoutParams())
                    .setMargins(dp(3), dp(3), dp(3), dp(3));
        }
        panel.view(grid);
        panel.quiet(Text.CLOSE, null);
        panel.show();
    }

    // ------------------------------------------------------ TikTok's flags

    private static final int COUNTRY_PAGE = 97;
    private int countryFromGroup;
    private String countryFromPage;
    private String countryQuery = "";

    private void showCountries() {
        if (navigating) return;
        countryFromGroup = settingsGroup;
        countryFromPage = settingsPage;
        navigating = true;
        Motion.navigate(column, 1f, () -> {
            settingsGroup = COUNTRY_PAGE;
            settingsPage = null;
            searchQuery = "";
            countryQuery = "";
            page.scrollTo(0, 0);
            rebuild();
            navigating = false;
        });
    }

    /** Every country, by name, with a field that narrows them as it is typed into. */
    private void countriesPage() {
        LinearLayout field = new LinearLayout(this);
        field.setOrientation(LinearLayout.HORIZONTAL);
        field.setGravity(Gravity.CENTER_VERTICAL);
        field.setPadding(dp(16), dp(4), dp(16), dp(4));
        GradientDrawable fieldBack = new GradientDrawable();
        fieldBack.setColor(skin.card);
        fieldBack.setCornerRadius(dp(28));
        field.setBackground(fieldBack);
        ImageView glass = new ImageView(this);
        glass.setImageDrawable(new Expressive.Magnifier(skin.muted()));
        LinearLayout.LayoutParams glassSize = new LinearLayout.LayoutParams(dp(24), dp(24));
        glassSize.rightMargin = dp(16);
        field.addView(glass, glassSize);
        final EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setHint(Local.of("Поиск страны"));
        input.setHintTextColor(skin.muted());
        input.setTextColor(skin.text);
        M3Type.line(input, 16, 0.5f);
        input.setBackgroundColor(Color.TRANSPARENT);
        field.addView(input, grow());
        LinearLayout box = new LinearLayout(this);
        box.setPadding(edge(), dp(4), edge(), dp(8));
        box.addView(sized(field, 56));
        column.addView(box);

        // the chosen one first, the rest by their names
        java.util.List<String[]> all = new java.util.ArrayList<>(java.util.Arrays.asList(TikFlow.COUNTRIES));
        final java.text.Collator order = java.text.Collator.getInstance();
        final String chosen = TikFlow.iso();
        java.util.Collections.sort(all, (a, b) -> {
            if (a[TikFlow.ISO].equals(chosen) != b[TikFlow.ISO].equals(chosen)) return a[TikFlow.ISO].equals(chosen) ? -1 : 1;
            return order.compare(TikFlow.name(a), TikFlow.name(b));
        });
        final LinearLayout list = card();
        final java.util.List<View> rows = new java.util.ArrayList<>();
        final java.util.List<String> keys = new java.util.ArrayList<>();
        for (String[] country : all) {
            View row = countryRow(country);
            rows.add(row);
            keys.add((TikFlow.name(country) + " " + country[TikFlow.LABEL] + " " + country[TikFlow.ISO] + " "
                    + country[TikFlow.CARRIER]).toLowerCase(Locale.ROOT).replace('ё', 'е'));
            list.addView(row);
        }
        column.addView(wrap(list));
        final TextView none = quiet(Local.of("Ничего не нашлось"));
        none.setVisibility(View.GONE);
        none.setGravity(Gravity.CENTER);
        column.addView(none);
        input.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence t, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence t, int a, int b, int c) {}
            @Override public void afterTextChanged(android.text.Editable text) {
                countryQuery = text.toString().trim().toLowerCase(Locale.ROOT).replace('ё', 'е');
                int shown = 0;
                for (int i = 0; i < rows.size(); i++) {
                    boolean hit = countryQuery.length() == 0 || keys.get(i).contains(countryQuery);
                    rows.get(i).setVisibility(hit ? View.VISIBLE : View.GONE);
                    if (hit) shown++;
                }
                none.setVisibility(shown == 0 ? View.VISIBLE : View.GONE);
            }
        });
    }

    private static final int FLAGS_PAGE = 98;
    /** How many rows a search shows. There are twenty thousand flags and a row is a view. */
    private static final int FLAG_ROWS = 60;

    private String flagQuery = "";
    private java.util.List<Flags.Known> flagList;
    private boolean flagsLoading;

    private void showFlags() {
        settingsGroup = FLAGS_PAGE;
        searchQuery = "";
        flagQuery = "";
        page.scrollTo(0, 0);
        rebuild();
    }

    /**
     * Every flag TikTok declares, to look up and to answer differently.
     *
     * Nothing is listed until something is typed, bar what has already been
     * changed: the list is twenty thousand names long, and the one somebody
     * came for is found by a piece of its name or not at all.
     */
    private void flagsPage() {
        LinearLayout warning = card();
        warning.addView(quiet(Text.FLAGS_WARNING));
        column.addView(wrap(warning));

        final java.util.Map<String, Object> mine = Flags.overrides();
        if (FlagGuard.heldBack() && !mine.isEmpty()) {
            LinearLayout held = card();
            held.addView(quiet(Text.FLAGS_HELD));
            held.addView(actionRow("restore", Text.FLAGS_AGAIN, null, () -> {
                FlagGuard.again();
                Flags.forget();
                restartOwed();
                rebuild();
            }));
            column.addView(wrap(held));
        }

        if (flagList == null) {
            LinearLayout wait = card();
            wait.addView(quiet(Text.FLAGS_LOADING));
            column.addView(wrap(wait));
            if (flagsLoading) return;
            flagsLoading = true;
            // the list is built by a class initialiser the size of a small
            // book, and that is not something to wait for with a finger down
            new Thread(() -> {
                final java.util.List<Flags.Known> all = Flags.catalogue();
                runOnUiThread(() -> {
                    flagList = all;
                    flagsLoading = false;
                    if (settingsGroup == FLAGS_PAGE && !isFinishing()) rebuild();
                });
            }, "tikflow-flags").start();
            return;
        }

        column.addView(flagSearch());

        java.util.List<Flags.Known> shown = new java.util.ArrayList<Flags.Known>();
        int found = 0;
        for (Flags.Known flag : flagList) {
            boolean wanted = flagQuery.length() == 0 ? mine.containsKey(flag.key)
                    : flag.key.toLowerCase(Locale.ROOT).contains(flagQuery);
            if (!wanted) continue;
            found++;
            if (shown.size() < FLAG_ROWS) shown.add(flag);
        }

        column.addView(section(flagQuery.length() == 0 ? Text.FLAGS_CHANGED
                : String.format(Locale.ROOT, Text.FLAGS_FOUND, found)));
        LinearLayout list = card();
        if (flagList.isEmpty()) list.addView(quiet(Text.FLAGS_NO_LIST));
        else if (shown.isEmpty()) list.addView(quiet(flagQuery.length() == 0
                ? String.format(Locale.ROOT, Text.FLAGS_NONE_CHANGED, flagList.size())
                : Text.NOTHING_FOUND));
        for (int i = 0; i < shown.size(); i++) {
            if (i > 0) list.addView(line());
            list.addView(flagRow(shown.get(i), mine.get(shown.get(i).key)));
        }
        if (found > shown.size()) {
            list.addView(quiet(String.format(Locale.ROOT, Text.FLAGS_MORE, shown.size())));
        }
        column.addView(wrap(list));

        if (!mine.isEmpty()) {
            column.addView(wrap(actionRow("restore", Text.FLAGS_RESET_ALL, null, () -> {
                Flags.clearOverrides();
                restartOwed();
                rebuild();
            })));
        }
    }

    private View flagSearch() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(20), dp(4), dp(8), dp(4));
        GradientDrawable background = new GradientDrawable();
        background.setColor(skin.card);
        background.setCornerRadius(dp(28));
        row.setBackground(background);

        final EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setText(flagQuery);
        input.setHint(Text.FLAGS_SEARCH);
        input.setHintTextColor(skin.muted());
        input.setTextColor(skin.text);
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        input.setTypeface(Typeface.MONOSPACE);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        input.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        final Runnable look = () -> {
            flagQuery = input.getText().toString().trim().toLowerCase(Locale.ROOT);
            page.scrollTo(0, 0);
            rebuild();
        };
        input.setOnEditorActionListener((view, action, event) -> {
            if (action != EditorInfo.IME_ACTION_SEARCH) return false;
            look.run();
            return true;
        });
        row.addView(input, grow());

        TextView go = label(flagQuery.length() == 0 ? Text.SEARCH : Text.SEARCH_CLEAR);
        go.setTextColor(accentInk());
        go.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        go.setGravity(Gravity.CENTER);
        go.setPadding(dp(16), 0, dp(16), 0);
        go.setBackground(Expressive.tile(this, accentTonal(), (Accent.colour() & 0xFFFFFF) | 0x33000000,
                dp(20), dp(20), dp(10)));
        go.setOnClickListener(v -> {
            if (flagQuery.length() > 0) input.setText("");
            look.run();
        });
        row.addView(go, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(40)));
        LinearLayout box = new LinearLayout(this);
        box.setPadding(edge(), dp(4), edge(), dp(8));
        box.addView(sized(row, 56));
        return box;
    }

    /** A flag: its name, its type, what TikTok says and, if it differs, what is said here. */
    private View flagRow(final Flags.Known flag, final Object mine) {
        LinearLayout row = row();
        row.setPadding(dp(16), dp(10), dp(16), dp(10));
        LinearLayout words = new LinearLayout(this);
        words.setOrientation(LinearLayout.VERTICAL);
        TextView name = label(flag.key);
        name.setTypeface(Typeface.MONOSPACE);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        words.addView(name);

        final Object own = flag.settable() ? Flags.own(flag) : null;
        final Object theirs = own != null ? own : flag.fallback;
        String says = flag.type.toLowerCase(Locale.ROOT) + "  ·  TikTok: " + flagValue(theirs);
        if (mine != null) says += "  ·  " + Text.FLAGS_HERE + ": " + flagValue(mine);
        TextView about = detail(says);
        about.setPadding(0, dp(4), 0, 0);
        if (mine != null) about.setTextColor(accentInk());
        words.addView(about);
        row.addView(words, grow());
        row.setOnClickListener(v -> editFlag(flag, theirs, mine));
        return sized(row, 56);
    }

    private static String flagValue(Object value) {
        if (value == null) return "—";
        String text = value instanceof Object[] ? java.util.Arrays.toString((Object[]) value)
                : String.valueOf(value);
        if (value instanceof String) text = '"' + text + '"';
        return text.length() > 48 ? text.substring(0, 48) + "…" : text;
    }

    private void editFlag(final Flags.Known flag, Object theirs, Object mine) {
        if (!flag.settable()) {
            Toast.makeText(this, Text.FLAGS_FIXED, Toast.LENGTH_SHORT).show();
            return;
        }
        final Panel panel = Panel.with(this, skin, flag.key);
        if (flag.type.equals("BOOLEAN")) {
            panel.option(Text.FLAGS_AS_TIKTOK + " (" + flagValue(theirs) + ")", mine == null, false,
                    () -> answerFlag(flag, null));
            panel.option(Text.FLAGS_ON, Boolean.TRUE.equals(mine), false,
                    () -> answerFlag(flag, Boolean.TRUE));
            panel.option(Text.FLAGS_OFF, Boolean.FALSE.equals(mine), false,
                    () -> answerFlag(flag, Boolean.FALSE));
            panel.quiet(Text.CLOSE, null);
            panel.show();
            return;
        }
        panel.text(flag.type.toLowerCase(Locale.ROOT) + "  ·  TikTok: " + flagValue(theirs));
        final EditText input = panel.field(String.valueOf(theirs));
        Object now = mine != null ? mine : theirs;
        if (now != null) input.setText(String.valueOf(now));
        if (!flag.type.equals("STRING")) {
            input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER
                    | android.text.InputType.TYPE_NUMBER_FLAG_SIGNED
                    | (flag.type.equals("FLOAT") || flag.type.equals("DOUBLE")
                            ? android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL : 0));
        }
        panel.primaryKeepOpen(Text.APPLY, () -> {
            Object value = Flags.parse(flag, input.getText().toString());
            if (value == null) {
                Screen.say(Text.FLAGS_BAD);
                return;
            }
            panel.close();
            answerFlag(flag, value);
        });
        if (mine != null) panel.quiet(Text.FLAGS_RESET, () -> answerFlag(flag, null));
        panel.quiet(Text.CLOSE, null);
        panel.show();
    }

    private void answerFlag(Flags.Known flag, Object value) {
        Flags.override(flag, value);
        Diary.note("flag " + flag.key + " = " + (value == null ? "TikTok's own" : value));
        // nearly every flag is read once and remembered, so it takes a restart
        restartOwed();
        rebuild();
    }

    private View diaryHead() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);

        // The title gets the whole row; the two actions sit on a line of their own,
        // otherwise the long words squeeze the title down to one letter per line.
        LinearLayout row = row();
        row.addView(icon("article"));
        TextView title = label(Text.DIARY_TITLE);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        row.addView(title, grow());
        row.addView(disclosure(diaryOpen,"diaryOpen"));
        row.setOnClickListener(v -> {
            disclosureKey = "diaryOpen";
            diaryOpen = !diaryOpen;
            rebuildAfterReveal(diaryOpen);
        });
        box.addView(sized(row, 52));

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(dp(16), 0, dp(16), dp(8));

        TextView copy = diaryAction(Text.COPY);
        copy.setOnClickListener(v -> copyDiary());
        actions.addView(copy, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView clear = diaryAction(Text.CLEAR);
        clear.setOnClickListener(v -> {
            Diary.clear();
            Toast.makeText(this, Text.CLEARED, Toast.LENGTH_SHORT).show();
            rebuild();
        });
        LinearLayout.LayoutParams clearWhere = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        clearWhere.leftMargin = dp(8);
        actions.addView(clear, clearWhere);
        box.addView(actions, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return box;
    }

    private TextView diaryAction(String text) {
        TextView action = new TextView(this);
        action.setText(text);
        action.setTextColor(Accent.colour());
        action.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        action.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        action.setGravity(Gravity.CENTER);
        action.setSingleLine(true);
        action.setEllipsize(android.text.TextUtils.TruncateAt.END);
        action.setPadding(dp(12), dp(10), dp(12), dp(10));
        action.setMinHeight(dp(44));
        action.setClickable(true);
        action.setFocusable(true);
        GradientDrawable pill = new GradientDrawable();
        pill.setCornerRadius(dp(22));
        pill.setColor((Accent.colour() & 0xFFFFFF) | 0x1F000000);
        action.setBackground(pill);
        Motion.press(action);
        return action;
    }

    private View diaryLines() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(8), dp(16), dp(12));
        for (String entry : Diary.lines()) {
            TextView view = new TextView(this);
            view.setText(entry);
            view.setTextColor(skin.muted());
            view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            view.setPadding(0, dp(2), 0, 0);
            box.addView(view);
        }
        return box;
    }

    /**
     * Start TikTok over, so everything is drawn again in the new colour.
     *
     * The launcher's own intent, then out: what comes back is a fresh process
     * with nothing of the old one's colours cached in it.
     */
    private void restartTikTok() {
        try {
            android.content.Intent intent = getPackageManager()
                    .getLaunchIntentForPackage(getPackageName());
            if (intent == null) return;
            intent.addFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK
                    | android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
            finish();
            Runtime.getRuntime().exit(0);
        } catch (Throwable error) {
            Toast.makeText(this, String.valueOf(error), Toast.LENGTH_LONG).show();
        }
    }

    private void copyDiary() {
        try {
            StringBuilder out = new StringBuilder(Version.BRAND).append('\n');
            for (String line : Diary.lines()) out.append(line).append('\n');
            ClipboardManager clipboard =
                    (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            clipboard.setPrimaryClip(ClipData.newPlainText(Version.BRAND, out.toString()));
            Toast.makeText(this, Text.COPIED, Toast.LENGTH_SHORT).show();
        } catch (Throwable error) {
            Toast.makeText(this, String.valueOf(error), Toast.LENGTH_LONG).show();
        }
    }

    // ---------------------------------------------------------- the parts

    private View backArrow() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(4), 0, dp(16), 0);
        bar.setMinimumHeight(dp(64));
        // a round tonal button that turns into a rounded square under the finger
        View button = Expressive.roundButton(this, SettingsGlyph.make("arrow_forward", skin.text),
                skin.card, (Accent.colour() & 0xFFFFFF) | 0x33000000, skin.text, 40);
        ((ViewGroup) button).getChildAt(0).setScaleX(-1f);
        // the app bar's navigation icon: the words of where it goes are an iOS habit
        ((LinearLayout.LayoutParams) button.getLayoutParams()).setMargins(dp(4), dp(4), dp(4), dp(4));
        bar.addView(button);
        topBar = bar;
        bar.setContentDescription(settingsGroup == 0 ? "TikTok" : Local.of("Настройки"));
        bar.setOnClickListener(v -> goBack());
        return bar;
    }

    /** Clean rounded-square settings emblem using the TikFlow smiley-note glyph. */
    private android.graphics.drawable.Drawable launcherIcon() {
        int size = dp(32);
        android.graphics.Bitmap out = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas canvas = new android.graphics.Canvas(out);
        android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        android.graphics.RectF whole = new android.graphics.RectF(0, 0, size, size);
        int bgColor = 0xFF18181A;
        paint.setColor(bgColor);
        canvas.drawRoundRect(whole, size * 0.28f, size * 0.28f, paint);
        android.graphics.drawable.Drawable glyph = TikFlowGlyph.make(0xFFFFFFFF, bgColor);
        if (glyph != null) {
            int pad = Math.round(size * 0.14f);
            glyph.setBounds(pad, pad, size - pad, size - pad);
            glyph.draw(canvas);
        }
        return new android.graphics.drawable.BitmapDrawable(getResources(), out);
    }

    /** Material 3: the top app bar (back, the page's name, search), filled in by title() and searchBox(). */
    LinearLayout topBar;
    /** The search field is behind the magnifier in the bar until it is tapped. */
    private boolean searchOpen;

    private View title(String text) {
        final TextView view = new TextView(this);
        view.setText(text);
        view.setTextColor(skin.text);
        if (topBar != null && topBar.getParent() == column) {
            // the name sits in the app bar next to the arrow, at the very top
            M3Type.titleLarge(view);
            view.setSingleLine(true);
            view.setEllipsize(android.text.TextUtils.TruncateAt.END);
            view.setPadding(dp(4), 0, dp(8), 0);
            view.setOnClickListener(v -> { developerTap(); });
            if (settingsGroup == 0) {
                // the app's own icon in colour before its name, as on the launcher
                ImageView mark = new ImageView(this);
                mark.setImageDrawable(launcherIcon());
                LinearLayout.LayoutParams markSize = new LinearLayout.LayoutParams(dp(32), dp(32));
                markSize.leftMargin = dp(4);
                markSize.rightMargin = dp(8);
                topBar.addView(mark, markSize);
            }
            topBar.addView(view, grow());
            View none = new View(this); none.setVisibility(View.GONE);
            return none;
        }
        if (settingsGroup == 0) M3Type.displaySmall(view);
        else M3Type.headlineMedium(view);
        view.setPadding(dp(32), dp(12), dp(24), dp(20));
        view.setOnClickListener(v -> { developerTap(); });
        return view;
    }

    /**
     * Search is an explicit action rather than a TextWatcher rebuilding the
     * entire settings tree for every keystroke. The keyboard stays stable,
     * and the results are real shortcuts into matching setting groups.
     */
    private View searchBox() {
        if (topBar != null && topBar.getParent() == column) {
            final boolean open = searchOpen || searchQuery.length() > 0;
            ImageView button = new ImageView(this);
            button.setImageDrawable(open ? SettingsGlyph.make("close", skin.text) : new Expressive.Magnifier(skin.text));
            button.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            button.setPadding(dp(12), dp(12), dp(12), dp(12));
            GradientDrawable round = new GradientDrawable();
            round.setShape(GradientDrawable.OVAL);
            round.setColor(0xFFFFFFFF);
            button.setBackground(new android.graphics.drawable.RippleDrawable(
                    android.content.res.ColorStateList.valueOf((skin.text & 0xFFFFFF) | 0x22000000), null, round));
            button.setContentDescription(Text.SEARCH);
            button.setOnClickListener(v -> {
                if (open) { searchOpen = false; hideKeyboard(); runSearch(""); }
                else { searchOpen = true; rebuild(); }
            });
            topBar.addView(button, new LinearLayout.LayoutParams(dp(48), dp(48)));
            if (!open) { View none = new View(this); none.setVisibility(View.GONE); return none; }
            View box = searchField();
            if (searchQuery.length() == 0) {
                // opened by the magnifier: the keyboard comes with it
                final EditText field = findEditText(box);
                if (field != null) field.post(() -> {
                    field.requestFocus();
                    android.view.inputmethod.InputMethodManager keys = (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
                    if (keys != null) keys.showSoftInput(field, 0);
                });
            }
            return box;
        }
        return searchField();
    }

    private static EditText findEditText(View view) {
        if (view instanceof EditText) return (EditText) view;
        if (!(view instanceof ViewGroup)) return null;
        for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) {
            EditText found = findEditText(((ViewGroup) view).getChildAt(i));
            if (found != null) return found;
        }
        return null;
    }

    private void hideKeyboard() {
        android.view.inputmethod.InputMethodManager keys = (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        View focus = getCurrentFocus();
        if (keys != null && focus != null) keys.hideSoftInputFromWindow(focus.getWindowToken(), 0);
    }

    private View searchField() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(4), dp(8), dp(4));
        GradientDrawable background = new GradientDrawable();
        background.setColor(skin.card);
        background.setCornerRadius(dp(28));
        row.setBackground(background);

        ImageView glass = new ImageView(this);
        glass.setImageDrawable(new Expressive.Magnifier(skin.muted()));
        LinearLayout.LayoutParams glassSize = new LinearLayout.LayoutParams(dp(24), dp(24));
        glassSize.rightMargin = dp(16);
        row.addView(glass, glassSize);

        final EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setText(searchQuery);
        input.setSelectAllOnFocus(false);
        input.setHint(Text.SEARCH_HINT);
        input.setHintTextColor(skin.muted());
        input.setTextColor(skin.text);
        M3Type.line(input, 16, 0.5f);
        input.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        input.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        input.setOnEditorActionListener((view, action, event) -> {
            if (action == EditorInfo.IME_ACTION_SEARCH) {
                hideKeyboard();
                runSearch(input.getText().toString());
                return true;
            }
            return false;
        });
        row.addView(input, grow());

        final TextView go = label(searchQuery.length() > 0 && searchQuery.equals(input.getText().toString().trim().toLowerCase(Locale.ROOT))
                ? Text.SEARCH_CLEAR : Text.SEARCH);
        go.setTextColor(accentInk());
        go.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        M3Type.line(go, 14, 0.1f);
        go.setGravity(Gravity.CENTER);
        go.setPadding(dp(16), 0, dp(16), 0);
        go.setBackground(Expressive.tile(this, accentTonal(), (Accent.colour() & 0xFFFFFF) | 0x33000000,
                dp(20), dp(20), dp(8)));
        input.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(android.text.Editable s) {
                String typed = s == null ? "" : s.toString().trim().toLowerCase(Locale.ROOT);
                boolean isClear = searchQuery.length() > 0 && typed.equals(searchQuery);
                go.setText(isClear ? Text.SEARCH_CLEAR : Text.SEARCH);
            }
        });
        go.setOnClickListener(v -> {
            String raw = input.getText().toString();
            String typed = raw.trim().toLowerCase(Locale.ROOT);
            if (searchQuery.length() > 0 && typed.equals(searchQuery)) {
                runSearch("");
            } else {
                hideKeyboard();
                runSearch(raw);
            }
        });
        row.addView(go, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(40)));
        LinearLayout box = new LinearLayout(this);
        box.setPadding(edge(), dp(4), edge(), dp(8));
        box.addView(sized(row, 56));
        return box;
    }

    private void runSearch(String words) {
        searchQuery = words == null ? "" : words.trim().toLowerCase(Locale.ROOT);
        rebuild();
    }


    private void chooseSeekStep(){
        new ModDialog.Builder(this).setItems(new String[]{"5","10","15","30","60",Text.CUSTOM_SPEED},(dialog,index)->{
            if(index<5){AccountAppearance.prefs(this).edit().putInt(PlayerTools.STEP,new int[]{5,10,15,30,60}[index]).apply();rebuild();return;}
            Panel panel=Panel.with(this,skin,Text.SEEK_STEP);android.widget.EditText input=panel.field("1–60");input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);input.setText(Integer.toString(PlayerTools.step()));
            panel.primaryKeepOpen(Text.APPLY,()->{try{int value=Integer.parseInt(input.getText().toString());if(value<1 || value>60){Screen.say("1–60");return;}AccountAppearance.prefs(this).edit().putInt(PlayerTools.STEP,value).apply();panel.close();rebuild();}catch(Throwable ignored){Screen.say("1–60");}});panel.quiet(Text.CLOSE,null);panel.show();
        }).show();
    }
    private void showHiddenItems() {
        Panel panel=Panel.with(this,skin,Text.HIDDEN_ITEMS);
        LinearLayout rows=new LinearLayout(this);rows.setOrientation(LinearLayout.VERTICAL);
        String[] keys={Feed.KEY,Feed.KEY_LIVE,Feed.KEY_PHOTOS,Feed.KEY_STORIES,Feed.KEY_SUGGESTIONS};
        String[] labels={Text.HIDE_ADS,Text.HIDE_LIVE,Text.HIDE_PHOTOS,Text.HIDE_STORIES,Text.HIDE_SUGGESTIONS};
        int count=0;
        for(int i=0;i<keys.length;i++){
            final String key=keys[i];
            if(!(key.equals(Feed.KEY)?Feed.isEnabled():Feed.hides(key)))continue;
            count++;
            rows.addView(actionRow("visibility_off",labels[i],Text.HIDDEN_RESTORE,()->{
                if(key.equals(Feed.KEY))Feed.setEnabled(false);else Feed.setHides(key,false);
                if(key.equals(Feed.KEY_LIVE))markChanged();
                panel.close();rebuild();Screen.say(Text.HIDDEN_NEXT_PAGE);
            }));
        }
        String[] railNames={Text.RAIL_LIKE,Text.RAIL_COMMENT,Text.RAIL_FAV,Text.RAIL_SHARE};
        for(int i=0;i<4;i++)if(!FeedRail.shown(i)){
            final int kind=i;count++;
            rows.addView(actionRow("visibility_off",railNames[i],Text.HIDDEN_RESTORE,()->{
                FeedRail.setShown(kind,true);panel.close();rebuild();
            }));
        }
        for(java.util.Map.Entry<Integer,String> card:FeedBlacklist.cards().entrySet()){
            final int type=card.getKey();count++;
            rows.addView(actionRow("group",card.getValue(),Text.HIDDEN_RESTORE,()->{FeedBlacklist.removeCard(type);panel.close();rebuild();}));
        }
        for(java.util.Map.Entry<String,String> author:FeedBlacklist.items().entrySet()){
            final String uid=author.getKey();count++;
            rows.addView(actionRow("group",author.getValue(),Text.HIDDEN_RESTORE,()->{FeedBlacklist.remove(uid);panel.close();rebuild();}));
        }
        if(count==0)rows.addView(caption(Text.HIDDEN_EMPTY));
        else {
            rows.addView(caption(Text.HIDDEN_NEXT_PAGE));
            panel.primary(Text.HIDDEN_RESTORE_ALL,()->{
                boolean liveWasHidden=Feed.hides(Feed.KEY_LIVE);
                Feed.setEnabled(false);Feed.setHides(Feed.KEY_LIVE,false);Feed.setHides(Feed.KEY_PHOTOS,false);
                Feed.setHides(Feed.KEY_STORIES,false);Feed.setHides(Feed.KEY_SUGGESTIONS,false);FeedBlacklist.clear();
                for(int i=0;i<4;i++)FeedRail.setShown(i,true);
                if(liveWasHidden)markChanged();
                rebuild();
            });
        }
        panel.view(rows);panel.quiet(Text.CLOSE,null);panel.show();
    }

    /** One thing on a settings page that a search can lead to: a row, or a line of text. */
    private static final class Found {
        final String section, title, words;
        final int pageGroup;
        Found(String section, String title, String words) { this(section, title, words, 0); }
        Found(String section, String title, String words, int pageGroup) {
            this.section = section; this.title = title; this.words = words; this.pageGroup = pageGroup;
        }
    }

    /** Everything on the pages just built, row by row, with the words under each (i) too. */
    private java.util.List<Found> harvest(int from) {
        java.util.List<Found> out = new java.util.ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        String section = null;
        for (int i = from; i < column.getChildCount(); i++) {
            View item = column.getChildAt(i);
            if (item instanceof TextView && sectionTargets.containsValue(item)) {
                section = String.valueOf(((TextView) item).getText());
                continue;
            }
            if (section == null || (Version.LITE && !SettingsCatalog.inLite(section))) continue;
            collect(item, section, 0, out, seen);
        }
        harvestPage(POWER_PAGE, Local.of("Оптимизация"), () -> SettingsPages.power(this), out, seen);
        harvestPage(EXTRAS_PAGE, Local.of("Дополнительно"), this::extrasPage, out, seen);
        harvestPage(5, Local.of("О моде"), this::aboutModPage, out, seen);
        return out;
    }

    private void harvestPage(int pageGroup, String defaultSection, Runnable builder,
                             java.util.List<Found> out, java.util.Set<String> seen) {
        int start = column.getChildCount();
        java.util.Map<String, View> savedSections = new java.util.HashMap<>(sectionTargets);
        java.util.Map<String, View> savedSettings = new java.util.HashMap<>(settingTargets);
        try {
            builder.run();
            String currentSection = defaultSection;
            for (int i = start; i < column.getChildCount(); i++) {
                View item = column.getChildAt(i);
                if (item instanceof TextView && sectionTargets.containsValue(item)) {
                    currentSection = String.valueOf(((TextView) item).getText());
                    continue;
                }
                collect(item, currentSection, pageGroup, out, seen);
            }
        } catch (Throwable ignored) {
        } finally {
            while (column.getChildCount() > start) column.removeViewAt(start);
            sectionTargets.clear();
            sectionTargets.putAll(savedSections);
            settingTargets.clear();
            settingTargets.putAll(savedSettings);
        }
    }

    private void collect(View view, String section, int pageGroup, java.util.List<Found> out, java.util.Set<String> seen) {
        if (view == null || view.getVisibility() == View.GONE) return;
        LinearLayout row = functionRow(view);
        if (row != null) {
            String title = String.valueOf(firstText(row).getText()).trim();
            StringBuilder words = new StringBuilder();
            texts(row, words);
            Object note = row.getTag(INFO);
            if (note instanceof String[]) words.append(' ').append(((String[]) note)[0]);
            if (title.length() > 1 && seen.add(pageGroup + "\n" + section + "\n" + title))
                out.add(new Found(section, title, words.toString(), pageGroup));
            return;
        }
        if (view instanceof TextView) {
            String text = String.valueOf(((TextView) view).getText()).trim();
            if (text.length() > 2 && seen.add(pageGroup + "\n" + section + "\n" + text))
                out.add(new Found(section, text, text, pageGroup));
            return;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) collect(group.getChildAt(i), section, pageGroup, out, seen);
        }
    }

    private static void texts(View view, StringBuilder into) {
        if (view instanceof TextView) into.append(' ').append(((TextView) view).getText());
        else if (view instanceof ViewGroup)
            for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) texts(((ViewGroup) view).getChildAt(i), into);
    }

    /** Lower case, ё as е: what people type and what the pages say should meet. */
    private static String plain(String words) {
        return words == null ? "" : words.toLowerCase(Locale.ROOT).replace('ё', 'е');
    }

    /** Every word of the query is somewhere in it; a long word may differ in its ending. */
    private boolean matches(String haystack) {
        String hay = plain(haystack);
        for (String word : plain(searchQuery).split("\\s+")) {
            if (word.length() == 0) continue;
            if (hay.contains(word)) continue;
            if (word.length() > 5 && hay.contains(word.substring(0, word.length() - 2))) continue;
            return false;
        }
        return true;
    }

    private void searchResults(java.util.List<Found> index) {
        column.addView(section(Text.SEARCH_RESULTS));
        LinearLayout results = card();
        int found = 0;
        // whole pages first, by their names and what they are for
        for (SettingsCatalog.Shelf shelf : SettingsCatalog.shelves()) {
            if (Version.LITE && shelf.sections.length > 0 && !SettingsCatalog.inLite(shelf.sections[0])) continue;
            if (!matches(shelf.title + " " + shelf.note)) continue;
            final SettingsCatalog.Shelf to = shelf;
            results.addView(actionRow(shelf.icon, shelf.title, groupName(shelf.group), () -> {
                searchOpen = false;
                hideKeyboard();
                searchQuery = "";
                settingsGroup = to.group;
                settingsPage = to.id;
                page.scrollTo(0, 0);
                navigate();
            }));
            found++;
        }
        // top-level special pages (Optimization, Extras, About)
        String[][] specialPages = {
                {"speed", Local.of("Оптимизация"), Local.of("Батарея, декодеры, сеть, память и отклик")},
                {"star", Local.of("Дополнительно"), Local.of("Премиальный виброотклик и тактильные эффекты")},
                {"info", Local.of("О моде"), Local.of("Версия, автор и информация о моде")}
        };
        int[] specialGroups = {POWER_PAGE, EXTRAS_PAGE, 5};
        for (int sp = 0; sp < specialPages.length; sp++) {
            if (!matches(specialPages[sp][1] + " " + specialPages[sp][2])) continue;
            final int targetGroup = specialGroups[sp];
            results.addView(actionRow(specialPages[sp][0], specialPages[sp][1], specialPages[sp][2], () -> {
                searchOpen = false;
                hideKeyboard();
                searchQuery = "";
                if (targetGroup == POWER_PAGE) {
                    powerFromEnergy = false;
                    powerFromSettings = true;
                }
                settingsGroup = targetGroup;
                settingsPage = null;
                page.scrollTo(0, 0);
                navigate();
            }));
            found++;
        }
        // then the rows: a name that matches before a row that only mentions it
        java.util.List<Found> named = new java.util.ArrayList<>(), mentioned = new java.util.ArrayList<>();
        for (Found one : index) {
            if (matches(one.title)) named.add(one);
            else if (matches(one.title + " " + one.words + " " + one.section)) mentioned.add(one);
        }
        named.addAll(mentioned);
        for (int i = 0; i < named.size() && i < 40; i++) {
            final Found one = named.get(i);
            String where;
            if (one.pageGroup != 0) {
                String pageTitle = one.pageGroup == POWER_PAGE ? Local.of("Оптимизация")
                        : one.pageGroup == EXTRAS_PAGE ? Local.of("Дополнительно")
                        : Local.of("О моде");
                where = (one.section == null || one.section.equals(pageTitle))
                        ? pageTitle : pageTitle + " · " + one.section;
            } else {
                SettingsCatalog.Shelf home = SettingsCatalog.shelfOfSection(one.section);
                where = home == null ? one.section : home.title.equals(one.section) ? home.title : home.title + " · " + one.section;
            }
            String title = one.title.length() > 70 ? one.title.substring(0, 68).trim() + "…" : one.title;
            results.addView(actionRow("search", title, where, () -> openFound(one)));
            found++;
        }
        if (found == 0) {
            // the old list of synonyms, for words no page says
            found += searchHit(results, Text.REGION, Text.SEARCH_REGION, () -> { });
            found += searchHit(results, Text.THEME, Text.SEARCH_ACCENT, () -> { themeColoursOpen = true; });
            found += searchHit(results, Text.THEME, Text.SEARCH_THEME, () -> { themeColoursOpen = true; });
            found += searchHit(results, Text.FEED, Text.SEARCH_FEED, () -> { });
            found += searchHit(results, Text.VIDEO, Text.SEARCH_VIDEO, () -> { });
            found += searchHit(results, Text.DOWNLOADS, Text.SEARCH_DOWNLOADS, () -> { });
            found += searchHit(results, Text.BACKUP, Text.SEARCH_BACKUP, () -> { });
        }
        if (found == 0) results.addView(caption(Text.SEARCH_NONE));
        column.addView(wrap(results));
    }

    /** Opens the page a found row is on and brings the row into view. */
    private void openFound(Found one) {
        searchOpen = false;
        hideKeyboard();
        searchQuery = "";
        if (one.pageGroup != 0) {
            if (one.pageGroup == POWER_PAGE) {
                powerFromEnergy = false;
                powerFromSettings = true;
            }
            settingsGroup = one.pageGroup;
            settingsPage = null;
        } else {
            settingsGroup = groupOf(one.section);
            SettingsCatalog.Shelf to = SettingsCatalog.shelfOfSection(one.section);
            settingsPage = to == null ? null : to.id;
        }
        page.scrollTo(0, 0);
        navigate();
        page.post(() -> {
            View target = shown(column, one.title);
            if (target == null) target = sectionTargets.get(one.section);
            if (target == null) return;
            View row = target.getParent() instanceof LinearLayout ? (View) target.getParent() : target;
            int offset = 0;
            View cursor = target;
            while (cursor != column && cursor != null) {
                offset += cursor.getTop();
                if (!(cursor.getParent() instanceof View)) break;
                cursor = (View) cursor.getParent();
            }
            page.smoothScrollTo(0, Math.max(0, offset - dp(96)));
            Motion.change(row);
        });
    }

    /** The visible text on the page that says exactly this. */
    private static View shown(View view, String text) {
        if (view == null || view.getVisibility() != View.VISIBLE) return null;
        if (view instanceof TextView) return text.equals(String.valueOf(((TextView) view).getText()).trim()) ? view : null;
        if (view instanceof ViewGroup)
            for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) {
                View hit = shown(((ViewGroup) view).getChildAt(i), text);
                if (hit != null) return hit;
            }
        return null;
    }

    private int searchHit(LinearLayout into, String title, String words, final Runnable open) {
        if (!matchesSearch(title + " " + words)) return 0;
        if (into.getChildCount() > 0) into.addView(line());
        into.addView(actionRow("search", title, currentValue(title), () -> {
            open.run();
            searchOpen = false;
            hideKeyboard();
            searchQuery = "";
            settingsGroup = groupOf(title);
            SettingsCatalog.Shelf to = SettingsCatalog.shelfOfSection(title);
            settingsPage = to == null ? null : to.id;
            page.scrollTo(0, 0);
            rebuild();
            final View target = sectionTargets.get(title);
            if (target != null) page.post(() -> page.smoothScrollTo(0, target.getTop()));
        }));
        return 1;
    }

    private String currentValue(String title){
        if(title.equals(Text.ACCENT))return String.format(Locale.US,"#%06X",Accent.colour()&0xFFFFFF);
        if(title.equals(Text.THEME))return Themes.isEnabled()?Local.of("Включена"):Local.of("Выключена");
        if(title.equals(Text.FEED))return Feed.isEnabled()?Local.of("Реклама скрыта"):Local.of("Реклама разрешена");
        if(title.equals(Text.DOWNLOADS))return Download.isEnabled()?Local.of("Без водяного знака"):Local.of("Обычное сохранение");
        if(title.equals(Text.PROFILE_STYLE))return Account.profileHandle()==null?Local.of("Откройте свой профиль"):"@"+Account.profileHandle();
        return Local.of("Открыть настройки");
    }
    private boolean matchesSearch(String words) {
        return words.toLowerCase(Locale.ROOT).contains(searchQuery);
    }

    View section(String text) {
        renderDisclosureKey=null;
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextColor(accentInk());
        M3Type.titleSmall(view);
        view.setPadding(dp(32), dp(20), dp(16), dp(8));
        sectionTargets.put(text, view);
        return view;
    }

    private String groupName(int group) {
        switch (group) {
            case 1: return Local.of("Оформление");
            case 2: return Local.of("Профиль");
            case 3: return Local.of("Лента и видео");
            case 4: return Local.of("Инструменты");
            case 5: return Local.of("О моде");
            case 7: return Local.of("Чаты, серии, уведомления");
            default: return Version.BRAND;
        }
    }

    private void showSectionHelp() {
        String[] notes = {"", Local.of("Тема, акцент, падающий снег и размытие в движении."),
                Local.of("Вид профиля, аккаунт и репосты."),
                Local.of("Лента, видео, защита экрана и регион."),
                Local.of("Скачивание, чистые ссылки, копии настроек и диагностика."),
                Local.of("Версия, автор и информация о моде."), "",
                Local.of("Режим призрака, автопродление серий и уведомления мода.")};
        Panel.with(this,skin,Local.of("Подсказки")).text(notes[Math.max(0,Math.min(notes.length-1,settingsGroup))])
                .primary(Local.of("Понятно"),null).show();
    }

    private View groupNavigation() {
        LinearLayout list = card();
        String[] icons = {"palette", "group", "play_circle", "tune", "info", "", "chat"};
        String[] notes = {Local.of("Тема, акцент, снег и размытие"),
                Local.of("Вид профиля, аккаунт и репосты"),
                Local.of("Лента, видео, защита экрана и регион"),
                Local.of("Скачивание, чистые ссылки, копии и диагностика"),
                Local.of("Версия, автор и информация о моде"), "",
                Local.of("Призрак, серии и уведомления")};
        int[] shelf = Version.LITE ? new int[] {1, 3, 2, 4, 5} : new int[] {1, 2, 3, 7, 4, 5};
        for (int n = 0; n < shelf.length; n++) {
            final int i = shelf[n];
            final int chosen = i;
            if (i == 5) {
                if (n > 0) list.addView(line());
                list.addView(topNavRow("speed", Local.of("Оптимизация"),
                        Local.of("Батарея, декодеры, сеть, память и отклик"), () -> {
                    if (navigating) return; navigating = true;
                    Motion.navigate(column, 1f, () -> {
                        powerFromEnergy = false;
                        powerFromSettings = true;
                        settingsGroup = POWER_PAGE;
                        settingsPage = null;
                        page.scrollTo(0, 0);
                        navigate();
                        navigating = false;
                    });
                }));
                list.addView(line());
                list.addView(topNavRow("star", Local.of("Дополнительно"),
                        Local.of("Премиальный виброотклик и тактильные эффекты"), () -> {
                    if (navigating) return; navigating = true;
                    Motion.navigate(column, 1f, () -> {
                        settingsGroup = EXTRAS_PAGE;
                        settingsPage = null;
                        page.scrollTo(0, 0);
                        navigate();
                        navigating = false;
                    });
                }));
            }
            if (n > 0) list.addView(line());
            LinearLayout entry = row();
            entry.setPadding(dp(16),dp(14),dp(20),dp(14));
            entry.addView(icon(icons[i-1],false,40));
            LinearLayout words = new LinearLayout(this); words.setOrientation(LinearLayout.VERTICAL);
            TextView head = label(groupName(i)); head.setTextSize(17);
            head.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
            words.addView(head);words.addView(detail(notes[i-1]));entry.setContentDescription(groupName(i)+". "+notes[i-1]);
            entry.addView(words,grow()); entry.addView(away());
            entry.setMinimumHeight(dp(72));Motion.touch(entry);
            entry.setOnClickListener(v -> {
                if(navigating)return;navigating=true;
                Motion.navigate(column,1f,()->{settingsGroup=chosen;settingsPage=null;page.scrollTo(0,0);navigate();navigating=false;});
            });
            list.addView(entry);
        }
        return wrap(list);
    }

    private LinearLayout topNavRow(String iconName, String titleText, String noteText, Runnable onTap) {
        LinearLayout entry = row();
        entry.setPadding(dp(16), dp(14), dp(20), dp(14));
        entry.addView(icon(iconName, false, 40));
        LinearLayout words = new LinearLayout(this);
        words.setOrientation(LinearLayout.VERTICAL);
        TextView head = label(titleText);
        head.setTextSize(17);
        head.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        words.addView(head);
        words.addView(detail(noteText));
        entry.setContentDescription(titleText + ". " + noteText);
        entry.addView(words, grow());
        entry.addView(away());
        entry.setMinimumHeight(dp(72));
        Motion.touch(entry);
        entry.setOnClickListener(v -> onTap.run());
        return entry;
    }

    private void extrasPage() {
        column.addView(section(Local.of("Премиальный виброотклик")));
        LinearLayout haptic = card();
        haptic.addView(liveToggleRow("tune", Local.of("Премиальный виброотклик"), HapticEngine.isEnabled(), on -> {
            HapticEngine.setEnabled(on);
            if (on) HapticEngine.play(this, HapticEngine.SWITCH_ON);
            rebuildAfterSwitchAnimation();
        }));
        haptic.addView(quiet(Local.of("Глубокий линейный виброотклик для Oppo, OnePlus, Vivo, Samsung и Android HD. Если в Оптимизации включено отключение вибрации, оно временно ставится на паузу и возвращается при выключении.")));
        haptic.addView(quiet(Local.of("Движок") + ": " + HapticEngine.backendName(this)));
        if (HapticEngine.isEnabled()) {
            haptic.addView(line());
            haptic.addView(liveToggleRow("flare", Local.of("Расширенный тактильный отклик"), HapticEngine.isExtended(), on -> {
                HapticEngine.setExtended(on);
                if (on) HapticEngine.play(this, HapticEngine.SWITCH_ON);
            }));
            haptic.addView(quiet(Local.of("Добавляет мягкие тактильные эффекты при нажатии кнопок, переключении вкладок, свайпе видео, движении ползунков и открытии меню.")));
            haptic.addView(line());
            String[] levels = {Local.of("Мягкий"), Local.of("Средний"), Local.of("Глубокий")};
            haptic.addView(segmented(levels, HapticEngine.intensity(), index -> {
                HapticEngine.setIntensity(index);
                HapticEngine.play(this, HapticEngine.TAP_CRISP);
            }));
            haptic.addView(line());
            haptic.addView(actionRow("favorite_border", Local.of("Проверить отклик: Лайк"),
                    Local.of("Двойной импульс линейного мотора"),
                    () -> HapticEngine.play(this, HapticEngine.HEART_LIKE)));
            haptic.addView(line());
            haptic.addView(actionRow("speed", Local.of("Проверить отклик: Щелчок"),
                    Local.of("Чёткий тактильный клик"),
                    () -> HapticEngine.play(this, HapticEngine.TAP_CRISP)));
            haptic.addView(line());
            haptic.addView(actionRow("verified_user", Local.of("Проверить отклик: Успех"),
                    Local.of("Двухступенчатый отклик подтверждения"),
                    () -> HapticEngine.play(this, HapticEngine.SUCCESS)));
            haptic.addView(line());
            haptic.addView(actionRow("swap_horiz", Local.of("Проверить отклик: Свайп"),
                    Local.of("Мягкий магнитный импульс при смене видео"),
                    () -> HapticEngine.play(this, HapticEngine.FEED_SWIPE)));
        }
        column.addView(wrap(haptic));

        column.addView(section(Local.of("Комментарии")));
        LinearLayout commentsCard = card();
        commentsCard.addView(liveToggleRow("favorite_border", Local.of("Двойной клик для лайка"),
                CommentDoubleTap.isEnabled(), on -> {
                    CommentDoubleTap.setEnabled(on);
                    if (on) HapticEngine.play(this, HapticEngine.SWITCH_ON);
                }));
        commentsCard.addView(quiet(Local.of("Два быстрых нажатия по комментарию ставят ему лайк.")));
        column.addView(wrap(commentsCard));
    }

    /**
     * Which shelf a section lives on.
     * 1 look, 2 profile, 3 feed and video, 4 tools, 5 about, 7 friends and chats.
     */
    private int groupOf(String section) {
        SettingsCatalog.Shelf one = SettingsCatalog.shelfOfSection(section);
        return one == null ? 4 : one.group;
    }

    /** The pages of a shelf, each with what it is for. */
    private View shelfList(java.util.List<SettingsCatalog.Shelf> pages) {
        LinearLayout list = card();
        for (int n = 0; n < pages.size(); n++) {
            final SettingsCatalog.Shelf one = pages.get(n);
            if (n > 0) list.addView(line());
            LinearLayout entry = row();
            entry.setPadding(dp(16), dp(12), dp(20), dp(12));
            entry.addView(icon(one.icon, false, 44));
            LinearLayout words = new LinearLayout(this); words.setOrientation(LinearLayout.VERTICAL);
            TextView head = label(one.title); head.setTextSize(16);
            head.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            words.addView(head);
            if (one.note.length() > 0) words.addView(detail(one.note));
            entry.setContentDescription(one.title + ". " + one.note);
            entry.addView(words, grow()); entry.addView(away());
            entry.setMinimumHeight(dp(72)); Motion.touch(entry);
            entry.setOnClickListener(v -> {
                if (navigating) return; navigating = true;
                Motion.navigate(column, 1f, () -> { settingsPage = one.id; page.scrollTo(0, 0); navigate(); navigating = false; });
            });
            list.addView(entry);
        }
        return wrap(list);
    }

    /** A line under a page's title saying what the page is for. */
    private View lead(String words) {
        TextView view = new TextView(this);
        view.setText(words);
        view.setTextColor(skin.muted());
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        view.setLineSpacing(0, 1.1f);
        view.setPadding(dp(24), 0, dp(24), dp(10));
        return view;
    }

    /** The sections whose cards hold one or two rows with a name: short enough to sit on the shelf's page. */
    private java.util.Set<String> smallSections(int contentStart) {
        java.util.Map<String, Integer> rows = new java.util.HashMap<>();
        java.util.Set<String> odd = new java.util.HashSet<>();
        String section = null;
        for (int i = contentStart; i < column.getChildCount(); i++) {
            View item = column.getChildAt(i);
            if (item instanceof TextView && sectionTargets.containsValue(item)) {
                section = ((TextView) item).getText().toString();
                if (!rows.containsKey(section)) rows.put(section, 0);
                continue;
            }
            if (section == null) continue;
            int count = 0;
            boolean other = false;
            if (item instanceof ViewGroup && ((ViewGroup) item).getChildCount() > 0
                    && ((ViewGroup) item).getChildAt(0) instanceof Expressive.Group) {
                ViewGroup card = (ViewGroup) ((ViewGroup) item).getChildAt(0);
                for (int k = 0; k < card.getChildCount(); k++) {
                    View row = card.getChildAt(k);
                    if (row.getVisibility() == View.GONE) continue;
                    if (functionRow(row) != null || holdsSlider(row)) count++;
                    // a carousel, a picker, anything taller than a row: not a short page
                    else if (!(row instanceof TextView)) other = true;
                }
            } else if (item.getTag(LEAD) == null) other = true;
            rows.put(section, rows.get(section) + count);
            if (other) odd.add(section);
        }
        java.util.Set<String> small = new java.util.HashSet<>();
        for (java.util.Map.Entry<String, Integer> one : rows.entrySet())
            if (one.getValue() >= 1 && one.getValue() <= 2 && !odd.contains(one.getKey())) small.add(one.getKey());
        // these stay on the shelf's page whatever is switched on in them: a page that
        // jumps into a tab of its own the moment its switch is turned is worse than none
        small.add(Text.THEME);
        small.add(SNOW);
        small.add(MOTION_BLUR);
        small.add(CLEAN_LINKS);
        small.add(Text.FORK_NOTICE_TITLE);
        small.add(Text.LINKS);
        small.add(Text.THANKS);
        return small;
    }

    /** A slider with its name above it: one setting, a row like any other. */
    private static boolean holdsSlider(View row) {
        if (row instanceof android.widget.SeekBar) return true;
        if (!(row instanceof ViewGroup)) return false;
        ViewGroup group = (ViewGroup) row;
        for (int i = 0; i < group.getChildCount() && i < 4; i++) if (group.getChildAt(i) instanceof android.widget.SeekBar) return true;
        return false;
    }

    /** Show only these sections, each under its own heading. */
    private void filterSections(int from, java.util.Set<String> sections) {
        boolean shown = false;
        for (int i = from; i < column.getChildCount(); i++) {
            View item = column.getChildAt(i);
            if (item instanceof TextView && sectionTargets.containsValue(item)) {
                String section = ((TextView) item).getText().toString();
                shown = sections.contains(section) && (!Version.LITE || SettingsCatalog.inLite(section));
                if (shown && (section.equals(SNOW) || section.equals(MOTION_BLUR))) {
                    item.setVisibility(View.GONE);
                    continue;
                }
            } else if (item.getTag(LEAD) != null) continue;
            item.setVisibility(shown ? View.VISIBLE : View.GONE);
        }
    }

    private void filterGroup(int contentStart) {
        SettingsCatalog.Shelf open = SettingsCatalog.shelf(settingsPage);
        boolean shown = false, offered = true;
        for (int i = contentStart; i < column.getChildCount(); i++) {
            View item = column.getChildAt(i);
            if (item instanceof TextView && sectionTargets.containsValue(item)) {
                String section = ((TextView) item).getText().toString();
                shown = false;
                if (open != null) for (String name : open.sections) shown |= name.equals(section);
                offered = !Version.LITE || SettingsCatalog.inLite(section);
                // a page of one section already says its name in the title
                if (shown && open != null && open.sections.length == 1) { item.setVisibility(View.GONE); continue; }
            } else if (item.getTag(LEAD) != null) continue;
            item.setVisibility(shown && offered ? View.VISIBLE : View.GONE);
        }
    }
    private static final int LEAD = 0x7e0c0340;

    private static final String BURN = SettingsCatalog.BURN,
            SNOW = SettingsCatalog.SNOW,
            SNOW_NOTE = SettingsCatalog.SNOW_NOTE;
    private static final boolean EDITOR_READY = false;
    private static final String EDITOR = Local.of("Редактор интерфейса"),
            EDITOR_NOTE = Local.of("Прячь, двигай и перекрашивай что угодно"),
            CLEAN_LINKS = SettingsCatalog.CLEAN_LINKS,
            CLEAN_LINKS_NOTE = SettingsCatalog.CLEAN_LINKS_NOTE,
            MOTION_BLUR = SettingsCatalog.MOTION_BLUR,
            MOTION_BLUR_NOTE = SettingsCatalog.MOTION_BLUR_NOTE,
            STATS = Local.of("Статистика видео"),
            STATS_NOTE = Local.of("Подробные цифры любого ролика"),
            TYPING = Local.of("Анимация набора текста"),
            TYPING_NOTE = Local.of("Буквы пружинят, пока печатаешь"),
            REPOSTS = SettingsCatalog.REPOSTS,
            REPOSTS_NOTE = SettingsCatalog.REPOSTS_NOTE,
            MESSAGES = Local.of("Личные сообщения"),
            MESSAGES_NOTE = Local.of("Папки чатов и полоса историй"),
            INBOX_CLEAN = Local.of("Что скрыть во «Входящих»"),
            GHOST = SettingsCatalog.GHOST,
            GHOST_NOTE = SettingsCatalog.GHOST_NOTE;

    private boolean navigating;
    /** The pages as last built, reused while only moving between them. */
    private java.util.List<View> built;
    private boolean keepPages;

    /** Builds the pages off screen, into `built`, for the first move to use. */
    private void prebuild() {
        if (built != null || isFinishing() || isDestroyed()) return;
        LinearLayout real = column;
        LinearLayout scratch = new LinearLayout(this);
        scratch.setOrientation(LinearLayout.VERTICAL);
        column = scratch;
        try {
            sectionTargets.clear();settingTargets.clear();
            disclosureBodies.clear();disclosureArrows.clear();
            buildContent();
            java.util.List<View> pages = new java.util.ArrayList<>();
            for (int i = 0; i < scratch.getChildCount(); i++) pages.add(scratch.getChildAt(i));
            scratch.removeAllViews();
            built = pages;
        } catch (Throwable error) {
            built = null;
            Diary.note("settings prebuild: " + error);
        } finally {
            column = real;
        }
    }

    /** Moving to another page: shown from the pages already built. */
    private void navigate() {
        keepPages = true;
        rebuild();
    }
    private void goBack() {
        if(navigating)return;
        if (settingsGroup == ENERGY_PAGE || settingsGroup == STATS_PAGE) { finish(); return; }
        if (settingsGroup == EXTRAS_PAGE) {
            navigating = true;
            Motion.navigate(column, -1f, () -> {
                settingsGroup = 0;
                settingsPage = null;
                page.scrollTo(0, 0);
                navigate();
                navigating = false;
            });
            return;
        }
        if (settingsGroup == POWER_PAGE) {
            if (powerFromEnergy) {
                powerFromEnergy = false;
                settingsGroup = ENERGY_PAGE;
                page.scrollTo(0, 0);
                rebuild();
                return;
            }
            if (powerFromSettings) {
                powerFromSettings = false;
                navigating = true;
                Motion.navigate(column, -1f, () -> {
                    settingsGroup = 0;
                    settingsPage = null;
                    page.scrollTo(0, 0);
                    navigate();
                    navigating = false;
                });
                return;
            }
            finish();
            return;
        }
        if (settingsGroup == ABOUT_DETAILS_PAGE) {
            navigating = true;
            Motion.navigate(column, -1f, () -> {
                settingsGroup = 5;
                settingsPage = null;
                page.scrollTo(0, 0);
                rebuild();
                navigating = false;
            });
            return;
        }
        if (searchOpen || searchQuery.length() > 0) { searchOpen = false; hideKeyboard(); searchQuery = ""; rebuild(); }
        else if (settingsPage != null && SettingsCatalog.shelvesOf(settingsGroup).size() > 1) {
            navigating=true;Motion.navigate(column,-1f,()->{settingsPage=null;navigate();navigating=false;});
        }
        else if (settingsGroup == COUNTRY_PAGE) {
            // back to where the country was chosen from
            navigating=true;Motion.navigate(column,-1f,()->{settingsGroup=countryFromGroup;settingsPage=countryFromPage;page.scrollTo(0,0);rebuild();navigating=false;});
        }
        else if (settingsGroup != 0) {
            // the flags are reached from diagnostics in tools, so that is where back leads
            final int to = settingsGroup == FLAGS_PAGE ? 4 : 0;
            navigating=true;Motion.navigate(column,-1f,()->{settingsGroup=to;settingsPage=to==4?"diagnostics":null;navigate();navigating=false;});
        }
        else finish();
    }

    @Override public void onBackPressed() { goBack(); }

    @Override protected void onDestroy() {
        if (column != null) { column.removeCallbacks(delayedRebuild); column.animate().withEndAction(null).cancel(); column.removeAllViews(); }
        if (page != null) {
            if (scrollRestore != null) page.removeCallbacks(scrollRestore);
            if (scrollRestoreListener != null && page.getViewTreeObserver().isAlive())
                page.getViewTreeObserver().removeOnPreDrawListener(scrollRestoreListener);
        }
        scrollRestoreListener = null;
        built = null;
        super.onDestroy();
    }

    private View caption(String message) {
        TextView view = new TextView(this);
        view.setText(message);
        view.setTextColor(skin.muted());
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        view.setPadding(dp(16), dp(12), dp(16), dp(4));
        return view;
    }

    /**
     * A segmented list in Material 3 Expressive: every row is a tile of its own,
     * with large outer corners, small inner ones and a thin gap between them.
     */
    LinearLayout card() {
        return new Expressive.Group(this, skin.card, (Accent.colour() & 0xFFFFFF) | 0x33000000);
    }

    /** A caption of a function, which wrap() turns into the (i) of the function's row. */
    private static final int CAPTION = 0x7e0c0440, INFO = 0x7e0c0441;

    /**
     * What a function is about goes behind a round (i) at the right of its row, not into a tile
     * of its own: a caption is given to the row above it, or to the one below when it comes first.
     * A caption with no row beside it stays as it was.
     */
    private void explain(ViewGroup card) {
        for (int i = 0; i < card.getChildCount(); i++) {
            Object note = card.getChildAt(i).getTag(CAPTION);
            if (!(note instanceof String) || ((String) note).length() == 0) continue;
            LinearLayout row = null;
            for (int k = i - 1; k >= 0 && row == null; k--) row = functionRow(card.getChildAt(k));
            for (int k = i + 1; k < card.getChildCount() && row == null; k++) row = functionRow(card.getChildAt(k));
            if (row == null) continue;
            card.removeViewAt(i);
            i--;
            info(row, (String) note);
        }
    }

    /** A row with a name on it: a switch, a choice or an action. */
    private LinearLayout functionRow(View view) {
        if (!(view instanceof LinearLayout) || view.getVisibility() != View.VISIBLE) return null;
        LinearLayout row = (LinearLayout) view;
        if (row.getOrientation() != LinearLayout.HORIZONTAL || row.getChildCount() < 2) return null;
        return firstText(row) != null ? row : null;
    }

    private void info(LinearLayout row, final String note) {
        Object had = row.getTag(INFO);
        if (had instanceof String[]) {
            ((String[]) had)[0] = ((String[]) had)[0] + "\n\n" + note;
            return;
        }
        final String[] said = {note};
        row.setTag(INFO, said);
        int after = row.getChildCount() - 1;
        for (int i = 0; i < row.getChildCount(); i++) {
            if (firstText(row.getChildAt(i)) != null) {
                after = i;
                break;
            }
        }
        TextView name = firstText(row);
        final String title = name == null ? "" : String.valueOf(name.getText());
        android.widget.ImageView button = new android.widget.ImageView(this);
        button.setImageDrawable(SettingsGlyph.make("info", skin.muted()));
        button.setPadding(dp(8), dp(8), dp(8), dp(8));
        GradientDrawable round = new GradientDrawable();
        round.setShape(GradientDrawable.OVAL);
        round.setColor(0xFFFFFFFF);
        button.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf((Accent.colour() & 0xFFFFFF) | 0x33000000), null, round));
        button.setContentDescription(title);
        button.setOnClickListener(v -> Panel.with(this, skin, title).text(said[0]).primary(Local.of("Понятно"), null).show());
        LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(dp(40), dp(40));
        place.rightMargin = dp(4);
        row.addView(button, Math.min(after + 1, row.getChildCount()), place);
    }

    private static TextView firstText(View view) {
        if (view instanceof TextView) return (TextView) view;
        if (!(view instanceof ViewGroup)) return null;
        ViewGroup group = (ViewGroup) view;
        for (int i = 0; i < group.getChildCount(); i++) {
            TextView found = firstText(group.getChildAt(i));
            if (found != null) return found;
        }
        return null;
    }

    /** A lone row is a one-tile list, so it looks like every other group. */
    View wrap(View card) {
        if (card instanceof Expressive.Group) explain((ViewGroup) card);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(edge(), 0, edge(), dp(6));
        if (!(card instanceof Expressive.Group)) {
            LinearLayout single = card();
            single.addView(card);
            card = single;
        }
        box.addView(card, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return box;
    }

    /** The side margin of the page: 16 in Material 3, as a compact window has it. */
    private int edge() {
        return dp(16);
    }

    /** The accent as text on the page: lighter on dark, darker on light. */
    int accentInk() {
        return skin.dark() ? Expressive.mix(Accent.colour(), 0xFFFFFFFF, 0.45f)
                : Expressive.mix(Accent.colour(), 0xFF000000, 0.35f);
    }

    /** Icons of rows: the text colour a little back, like on-surface-variant. */
    private int iconInk() {
        return Expressive.mix(skin.card, skin.text, 0.78f);
    }

    /** The accent laid thin over the card: the tonal container of M3. */
    private int accentTonal() {
        return Expressive.mix(skin.card, Accent.colour(), 0.24f);
    }

    View line() {
        View spacer=new View(this);spacer.setVisibility(View.GONE);
        spacer.setLayoutParams(new LinearLayout.LayoutParams(0,0));return spacer;
    }

    LinearLayout row() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(10), dp(16), dp(10));
        row.setMinimumHeight(dp(56));
        Motion.press(row);
        return row;
    }

    TextView label(String text) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextColor(skin.text);
        M3Type.line(view, 16, 0.5f);
        view.setIncludeFontPadding(false);view.setPadding(0,0,dp(12),0);
        return view;
    }

    TextView detail(String text) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextColor(skin.muted());
        M3Type.bodyMedium(view);
        view.setPadding(0, dp(2), 0, 0);
        view.setIncludeFontPadding(false);
        return view;
    }

    LinearLayout.LayoutParams grow() {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
    }

    private View sized(View view, int height) {
        if (height > 1) height = height <= 56 ? 56 : height <= 72 ? 72 : 88;
        if (height > 1) view.setMinimumHeight(dp(Math.max(56, height)));
        view.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                height <= 1 ? dp(height) : ViewGroup.LayoutParams.WRAP_CONTENT));
        return view;
    }

    /**
     * The bar itself: one line of why, and the button that does it.
     *
     * Painted in the card colour with a hairline above, so it reads as resting
     * on the page rather than floating over it, and padded underneath by
     * whatever the navigation bar takes -- otherwise the button sits under the
     * gesture pill.
     */
    private View restartBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.VERTICAL);
        styleRestartBar(bar);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.HORIZONTAL);
        content.setGravity(Gravity.CENTER_VERTICAL);
        content.setPadding(dp(20), dp(10), dp(12), dp(10));

        RestartSymbol symbol = new RestartSymbol(this, Accent.colour());
        LinearLayout.LayoutParams symbolSize = new LinearLayout.LayoutParams(dp(24),dp(24));
        symbolSize.rightMargin = dp(12);
        content.addView(symbol,symbolSize);

        TextView why = new TextView(this);
        why.setText(Text.RESTART_PENDING);
        why.setTextColor(skin.text);
        why.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        content.addView(why, grow());

        TextView button = new TextView(this);
        button.setText(Text.RESTART);
        button.setTextColor(onAccent());
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        button.setIncludeFontPadding(false);button.setGravity(Gravity.CENTER);
        button.setPadding(dp(16),0,dp(16),0);button.setMinWidth(dp(132));
        GradientDrawable pill = new GradientDrawable();
        pill.setColor(Accent.colour());
        pill.setCornerRadius(dp(24));
        button.setMinHeight(dp(48));
        button.setFocusable(true);
        button.setBackground(pill);
        button.setOnClickListener(v -> restartTikTok());
        LinearLayout.LayoutParams actionSize=new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,dp(48));actionSize.leftMargin=dp(12);content.addView(button,actionSize);
        why.setIncludeFontPadding(false);why.setMaxLines(2);why.setGravity(Gravity.CENTER_VERTICAL);
        restartSymbol=symbol;restartWhy=why;restartAction=button;restartBackground=pill;
        Motion.press(button);
        bar.addView(content);
        return bar;
    }

    /**
     * What to write on the accent: the palette holds a mint and a near-white
     * as well as the pink, and white letters on either of those are unreadable.
     */
    private int onAccent() {
        int colour = Accent.colour();
        int red = (colour >> 16) & 0xFF, green = (colour >> 8) & 0xFF, blue = colour & 0xFF;
        int brightness = (red * 299 + green * 587 + blue * 114) / 1000;
        return brightness > 150 ? 0xFF1C2C24 : 0xFFFFFFFF;
    }

    /**
     * How much of the bottom belongs to the system, keyboard excluded.
     *
     * The system window inset counts the keyboard as well, so a rebuild while
     * one was up -- adding a hashtag, say -- padded the restart bar by the
     * height of the keyboard and turned it into half a screen.
     */
    private int navigationBar() {
        try {
            android.view.WindowInsets insets = getWindow().getDecorView().getRootWindowInsets();
            if (insets == null) return 0;
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                return insets.getInsets(
                        android.view.WindowInsets.Type.navigationBars()).bottom;
            }
            return insets.getStableInsetBottom();
        } catch (Throwable ignored) {
        }
        return 0;
    }

    private int statusBar() {
        try {
            android.view.WindowInsets insets = getWindow().getDecorView().getRootWindowInsets();
            int top = 0;
            if (insets != null) {
                top = android.os.Build.VERSION.SDK_INT >= 30
                        ? insets.getInsets(
                                android.view.WindowInsets.Type.statusBars()).top
                        : insets.getStableInsetTop();
            }
            if (top > 0) return top;
        } catch (Throwable ignored) {
        }
        int id = getResources().getIdentifier("status_bar_height", "dimen", "android");
        return id > 0 ? getResources().getDimensionPixelSize(id) : dp(24);
    }

    int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    // ----------------------------------------------------- the small shapes

    private interface ColourChanged { void changed(int colour); }

    /** A full hue and saturation/value picker, with no colour-code entry. */
    private static final class AccentColourPicker extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float[] hsv = new float[3];
        private final int[] rainbow = {Color.RED, Color.YELLOW, Color.GREEN, Color.CYAN,
                Color.BLUE, 0xFFFF00FF, Color.RED};
        private ColourChanged changed;

        AccentColourPicker(Context context, int initial) {
            super(context);
            Color.colorToHSV(initial, hsv);
            setContentDescription(Text.ACCENT_PICKER);
        }

        void onColourChanged(ColourChanged listener) { changed = listener; }

        int colour() { return Color.HSVToColor(hsv); }
        void setColour(int colour){Color.colorToHSV(colour,hsv);invalidate();if(changed!=null)changed.changed(colour);}

        private float dp(float value) {
            return value * getResources().getDisplayMetrics().density;
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float pad = dp(10);
            float left = pad, right = getWidth() - pad, top = pad;
            float bottom = getHeight() - dp(42);
            int pureHue = Color.HSVToColor(new float[] {hsv[0], 1f, 1f});
            paint.setShader(new LinearGradient(left, top, right, top,
                    Color.WHITE, pureHue, Shader.TileMode.CLAMP));
            canvas.drawRect(left, top, right, bottom, paint);
            paint.setShader(new LinearGradient(left, top, left, bottom,
                    0x00000000, 0xFF000000, Shader.TileMode.CLAMP));
            canvas.drawRect(left, top, right, bottom, paint);
            paint.setShader(null);

            float markX = left + hsv[1] * (right - left);
            float markY = top + (1f - hsv[2]) * (bottom - top);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(2));
            paint.setColor(Color.BLACK);
            canvas.drawCircle(markX, markY, dp(8), paint);
            paint.setColor(Color.WHITE);
            canvas.drawCircle(markX, markY, dp(6), paint);

            float hueTop = bottom + dp(12), hueBottom = getHeight() - dp(8);
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(left, hueTop, right, hueTop, rainbow,
                    null, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(left, hueTop, right, hueBottom, dp(5), dp(5), paint);
            paint.setShader(null);
            float hueX = left + hsv[0] / 360f * (right - left);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(3));
            paint.setColor(Color.WHITE);
            canvas.drawCircle(hueX, (hueTop + hueBottom) / 2f, dp(8), paint);
            paint.setStyle(Paint.Style.FILL);
        }

        @Override public boolean onTouchEvent(android.view.MotionEvent event) {
            if (getParent() != null) {
                getParent().requestDisallowInterceptTouchEvent(
                        event.getAction() != android.view.MotionEvent.ACTION_UP
                                && event.getAction() != android.view.MotionEvent.ACTION_CANCEL);
            }
            if (event.getAction() != android.view.MotionEvent.ACTION_DOWN
                    && event.getAction() != android.view.MotionEvent.ACTION_MOVE
                    && event.getAction() != android.view.MotionEvent.ACTION_UP) return true;
            float pad = dp(10), left = pad, right = Math.max(left + 1, getWidth() - pad);
            float top = pad, bottom = getHeight() - dp(42);
            if (event.getY() <= bottom + dp(5)) {
                hsv[1] = Math.max(0f, Math.min(1f, (event.getX() - left) / (right - left)));
                hsv[2] = 1f - Math.max(0f, Math.min(1f,
                        (event.getY() - top) / Math.max(1f, bottom - top)));
            } else {
                hsv[0] = Math.max(0f, Math.min(1f,
                        (event.getX() - left) / (right - left))) * 360f;
            }
            invalidate();
            if (changed != null) changed.changed(colour());
            return true;
        }
    }

    /** A tick, drawn rather than typed: the glyph fonts have is never the one. */
    private static final class Check extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        Check(Context context, int colour) {
            super(context);
            paint.setColor(colour);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
        }

        @Override
        protected void onMeasure(int widthSpec, int heightSpec) {
            int size = Math.round(22 * getResources().getDisplayMetrics().density);
            setMeasuredDimension(size, size);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float unit = getWidth() / 22f;
            paint.setStrokeWidth(unit * 2.2f);
            float y = getHeight() / 2f;
            canvas.drawLine(unit * 4, y + unit, unit * 9, y + unit * 5.5f, paint);
            canvas.drawLine(unit * 9, y + unit * 5.5f, unit * 18, y - unit * 5f, paint);
        }
    }

    /** Circle at rest; a rounded square and outline indicate the selected colour. */
    private static final class Dot extends View {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.RectF box = new android.graphics.RectF();
        private final android.graphics.Path outline = new android.graphics.Path();
        private boolean chosen;
        private float selection;
        private android.animation.ValueAnimator animation;

        Dot(Context context, int colour, boolean chosen) {
            super(context);
            this.chosen=chosen; selection=chosen?1f:0f;
            fill.setColor(colour); ring.setColor(colour); ring.setStyle(Paint.Style.STROKE);
            setSelected(chosen); setFocusable(true);
        }
        private final Paint customInk=new Paint(Paint.ANTI_ALIAS_FLAG);
        private float customProgress;
        private android.animation.ValueAnimator colourAnimation;
        void reveal(int colour){
            choose(true,true);ring.setColor(colour);
            if(!Motion.enabled(getContext())){fill.setShader(null);fill.setColor(colour);invalidate();return;}
            if(colourAnimation!=null)colourAnimation.cancel();customInk.setColor(colour);customProgress=0;
            colourAnimation=android.animation.ValueAnimator.ofFloat(0,1);colourAnimation.setDuration(220L);
            colourAnimation.addUpdateListener(a->{customProgress=(Float)a.getAnimatedValue();invalidate();});
            colourAnimation.addListener(new android.animation.AnimatorListenerAdapter(){@Override public void onAnimationEnd(android.animation.Animator a){fill.setShader(null);fill.setColor(colour);customProgress=0;colourAnimation=null;invalidate();}});
            colourAnimation.start();
        }
        void choose(boolean selected, boolean animate) {
            chosen=selected; setSelected(selected);
            if (animation!=null) {animation.cancel();animation=null;}
            if (!animate || !Motion.enabled(getContext())) {selection=chosen?1f:0f;invalidate();return;}
            animation=android.animation.ValueAnimator.ofFloat(selection,chosen?1f:0f);
            animation.setDuration(180L);
            animation.addUpdateListener(a -> {selection=(Float)a.getAnimatedValue();invalidate();});
            animation.start();
        }
        @Override protected void onMeasure(int width, int height) {
            int size=Math.round(26*getResources().getDisplayMetrics().density);
            setMeasuredDimension(resolveSize(size,width),resolveSize(size,height));
        }
        @Override protected void onDraw(Canvas canvas) {
            float unit=getResources().getDisplayMetrics().density;
            float x=getWidth()/2f,y=getHeight()/2f;
            float radius=Math.max(1f,Math.min(x,y)-6*unit);
            // chosen: the circle grows a little, scallops into a cookie and turns one lobe
            Expressive.shape(outline,Expressive.COOKIE9,x,y,radius+3*unit*selection,selection,selection*360f/Expressive.lobes(Expressive.COOKIE9));
            canvas.drawPath(outline,fill);
            if(customProgress>0){customInk.setAlpha(Math.round(255*customProgress));canvas.drawPath(outline,customInk);}
            if (selection>0f) {
                int shade=fill.getColor();
                boolean light=(Color.red(shade)*299+Color.green(shade)*587+Color.blue(shade)*114)/1000>150;
                ring.setStyle(Paint.Style.STROKE);ring.setStrokeCap(Paint.Cap.ROUND);ring.setStrokeWidth(2.4f*unit);
                ring.setColor(light ? 0xFF111111 : 0xFFFFFFFF);ring.setAlpha(Math.round(255*Math.min(1f,selection)));
                canvas.drawLine(x-5*unit,y+0.5f*unit,x-1.5f*unit,y+4*unit,ring);
                canvas.drawLine(x-1.5f*unit,y+4*unit,x+5.5f*unit,y-3.5f*unit,ring);
            }
        }
        @Override public void onInitializeAccessibilityNodeInfo(android.view.accessibility.AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            if (hasOnClickListeners()) {info.setCheckable(true);info.setChecked(chosen);info.setClassName("android.widget.RadioButton");}
        }
        @Override protected void onDetachedFromWindow() {
            if (animation!=null) {animation.cancel();animation=null;}
            if(colourAnimation!=null){colourAnimation.cancel();colourAnimation=null;}
            selection=chosen?1f:0f;super.onDetachedFromWindow();
        }
    }
}
