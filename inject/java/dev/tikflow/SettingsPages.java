package dev.tikflow;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

/**
 * Secondary settings screens (Power Optimization, Energy Telemetry, Video Stats)
 * extracted from {@link SettingsActivity} to keep the main screen focused.
 */
final class SettingsPages {
    private SettingsPages() {}

    private static Runnable pendingRebuild;

    private static void rebuildAfterSwitchAnimation(final SettingsActivity a) {
        if (a.column == null) {
            a.rebuild();
            return;
        }
        if (pendingRebuild != null) a.column.removeCallbacks(pendingRebuild);
        final Runnable task = new Runnable() {
            @Override
            public void run() {
                if (pendingRebuild == this) pendingRebuild = null;
                if (!a.isFinishing()) a.rebuild();
            }
        };
        pendingRebuild = task;
        a.column.postDelayed(task, M3Switch.ANIMATION_DURATION_MS);
    }

    static void power(final SettingsActivity a) {
        a.column.addView(a.section(Local.of("Быстрый режим")));
        LinearLayout quick = a.card();
        quick.addView(powerToggleRow(a, "bolt", Local.of("Максимальное энергосбережение"),
                Local.of("Включает все реальные оптимизации разом: аппаратный декодер, отключение ИИ Pitaya, GPU-апскейла BMF SR, пререндера, P2P, предзагрузки, телеметрии, датчиков, WakeLock и вибрации.\n\nПримерная экономия: ~15–25% заряда."),
                PowerSaver.isMaxPowerSaving(),
                on -> {
                    PowerSaver.applyMaxPowerSaving(on);
                    a.markChanged();
                    rebuildAfterSwitchAnimation(a);
                }, true));
        a.column.addView(a.wrap(quick));

        a.column.addView(a.section(Local.of("Воспроизведение, GPU и CPU")));
        LinearLayout compute = a.card();
        compute.addView(powerToggleRow(a, "play_circle", Local.of("Только аппаратный декодер (HW)"),
                Local.of("Принудительно использует аппаратный видеодекодер (ASIC) вместо программного декодирования FFmpeg на ядрах CPU.\n\nПримерная экономия: ~5–10% заряда."),
                PowerSaver.isForceHwDecode(),
                on -> {
                    PowerSaver.setForceHwDecode(on);
                    rebuildAfterSwitchAnimation(a);
                }, true));
        compute.addView(a.line());
        compute.addView(powerToggleRow(a, "sd", Local.of("Запретить программный кодек ByteVC2"),
                Local.of("Отключает программное декодирование тяжёлого кодека ByteVC2 (VVC) и софт-фолбэк ByteVC1, снижая нагрев и нагрузку на CPU.\n\nПримерная экономия: ~4–9% заряда."),
                PowerSaver.isDisableSwCodec(),
                on -> {
                    PowerSaver.setDisableSwCodec(on);
                    rebuildAfterSwitchAnimation(a);
                }, true));
        compute.addView(a.line());
        compute.addView(powerToggleRow(a, "hd", Local.of("Оптимизация GPU и SurfaceView"),
                Local.of("Включает прямой аппаратный оверлей SurfaceView без лишнего копирования текстур.\n\nПримерная экономия: ~3–6% заряда."),
                PowerSaver.isGpuRenderOpt(),
                on -> {
                    PowerSaver.setGpuRenderOpt(on);
                    rebuildAfterSwitchAnimation(a);
                }, true));
        compute.addView(a.line());
        compute.addView(powerToggleRow(a, "tune", Local.of("Переиспользование кодека и CPU-оптимизация"),
                Local.of("Переиспользует MediaCodec и сессии плеера между свайпами вместо пересоздания, включает ускорение файлового I/O.\n\nПримерная экономия: ~2–5% заряда + плавнее свайпы."),
                PowerSaver.isCpuCodecReuse(),
                on -> {
                    PowerSaver.setCpuCodecReuse(on);
                    rebuildAfterSwitchAnimation(a);
                }, true));
        compute.addView(a.line());
        compute.addView(powerToggleRow(a, "hd", Local.of("Отключить GPU-апскейл видео (BMF SR)"),
                Local.of("Отключает нейросетевой апскейл и цветокоррекцию BMF Hydra, которые гоняют шейдеры на GPU для каждого кадра видео.\n\nПримерная экономия: ~5–10% заряда."),
                PowerSaver.isDisableSr(),
                on -> {
                    PowerSaver.setDisableSr(on);
                    rebuildAfterSwitchAnimation(a);
                }, true));
        compute.addView(a.line());
        compute.addView(powerToggleRow(a, "block", Local.of("Отключить пререндер следующего видео"),
                Local.of("Запрещает плееру поднимать второй фоновый декодер и заранее декодировать кадры следующего ролика.\n\nПримерная экономия: ~3–6% заряда."),
                PowerSaver.isDisablePrerender(),
                on -> {
                    PowerSaver.setDisablePrerender(on);
                    rebuildAfterSwitchAnimation(a);
                }, true));
        compute.addView(a.line());
        compute.addView(powerToggleRow(a, "block", Local.of("Отключить ИИ-движок (Pitaya / ML)"),
                Local.of("Останавливает фоновый запуск локальных ML-моделей Pitaya / ByteNN на CPU и NPU.\n\nПримерная экономия: ~4–8% заряда."),
                PowerSaver.isDisableMl(),
                on -> {
                    PowerSaver.setDisableMl(on);
                    rebuildAfterSwitchAnimation(a);
                }, true));
        a.column.addView(a.wrap(compute));

        a.column.addView(a.section(Local.of("Сеть, P2P и фоновые модули")));
        LinearLayout net = a.card();
        net.addView(powerToggleRow(a, "bolt", Local.of("Ускорение сети (Cronet + DNS-кэш)"),
                Local.of("Включает Cronet и локальный DNS-кэш, отключает нативное логирование запросов — модем быстрее завершает запросы и уходит в сон.\n\nПримерная экономия: ~2–4% заряда."),
                PowerSaver.isNetworkOpt(),
                on -> {
                    PowerSaver.setNetworkOpt(on);
                    rebuildAfterSwitchAnimation(a);
                }, true));
        net.addView(a.line());
        net.addView(powerToggleRow(a, "share", Local.of("Отключить P2P-раздачу (AVMDL)"),
                Local.of("Запрещает TikTok использовать ваш телефон как P2P-узел для фоновой раздачи видеофрагментов другим пользователям.\n\nПримерная экономия: ~3–7% заряда + экономия трафика."),
                PowerSaver.isDisableP2p(),
                on -> {
                    PowerSaver.setDisableP2p(on);
                    rebuildAfterSwitchAnimation(a);
                }, true));
        net.addView(a.line());
        net.addView(powerToggleRow(a, "download", Local.of("Отключить предзагрузку видео и Gecko"),
                Local.of("Отключает фоновое скачивание следующих роликов, субтитров, TTS и ресурсов GeckoX впрок (особенно полезно при чтении комментариев и паузах).\n\nПримерная экономия: ~3–8% заряда."),
                PowerSaver.isDisablePreload(),
                on -> {
                    PowerSaver.setDisablePreload(on);
                    rebuildAfterSwitchAnimation(a);
                }, true));
        net.addView(a.line());
        net.addView(powerToggleRow(a, "sd", Local.of("Экономия трафика и битрейта"),
                Local.of("Включает нативный Data Saver: снижает битрейт видеопотока, уменьшая нагрузку на модем и видеодекодер.\n\nПримерная экономия: ~3–6% заряда."),
                PowerSaver.isDataSaver(),
                on -> {
                    PowerSaver.setDataSaver(on);
                    rebuildAfterSwitchAnimation(a);
                }, true));
        net.addView(a.line());
        net.addView(powerToggleRow(a, "block", Local.of("Отключить телеметрию (APM / Slardar)"),
                Local.of("Отключает фоновый сбор и отправку метрик производительности APM, Slardar, AppLog и логов плеера.\n\nПримерная экономия: ~2–4% заряда."),
                PowerSaver.isDisableTelemetry(),
                on -> {
                    PowerSaver.setDisableTelemetry(on);
                    rebuildAfterSwitchAnimation(a);
                }, true));
        net.addView(a.line());
        net.addView(powerToggleRow(a, "block", Local.of("Скрыть Live-эфиры в ленте"),
                Local.of("Убирает прямые трансляции из ленты до запуска тяжёлого Live-декодера и WebSocket-чата.\n\nПримерная экономия: ~2–5% заряда."),
                Feed.hides(Feed.KEY_LIVE),
                on -> {
                    Feed.setHides(Feed.KEY_LIVE, on);
                    rebuildAfterSwitchAnimation(a);
                }, true));
        a.column.addView(a.wrap(net));

        a.column.addView(a.section(Local.of("Датчики, WakeLock и отклик")));
        LinearLayout hw = a.card();
        hw.addView(powerToggleRow(a, "block", Local.of("Отключить датчики (гироскоп / акселерометр)"),
                Local.of("Блокирует постоянный опрос датчиков движения через SensorManager.registerListener.\n\nПримерная экономия: ~2–4% заряда."),
                PowerSaver.isDisableSensors(),
                on -> {
                    PowerSaver.setDisableSensors(on);
                    rebuildAfterSwitchAnimation(a);
                }, false));
        hw.addView(a.line());
        hw.addView(powerToggleRow(a, "lock", Local.of("Блокировать фоновые WakeLock"),
                Local.of("Не даёт TikTok удерживать процессор в активном состоянии через PowerManager.WakeLock.acquire.\n\nПримерная экономия: ~2–5% заряда в простое."),
                PowerSaver.isDisableWakeLocks(),
                on -> {
                    PowerSaver.setDisableWakeLocks(on);
                    rebuildAfterSwitchAnimation(a);
                }, false));
        hw.addView(a.line());
        hw.addView(powerToggleRow(a, "notifications_off", Local.of("Отключить вибрацию и отклик"),
                Local.of("Глушит вызовы вибромотора Vibrator.vibrate и тактильный отклик интерфейса по всему приложению.\n\nПримерная экономия: ~1–2% заряда."),
                PowerSaver.isDisableHaptics(),
                on -> {
                    PowerSaver.setDisableHaptics(on);
                    rebuildAfterSwitchAnimation(a);
                }, false));
        hw.addView(a.line());
        hw.addView(powerToggleRow(a, "block", Local.of("Отключить лишние анимации и размытие"),
                Local.of("Отключает декоративные Lottie-анимации в ленте (лайк остаётся рабочим) и размытие MotionBlur.\n\nПримерная экономия: ~1–3% заряда."),
                PowerSaver.isDisableAnimations(),
                on -> {
                    PowerSaver.setDisableAnimations(on);
                    rebuildAfterSwitchAnimation(a);
                }, false));
        a.column.addView(a.wrap(hw));
    }

    static void energyStats(final SettingsActivity a) {
        final PowerStats.Snapshot s = PowerStats.snapshot();
        final int padH = a.dp(16);

        LinearLayout heroBody = new LinearLayout(a);
        heroBody.setOrientation(LinearLayout.VERTICAL);
        heroBody.setGravity(Gravity.CENTER_HORIZONTAL);
        heroBody.setPadding(a.dp(22), a.dp(22), a.dp(22), a.dp(22));

        final TextView heroLabel = a.detail("");
        heroLabel.setGravity(Gravity.CENTER);
        heroBody.addView(heroLabel);

        final TextView heroNum = new TextView(a);
        heroNum.setGravity(Gravity.CENTER);
        heroNum.setTextColor(a.skin.text);
        heroNum.setTextSize(TypedValue.COMPLEX_UNIT_SP, 42);
        heroNum.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        heroNum.setPadding(0, a.dp(6), 0, a.dp(12));
        heroBody.addView(heroNum);

        final LinearLayout pillsRow = new LinearLayout(a);
        pillsRow.setOrientation(LinearLayout.HORIZONTAL);
        pillsRow.setGravity(Gravity.CENTER);
        heroBody.addView(pillsRow);

        final TextView chartHint = a.detail("");
        chartHint.setGravity(Gravity.CENTER);
        chartHint.setPadding(0, a.dp(10), 0, 0);

        final Runnable updateHero = () -> {
            pillsRow.removeAllViews();
            double shownMah;
            double shownPct;
            if (a.chartWeekly) {
                if (a.chartSelected >= 0 && a.chartSelected < s.weeklyMah.length) {
                    String dayTitle = (s.weeklyFullLabels != null && a.chartSelected < s.weeklyFullLabels.length)
                            ? s.weeklyFullLabels[a.chartSelected] : "";
                    heroLabel.setText(dayTitle);
                    shownMah = Math.max(0f, s.weeklyMah[a.chartSelected]);
                    shownPct = s.capacityMah > 0.0 ? (shownMah / s.capacityMah) * 100.0 : 0.0;
                    long daySot = (s.weeklySotMs != null && a.chartSelected < s.weeklySotMs.length)
                            ? s.weeklySotMs[a.chartSelected] : 0L;
                    addPowerPills(a, pillsRow, shownPct, SettingsUi.fmtDuration(daySot));
                } else {
                    heroLabel.setText(Local.of("За 7 дней"));
                    double weekMah = 0.0;
                    long weekSot = 0L;
                    for (int i = 0; i < s.weeklyMah.length; i++) weekMah += Math.max(0f, s.weeklyMah[i]);
                    if (s.weeklySotMs != null) {
                        for (int i = 0; i < s.weeklySotMs.length; i++) weekSot += Math.max(0L, s.weeklySotMs[i]);
                    }
                    shownMah = weekMah;
                    shownPct = s.capacityMah > 0.0 ? (shownMah / s.capacityMah) * 100.0 : 0.0;
                    addPowerPills(a, pillsRow, shownPct, SettingsUi.fmtDuration(weekSot));
                }
            } else {
                if (a.chartSelected >= 0 && a.chartSelected < s.hourlyMah.length) {
                    heroLabel.setText(String.format(Locale.US, "%s, %02d:00 – %02d:59",
                            Local.of("Сегодня"), a.chartSelected, a.chartSelected));
                    shownMah = Math.max(0f, s.hourlyMah[a.chartSelected]);
                    shownPct = s.capacityMah > 0.0 ? (shownMah / s.capacityMah) * 100.0 : 0.0;
                    long hourSot = (s.hourlySotMs != null && a.chartSelected < s.hourlySotMs.length)
                            ? s.hourlySotMs[a.chartSelected] : 0L;
                    addPowerPills(a, pillsRow, shownPct, SettingsUi.fmtDuration(hourSot));
                } else {
                    heroLabel.setText(Local.of("Сегодня") + " · " + Local.of("сброс в 00:00"));
                    shownMah = s.mah;
                    if (s.isCharging && s.dischargingFgMs == 0L) {
                        pillsRow.addView(SettingsUi.md3TonalPill(a, a.skin, Local.of("На зарядке"), true));
                    } else {
                        TextView p1 = SettingsUi.md3TonalPill(a, a.skin,
                                "≈ " + SettingsUi.fmtNum(s.equivPct, 1) + "% " + Local.of("батареи"), true);
                        LinearLayout.LayoutParams p1p = new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                        p1p.rightMargin = a.dp(8);
                        pillsRow.addView(p1, p1p);
                        pillsRow.addView(SettingsUi.md3TonalPill(a, a.skin,
                                SettingsUi.fmtNum(s.pctPerHour, 1) + "% / " + Local.of("ч"), false));
                    }
                }
            }
            heroNum.setText(SettingsUi.fmtNum(shownMah, 1) + " " + Local.of("мАч"));
            chartHint.setText(a.chartSelected >= 0
                    ? Local.of("Нажмите снова, чтобы показать итог")
                    : Local.of("Нажмите на столбик для деталей"));
        };
        updateHero.run();

        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardLp.setMargins(padH, a.dp(4), padH, 0);
        a.column.addView(SettingsUi.md3Card(a, a.skin, heroBody, 24), cardLp);

        a.addGap(12);

        LinearLayout chartWrap = new LinearLayout(a);
        chartWrap.setOrientation(LinearLayout.VERTICAL);
        chartWrap.setPadding(a.dp(18), a.dp(16), a.dp(18), a.dp(14));

        LinearLayout segTrack = new LinearLayout(a);
        segTrack.setOrientation(LinearLayout.HORIZONTAL);
        segTrack.setPadding(a.dp(4), a.dp(4), a.dp(4), a.dp(4));
        GradientDrawable trackBg = new GradientDrawable();
        trackBg.setCornerRadius(a.dp(18));
        trackBg.setColor((a.skin.text & 0x00FFFFFF) | 0x10000000);
        segTrack.setBackground(trackBg);

        TextView dayChip = SettingsUi.energyChip(a, a.skin, Local.of("День"), !a.chartWeekly);
        TextView weekChip = SettingsUi.energyChip(a, a.skin, Local.of("Неделя"), a.chartWeekly);
        LinearLayout.LayoutParams segBtnLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        segTrack.addView(dayChip, segBtnLp);
        segTrack.addView(weekChip, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        chartWrap.addView(segTrack, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final PowerChartView chart = new PowerChartView(a, a.skin);
        chart.setData(a.chartWeekly ? s.weeklyMah : s.hourlyMah, s.weeklyLabels, a.chartWeekly, a.chartSelected);
        chart.setOnBarSelected(index -> {
            a.chartSelected = index;
            updateHero.run();
        });
        LinearLayout.LayoutParams chartParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, a.dp(188));
        chartParams.topMargin = a.dp(14);
        chartWrap.addView(chart, chartParams);
        chartWrap.addView(chartHint, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        dayChip.setOnClickListener(v -> {
            if (!a.chartWeekly) return;
            a.chartWeekly = false;
            a.chartSelected = -1;
            a.rebuild();
        });
        weekChip.setOnClickListener(v -> {
            if (a.chartWeekly) return;
            a.chartWeekly = true;
            a.chartSelected = -1;
            a.rebuild();
        });

        LinearLayout.LayoutParams stdLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        stdLp.setMargins(padH, 0, padH, 0);
        a.column.addView(SettingsUi.md3Card(a, a.skin, chartWrap, 24), stdLp);

        a.addGap(12);

        boolean showLiveCharging = s.dischargingFgMs == 0L && s.liveCurrentMa > 0.0;
        String currentTitle = showLiveCharging
                ? Math.round(s.liveCurrentMa) + " " + Local.of("мА")
                : Math.round(s.avgMa) + " " + Local.of("мА");
        String currentSub = showLiveCharging
                ? Local.of("на зарядке")
                : SettingsUi.fmtNum(s.avgWatts, 2) + " " + Local.of("Вт");
        String trafficVal = s.watchedVideos > 0 ? SettingsUi.fmtNum(s.mbPerVideo, 1) + " " + Local.of("МБ") : "—";
        String trafficSub = Local.of("видео: ") + s.watchedVideos;

        LinearLayout metricsRow = new LinearLayout(a);
        metricsRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams m1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        m1.rightMargin = a.dp(4);
        LinearLayout.LayoutParams m2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        m2.leftMargin = a.dp(4);
        m2.rightMargin = a.dp(4);
        LinearLayout.LayoutParams m3 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        m3.leftMargin = a.dp(4);
        metricsRow.addView(md3MetricCard(a, "schedule", Local.of("Экран"), SettingsUi.fmtDuration(s.fgMs), Local.of("сегодня")), m1);
        metricsRow.addView(md3MetricCard(a, "bolt", Local.of("Ток"), currentTitle, currentSub), m2);
        metricsRow.addView(md3MetricCard(a, "download", Local.of("Трафик"), trafficVal, trafficSub), m3);
        a.column.addView(metricsRow, stdLp);

        a.addGap(12);

        LinearLayout btnRow = new LinearLayout(a);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView resetBtn = SettingsUi.md3ActionPill(a, a.skin, Local.of("Сбросить"), false);
        resetBtn.setOnClickListener(v -> {
            PowerStats.resetSession();
            a.chartSelected = -1;
            Toast.makeText(a, Local.of("Замер сброшен"), Toast.LENGTH_SHORT).show();
            a.rebuild();
        });
        TextView jsonBtn = SettingsUi.md3ActionPill(a, a.skin, Local.of("JSON-отчёт"), true);
        jsonBtn.setOnClickListener(v -> {
            try {
                ((ClipboardManager) a.getSystemService(Context.CLIPBOARD_SERVICE))
                        .setPrimaryClip(ClipData.newPlainText("TikFlow Power Report", PowerStats.toJson(s)));
                Toast.makeText(a, Text.COPIED, Toast.LENGTH_SHORT).show();
            } catch (Throwable ignored) {}
        });
        LinearLayout.LayoutParams b1p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        b1p.rightMargin = a.dp(5);
        LinearLayout.LayoutParams b2p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        b2p.leftMargin = a.dp(5);
        btnRow.addView(resetBtn, b1p);
        btnRow.addView(jsonBtn, b2p);
        a.column.addView(btnRow, stdLp);

        a.addGap(12);

        LinearLayout optBody = new LinearLayout(a);
        optBody.setOrientation(LinearLayout.VERTICAL);
        optBody.addView(a.actionRow("tune", Local.of("Настройки оптимизации"), null, () -> {
            a.powerFromEnergy = true;
            a.powerFromSettings = false;
            a.settingsGroup = SettingsActivity.POWER_PAGE;
            a.page.scrollTo(0, 0);
            a.rebuild();
        }));
        a.column.addView(SettingsUi.md3Card(a, a.skin, optBody, 20), stdLp);
    }

    static void stats(final SettingsActivity a) {
        final Bundle s = a.stats;
        if (s == null) return;
        long views = s.getLong("play"), likes = s.getLong("digg"), comments = s.getLong("comment"),
                shares = s.getLong("share"), saves = s.getLong("collect"), downloads = s.getLong("download"),
                reposts = s.getLong("repost");
        long created = s.getLong("created");
        long now = System.currentTimeMillis() / 1000L;
        float hours = created > 0 ? Math.max(1f / 60f, (now - created) / 3600f) : 0f;

        if (a.topBar != null) {
            ImageView send = new ImageView(a);
            send.setImageDrawable(SettingsGlyph.make("share", a.skin.text));
            send.setPadding(a.dp(12), a.dp(12), a.dp(12), a.dp(12));
            send.setContentDescription(Local.of("Поделиться статистикой"));
            send.setOnClickListener(v -> shareStats(a));
            Motion.press(send);
            a.topBar.addView(send, new LinearLayout.LayoutParams(a.dp(48), a.dp(48)));
        }

        LinearLayout head = a.card();
        LinearLayout who = a.row();
        who.addView(a.icon("account_circle"));
        LinearLayout words = new LinearLayout(a);
        words.setOrientation(LinearLayout.VERTICAL);
        words.addView(a.label(s.getString("author", "")));
        String when = "";
        if (created > 0) {
            long age = now - created;
            when = age < 3600 ? (age / 60) + " " + Local.of("мин") : age < 86400 ? (age / 3600) + " " + Local.of("ч")
                    : (age / 86400) + " " + Local.of("дн");
            when = "  ·  " + when + " " + Local.of("назад");
        }
        words.addView(a.detail("@" + s.getString("handle", "") + when));
        who.addView(words, a.grow());
        head.addView(who);
        String desc = s.getString("desc", "");
        if (desc.length() > 0) {
            TextView text = a.detail(desc);
            text.setMaxLines(3);
            text.setEllipsize(TextUtils.TruncateAt.END);
            text.setPadding(a.dp(20), 0, a.dp(20), a.dp(12));
            head.addView(text);
        }
        a.column.addView(a.wrap(head));

        LinearLayout grid = a.card();
        String engagement = SettingsUi.share(likes + comments + shares + saves, views);
        grid.addView(pair(a, tile(a, "play_circle", Local.of("Просмотры"), views,
                hours > 0 ? SettingsUi.compact(Math.round(views / hours)) + " " + Local.of("в час") : null),
                tile(a, "bolt", Local.of("Вовлечённость"), engagement, engagement, null)));
        grid.addView(pair(a, tile(a, "favorite_border", Local.of("Лайки"), likes, SettingsUi.share(likes, views)),
                tile(a, "chat", Local.of("Комментарии"), comments, SettingsUi.share(comments, views))));
        grid.addView(pair(a, tile(a, "share", Local.of("Поделились"), shares, SettingsUi.share(shares, views)),
                tile(a, "bookmark", Local.of("Сохранили"), saves, SettingsUi.share(saves, views))));
        if (reposts > 0 || downloads > 0) grid.addView(pair(a, tile(a, "repeat", Local.of("Репосты"), reposts, null),
                downloads > 0 ? tile(a, "download", Local.of("Скачали"), downloads, null) : null));
        a.column.addView(a.wrap(grid));

        a.column.addView(a.section(Local.of("Подробно")));
        LinearLayout more = a.card();
        if (created > 0) more.addView(statRow(a, "schedule", Local.of("Опубликовано"), DateFormat.getDateTimeInstance(
                DateFormat.MEDIUM, DateFormat.SHORT).format(new Date(created * 1000L))));
        String region = s.getString("region", "");
        if (region.length() > 0) {
            String name = new Locale("", region.toUpperCase(Locale.ROOT)).getDisplayCountry();
            more.addView(statRow(a, "public", Local.of("Регион"), name.length() > 0 ? name : region));
        }
        long duration = s.getLong("duration");
        StringBuilder file = new StringBuilder();
        if (s.getInt("images") > 0) file.append(s.getInt("images")).append(' ').append(Local.of("фото"));
        else if (duration > 0) file.append(String.format(Locale.ROOT, "%d:%02d", duration / 60000, (duration / 1000) % 60));
        if (s.getLong("width") > 0) file.append(file.length() > 0 ? " · " : "").append(s.getLong("width")).append('×').append(s.getLong("height"));
        if (s.getLong("bitrate") > 0) file.append(" · ").append(String.format(Locale.ROOT, "%.1f", s.getLong("bitrate") / 1_000_000.0).replace('.', ','))
                .append(' ').append(Local.of("Мбит/с"));
        if (file.length() > 0) more.addView(statRow(a, "hd", Local.of("Файл"), file.toString()));
        if (s.getString("music", "").length() > 0) more.addView(statRow(a, "music_note", Local.of("Звук"),
                s.getString("music", "") + (s.getString("music_author", "").length() > 0 ? " · " + s.getString("music_author", "") : "")));
        ArrayList<String> tags = s.getStringArrayList("tags");
        if (tags != null && !tags.isEmpty()) {
            StringBuilder all = new StringBuilder();
            for (String tag : tags) all.append(all.length() > 0 ? " " : "").append('#').append(tag);
            more.addView(statRow(a, "text_fields", Local.of("Хэштеги"), all.toString()));
        }
        if (s.getBoolean("ad")) more.addView(statRow(a, "info", Local.of("Реклама"), Local.of("да")));
        if (s.getBoolean("ai")) more.addView(statRow(a, "info", Local.of("Сделано с ИИ"), Local.of("да")));
        more.addView(statRow(a, "link", Local.of("Ссылка"), postLink(s)));
        more.addView(statRow(a, "fingerprint", "ID", s.getString("aid", "")));
        a.column.addView(a.wrap(more));
        if (a.topBar == null) a.column.addView(a.wrap(a.actionRow("share", Local.of("Поделиться статистикой"), null, () -> shareStats(a))));
    }

    private static void addPowerPills(SettingsActivity a, LinearLayout pillsRow, double shownPct, String sotText) {
        TextView p1 = SettingsUi.md3TonalPill(a, a.skin,
                "≈ " + SettingsUi.fmtNum(shownPct, 1) + "% " + Local.of("батареи"), true);
        LinearLayout.LayoutParams p1p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p1p.rightMargin = a.dp(8);
        pillsRow.addView(p1, p1p);
        pillsRow.addView(SettingsUi.md3TonalPill(a, a.skin, Local.of("Экран") + ": " + sotText, false));
    }

    private static View md3MetricCard(SettingsActivity a, String picture, String heading, String bigValue, String subValue) {
        LinearLayout body = new LinearLayout(a);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setGravity(Gravity.CENTER_HORIZONTAL);
        body.setPadding(a.dp(12), a.dp(16), a.dp(12), a.dp(16));

        LinearLayout head = new LinearLayout(a);
        head.setGravity(Gravity.CENTER);
        ImageView glyph = new ImageView(a);
        glyph.setImageDrawable(SettingsGlyph.make(picture, Accent.colour()));
        head.addView(glyph, new LinearLayout.LayoutParams(a.dp(15), a.dp(15)));
        TextView h = a.detail(heading);
        h.setPadding(a.dp(5), 0, 0, 0);
        head.addView(h);
        body.addView(head);

        TextView value = new TextView(a);
        value.setText(bigValue);
        value.setGravity(Gravity.CENTER);
        value.setTextColor(a.skin.text);
        value.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        value.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        value.setPadding(0, a.dp(8), 0, a.dp(3));
        body.addView(value);

        if (subValue != null && !subValue.isEmpty()) {
            TextView sub = a.detail(subValue);
            sub.setGravity(Gravity.CENTER);
            body.addView(sub);
        }
        return SettingsUi.md3Card(a, a.skin, body, 20);
    }

    private static View powerToggleRow(final SettingsActivity a, String picture, final String title,
                                       final String infoText, boolean on,
                                       final SettingsActivity.Setting setting, boolean requiresRestart) {
        View row = a.toggleRow(picture, title, on, setting, requiresRestart);
        if (row instanceof LinearLayout && infoText != null && !infoText.isEmpty()) {
            LinearLayout ll = (LinearLayout) row;
            ImageView button = new ImageView(a);
            button.setImageDrawable(SettingsGlyph.make("info", a.skin.muted()));
            button.setPadding(a.dp(8), a.dp(8), a.dp(8), a.dp(8));
            GradientDrawable round = new GradientDrawable();
            round.setShape(GradientDrawable.OVAL);
            round.setColor(0xFFFFFFFF);
            button.setBackground(new android.graphics.drawable.RippleDrawable(
                    android.content.res.ColorStateList.valueOf((Accent.colour() & 0xFFFFFF) | 0x33000000), null, round));
            button.setContentDescription(title);
            button.setOnClickListener(v -> Panel.with(a, a.skin, title)
                    .text(infoText)
                    .primary(Local.of("Понятно"), null)
                    .show());
            LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(a.dp(40), a.dp(40));
            place.rightMargin = a.dp(4);
            ll.addView(button, Math.max(0, ll.getChildCount() - 1), place);
        }
        return row;
    }

    private static View statRow(final SettingsActivity a, String picture, final String title, String value) {
        final String copied = value;
        return a.actionRow(picture, title, value, () -> {
            try {
                ((ClipboardManager) a.getSystemService(Context.CLIPBOARD_SERVICE))
                        .setPrimaryClip(ClipData.newPlainText(title, copied));
                Toast.makeText(a, Text.COPIED, Toast.LENGTH_SHORT).show();
            } catch (Throwable ignored) {}
        });
    }

    private static View tile(final SettingsActivity a, String picture, final String name, long value, String under) {
        return tile(a, picture, name, SettingsUi.compact(value), SettingsUi.whole(value), under);
    }

    private static View tile(final SettingsActivity a, String picture, final String name,
                             String displayValue, final String copyValue, String under) {
        LinearLayout tile = new LinearLayout(a);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setPadding(a.dp(16), a.dp(12), a.dp(12), a.dp(12));
        LinearLayout head = new LinearLayout(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        ImageView glyph = new ImageView(a);
        glyph.setImageDrawable(SettingsGlyph.make(picture, a.accentInk()));
        head.addView(glyph, new LinearLayout.LayoutParams(a.dp(18), a.dp(18)));
        TextView label = a.detail(name);
        label.setPadding(a.dp(6), 0, 0, 0);
        head.addView(label);
        tile.addView(head);
        TextView number = new TextView(a);
        number.setText(displayValue);
        number.setTextColor(a.skin.text);
        M3Type.titleLarge(number);
        number.setPadding(0, a.dp(4), 0, 0);
        tile.addView(number);
        if (under != null && under.length() > 0) tile.addView(a.detail(under));
        tile.setOnClickListener(v -> {
            try {
                ((ClipboardManager) a.getSystemService(Context.CLIPBOARD_SERVICE))
                        .setPrimaryClip(ClipData.newPlainText(name, copyValue));
                Toast.makeText(a, Text.COPIED, Toast.LENGTH_SHORT).show();
            } catch (Throwable ignored) {}
        });
        Motion.press(tile);
        return tile;
    }

    private static LinearLayout pair(Context context, View left, View right) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (right != null) row.addView(right, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        else row.addView(new View(context), new LinearLayout.LayoutParams(0, 1, 1f));
        return row;
    }

    private static String postLink(Bundle s) {
        String handle = s.getString("handle", "");
        return "https://www.tiktok.com/@" + (handle.length() > 0 ? handle : "_")
                + (s.getInt("images") > 0 ? "/photo/" : "/video/") + s.getString("aid", "");
    }

    private static String statsText(Bundle s) {
        long views = s.getLong("play");
        StringBuilder out = new StringBuilder();
        out.append("📊 ").append(Local.of("Статистика видео")).append(" @").append(s.getString("handle", "")).append('\n');
        out.append("👁 ").append(Local.of("Просмотры")).append(": ").append(SettingsUi.whole(views)).append('\n');
        out.append("❤️ ").append(Local.of("Лайки")).append(": ").append(SettingsUi.whole(s.getLong("digg")))
                .append(" (").append(SettingsUi.share(s.getLong("digg"), views)).append(")\n");
        out.append("💬 ").append(Local.of("Комментарии")).append(": ").append(SettingsUi.whole(s.getLong("comment"))).append('\n');
        out.append("↗️ ").append(Local.of("Поделились")).append(": ").append(SettingsUi.whole(s.getLong("share"))).append('\n');
        out.append("🔖 ").append(Local.of("Сохранили")).append(": ").append(SettingsUi.whole(s.getLong("collect"))).append('\n');
        long engaged = s.getLong("digg") + s.getLong("comment") + s.getLong("share") + s.getLong("collect");
        out.append("⚡ ").append(Local.of("Вовлечённость")).append(": ").append(SettingsUi.share(engaged, views)).append('\n');
        if (s.getLong("created") > 0) out.append("🕒 ").append(DateFormat.getDateTimeInstance(DateFormat.LONG,
                DateFormat.SHORT).format(new Date(s.getLong("created") * 1000L))).append('\n');
        out.append("🔗 ").append(postLink(s)).append("\n\n").append(Version.BRAND);
        return out.toString();
    }

    private static void shareStats(SettingsActivity a) {
        if (a.stats == null) return;
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_TEXT, statsText(a.stats));
        a.startActivity(Intent.createChooser(send, Local.of("Поделиться статистикой")));
    }
}
