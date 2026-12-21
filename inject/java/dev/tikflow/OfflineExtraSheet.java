package dev.tikflow;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Locale;

/**
 * Integrates offline watch progress, comment DB stats, comment download toggle,
 * and an MD3 Expressive count slider directly into TikTok's "Видео офлайн" bottom sheet,
 * keeping the sheet height balanced so the close button stays visible.
 */
public final class OfflineExtraSheet {

    private static final int TAG_ATTACHED = TagIds.OFFLINE_ATTACHED;
    private static final int TAG_ROW = TagIds.OFFLINE_ROW;

    private OfflineExtraSheet() {}

    public static void attach(final Object assem, final View root) {
        if (root == null || root.getTag(TAG_ATTACHED) != null) return;
        root.setTag(TAG_ATTACHED, Boolean.TRUE);
        try {
            root.getViewTreeObserver().addOnGlobalLayoutListener(
                    new ViewTreeObserver.OnGlobalLayoutListener() {
                        @Override
                        public void onGlobalLayout() {
                            ensureInlineSection(assem, root);
                        }
                    });
            root.post(() -> ensureInlineSection(assem, root));
        } catch (Throwable error) {
            Diary.note("offline extra attach: " + error);
        }
    }

    private static void ensureInlineSection(Object assem, View root) {
        try {
            LinearLayout container = findContainer(assem, root);
            if (container == null) return;
            if (container.findViewWithTag(TAG_ROW) != null) return;

            Context context = container.getContext();
            Skin skin = Skin.of(container);
            boolean dark = skin.dark();

            LinearLayout wrapper = new LinearLayout(context);
            wrapper.setOrientation(LinearLayout.VERTICAL);
            wrapper.setTag(TAG_ROW);
            wrapper.setPadding(0, dp(context, 2), 0, dp(context, 10));

            // Section header
            TextView secHead = new TextView(context);
            secHead.setText(Local.of("Дополнительно"));
            secHead.setTextColor(skin.muted());
            secHead.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            secHead.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            LinearLayout.LayoutParams secLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            secLp.setMargins(dp(context, 20), dp(context, 4), dp(context, 20), dp(context, 6));
            wrapper.addView(secHead, secLp);

            // Card 1: Прогресс просмотра (MD3 Expressive)
            final OfflineComments.VideoProgress[] progressHolder = { OfflineComments.videoProgress() };
            LinearLayout progressCard = makeCard(context, dark);

            LinearLayout progressHeader = new LinearLayout(context);
            progressHeader.setOrientation(LinearLayout.HORIZONTAL);
            progressHeader.setGravity(Gravity.CENTER_VERTICAL);

            TextView progressTitle = label(context, skin, Local.of("Прогресс просмотра"), 14, true);
            progressHeader.addView(progressTitle, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            final TextView countBadge = new TextView(context);
            countBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            countBadge.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            countBadge.setTextColor(skin.text);
            countBadge.setPadding(dp(context, 10), dp(context, 3), dp(context, 10), dp(context, 3));
            GradientDrawable badgeBg = new GradientDrawable();
            badgeBg.setColor(dark ? 0xFF262629 : 0xFFE6E6EA);
            badgeBg.setCornerRadius(dp(context, 999));
            countBadge.setBackground(badgeBg);
            progressHeader.addView(countBadge);
            progressCard.addView(progressHeader);

            final View progressBar = new View(context) {
                final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
                @Override
                protected void onDraw(Canvas canvas) {
                    float w = getWidth(), h = getHeight();
                    if (w <= 0f || h <= 0f) return;
                    float d = getResources().getDisplayMetrics().density;
                    float r = h * 0.5f;
                    float gap = 4f * d;
                    int accent = Accent.colour();
                    int trackColor = dark ? 0xFF2B2B30 : 0xFFE2E2E8;

                    OfflineComments.VideoProgress p = progressHolder[0];
                    float ratio = p.total > 0 ? Math.max(0f, Math.min(1f, (float) p.watched / p.total)) : 0f;

                    if (ratio <= 0.005f) {
                        paint.setColor(trackColor);
                        canvas.drawRoundRect(0f, 0f, w, h, r, r, paint);
                    } else if (ratio >= 0.995f) {
                        paint.setColor(accent);
                        canvas.drawRoundRect(0f, 0f, w, h, r, r, paint);
                    } else {
                        float activeW = Math.max(h, Math.min(w - h - gap, w * ratio));
                        paint.setColor(accent);
                        canvas.drawRoundRect(0f, 0f, activeW, h, r, r, paint);

                        float inactiveStart = activeW + gap;
                        if (w - inactiveStart > 4f * d) {
                            paint.setColor(trackColor);
                            canvas.drawRoundRect(inactiveStart, 0f, w, h, r, r, paint);
                            // MD3 Expressive end stop indicator dot
                            paint.setColor(accent);
                            canvas.drawCircle(w - r, h * 0.5f, 2f * d, paint);
                        }
                    }
                }
            };
            LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 12));
            barParams.topMargin = dp(context, 10);
            barParams.bottomMargin = dp(context, 8);
            progressCard.addView(progressBar, barParams);

            LinearLayout progressFoot = new LinearLayout(context);
            progressFoot.setOrientation(LinearLayout.HORIZONTAL);
            progressFoot.setGravity(Gravity.CENTER_VERTICAL);
            final TextView watchedLabel = label(context, skin, "", 12.5f, false);
            watchedLabel.setTextColor(skin.muted());
            progressFoot.addView(watchedLabel, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            final TextView leftLabel = label(context, skin, "", 12.5f, false);
            leftLabel.setTextColor(skin.muted());
            progressFoot.addView(leftLabel);
            progressCard.addView(progressFoot);

            LinearLayout.LayoutParams pCardLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            pCardLp.setMargins(dp(context, 16), 0, dp(context, 16), dp(context, 8));
            wrapper.addView(progressCard, pCardLp);

            // Card 2: Комментарии офлайн
            LinearLayout commentsCard = makeCard(context, dark);

            // Row 1: Toggle
            LinearLayout toggleRow = new LinearLayout(context);
            toggleRow.setOrientation(LinearLayout.HORIZONTAL);
            toggleRow.setGravity(Gravity.CENTER_VERTICAL);

            TextView toggleLabel = label(context, skin, Local.of("Скачивать комментарии"), 14.5f, true);
            toggleRow.addView(toggleLabel, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            final M3Switch toggle = new M3Switch(context);
            toggle.colours(Accent.colour(), skin.muted(), skin.card);
            toggle.setChecked(OfflineComments.isEnabled());
            toggleRow.addView(toggle);
            commentsCard.addView(toggleRow);

            commentsCard.addView(cardDivider(context, dark));

            // Row 2: MD3 Expressive Slider + Reset
            LinearLayout sliderHeader = new LinearLayout(context);
            sliderHeader.setOrientation(LinearLayout.HORIZONTAL);
            sliderHeader.setGravity(Gravity.CENTER_VERTICAL);

            final TextView countLabel = label(context, skin, formatCount(OfflineComments.commentCount()), 14, true);
            sliderHeader.addView(countLabel, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView resetBtn = pillButton(context, skin, Local.of("Сброс"), true);
            sliderHeader.addView(resetBtn);
            commentsCard.addView(sliderHeader);

            final Md3Slider slider = new Md3Slider(context, dark);
            slider.setValue(OfflineComments.commentCount());
            LinearLayout.LayoutParams seekParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 34));
            seekParams.topMargin = dp(context, 6);
            commentsCard.addView(slider, seekParams);

            commentsCard.addView(cardDivider(context, dark));

            // Row 3: Comment DB stats + buttons
            TextView dbTitle = label(context, skin, Local.of("База комментариев"), 14, true);
            commentsCard.addView(dbTitle);

            final TextView dbStatsLabel = label(context, skin, "", 12.5f, false);
            dbStatsLabel.setTextColor(skin.muted());
            LinearLayout.LayoutParams dbStatsParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dbStatsParams.topMargin = dp(context, 3);
            commentsCard.addView(dbStatsLabel, dbStatsParams);

            LinearLayout dbActions = new LinearLayout(context);
            dbActions.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams dbActionsParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dbActionsParams.topMargin = dp(context, 10);

            TextView backfillBtn = pillButton(context, skin, Local.of("Докачать"), false);
            Motion.touch(backfillBtn);
            LinearLayout.LayoutParams b1p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            b1p.rightMargin = dp(context, 8);
            dbActions.addView(backfillBtn, b1p);

            TextView clearBtn = pillButton(context, skin, Local.of("Очистить БД"), false);
            Motion.touch(clearBtn);
            dbActions.addView(clearBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            commentsCard.addView(dbActions, dbActionsParams);

            LinearLayout.LayoutParams cCardLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cCardLp.setMargins(dp(context, 16), 0, dp(context, 16), 0);
            wrapper.addView(commentsCard, cCardLp);

            final Runnable refreshStats = () -> {
                OfflineComments.VideoProgress vp = OfflineComments.videoProgress();
                progressHolder[0] = vp;
                countBadge.setText(vp.total > 0 ? (vp.watched + " / " + vp.total) : "0 / 0");
                if (vp.total > 0) {
                    watchedLabel.setText(Local.of("Просмотрено: ") + vp.watched);
                    leftLabel.setText(Local.of("Осталось: ") + vp.unwatched);
                } else {
                    watchedLabel.setText(Local.of("Офлайн-видео ещё не загружены"));
                    leftLabel.setText("");
                }
                progressBar.invalidate();
                OfflineComments.DbStats ds = OfflineComments.dbStats();
                dbStatsLabel.setText(formatDbStats(ds));
            };
            refreshStats.run();

            toggle.setOnChanged(checked -> {
                OfflineComments.setEnabled(checked);
                if (checked) {
                    int queued = OfflineComments.backfillCachedVideos();
                    if (queued > 0) {
                        Toast.makeText(context,
                                Local.of("Начата загрузка комментариев: ") + queued,
                                Toast.LENGTH_SHORT).show();
                    }
                }
                refreshStats.run();
            });

            slider.setOnChangeListener((value, committed) -> {
                countLabel.setText(formatCount(value));
                if (committed) {
                    OfflineComments.setCommentCount(value);
                }
            });

            resetBtn.setOnClickListener(v -> {
                OfflineComments.resetCommentCount();
                slider.setValue(OfflineComments.OPTIMAL_COUNT);
                countLabel.setText(formatCount(OfflineComments.OPTIMAL_COUNT));
                Toast.makeText(context,
                        Local.of("Сброшено к оптимальному: ") + OfflineComments.OPTIMAL_COUNT,
                        Toast.LENGTH_SHORT).show();
            });

            backfillBtn.setOnClickListener(v -> {
                if (!OfflineComments.isEnabled()) {
                    OfflineComments.setEnabled(true);
                    toggle.setChecked(true);
                }
                int queued = OfflineComments.backfillCachedVideos();
                Toast.makeText(context,
                        queued > 0
                                ? Local.of("В очереди на загрузку: ") + queued
                                : Local.of("Все кэшированные видео уже с комментариями"),
                        Toast.LENGTH_SHORT).show();
                refreshStats.run();
            });

            clearBtn.setOnClickListener(v -> {
                OfflineComments.clearDb();
                Toast.makeText(context, Local.of("База комментариев очищена"), Toast.LENGTH_SHORT).show();
                refreshStats.run();
            });

            container.addView(wrapper, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            container.post(() -> adjustSheetPeekHeight(container));
        } catch (Throwable error) {
            Diary.note("offline extra ensureInlineSection: " + error);
        }
    }

    private static void adjustSheetPeekHeight(View view) {
        try {
            Context ctx = view.getContext();
            int screenH = view.getResources().getDisplayMetrics().heightPixels;
            int statusBarH = dp(ctx, 28);
            try {
                int resId = view.getResources().getIdentifier("status_bar_height", "dimen", "android");
                if (resId > 0) statusBarH = view.getResources().getDimensionPixelSize(resId);
            } catch (Throwable ignored) {}
            int topOffset = statusBarH + dp(ctx, 56);
            int maxSheetH = Math.max(dp(ctx, 420), screenH - topOffset);

            ViewParent p = view.getParent();
            int hops = 0;
            while (p instanceof View && hops < 10) {
                View v = (View) p;
                ViewGroup.LayoutParams lp = v.getLayoutParams();
                if (lp != null) {
                    try {
                        Method getBehavior = lp.getClass().getMethod("getBehavior");
                        Object behavior = getBehavior.invoke(lp);
                        if (behavior != null) {
                            try {
                                behavior.getClass().getMethod("setFitToContents", boolean.class)
                                        .invoke(behavior, false);
                            } catch (Throwable ignored) {}
                            try {
                                behavior.getClass().getMethod("setExpandedOffset", int.class)
                                        .invoke(behavior, topOffset);
                            } catch (Throwable ignored) {}
                            try {
                                behavior.getClass().getMethod("setPeekHeight", int.class)
                                        .invoke(behavior, maxSheetH);
                            } catch (Throwable ignored) {}
                            if (lp instanceof ViewGroup.MarginLayoutParams) {
                                ((ViewGroup.MarginLayoutParams) lp).topMargin = topOffset;
                                v.setLayoutParams(lp);
                            }
                            v.requestLayout();
                            break;
                        }
                    } catch (Throwable ignored) {}
                }
                p = v.getParent();
                hops++;
            }
        } catch (Throwable ignored) {}
    }

    /** Custom MD3 Expressive slider with thick segmented tracks, crisp gaps, and pill handle. */
    private static final class Md3Slider extends View {

        interface OnChangeListener {
            void onChange(int value, boolean committed);
        }

        private static final int MIN = OfflineComments.MIN_COUNT;
        private static final int MAX = OfflineComments.MAX_SLIDER_COUNT;
        private static final int STEP = 5;

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final boolean dark;
        private int value = OfflineComments.OPTIMAL_COUNT;
        private OnChangeListener listener;

        Md3Slider(Context context, boolean dark) {
            super(context);
            this.dark = dark;
        }

        void setValue(int v) {
            int snapped = snap(v);
            if (value != snapped) {
                value = snapped;
                invalidate();
            }
        }

        void setOnChangeListener(OnChangeListener l) {
            this.listener = l;
        }

        private static int snap(int v) {
            int clamped = Math.max(MIN, Math.min(MAX, v));
            int steps = Math.round((float) (clamped - MIN) / STEP);
            return Math.max(MIN, Math.min(MAX, MIN + steps * STEP));
        }

        private void updateFromX(float x, boolean committed) {
            float d = getResources().getDisplayMetrics().density;
            float pad = 8f * d;
            float usable = Math.max(1f, getWidth() - pad * 2f);
            float frac = Math.max(0f, Math.min(1f, (x - pad) / usable));
            int next = snap(Math.round(MIN + frac * (MAX - MIN)));
            if (next != value || committed) {
                value = next;
                invalidate();
                if (listener != null) listener.onChange(value, committed);
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                ViewParent p = getParent();
                if (p != null) p.requestDisallowInterceptTouchEvent(true);
                updateFromX(event.getX(), false);
                return true;
            }
            if (action == MotionEvent.ACTION_MOVE) {
                updateFromX(event.getX(), false);
                return true;
            }
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                ViewParent p = getParent();
                if (p != null) p.requestDisallowInterceptTouchEvent(false);
                updateFromX(event.getX(), true);
                return true;
            }
            return super.onTouchEvent(event);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            if (w <= 0f || h <= 0f) return;

            float d = getResources().getDisplayMetrics().density;
            float cy = h * 0.5f;
            float trackH = 14f * d;
            float trackR = trackH * 0.5f;
            float handleW = 4f * d;
            float handleH = 26f * d;
            float gap = 5f * d;
            float pad = 4f * d;

            float usable = Math.max(1f, w - pad * 2f);
            float frac = (float) (value - MIN) / (MAX - MIN);
            float thumbX = pad + frac * usable;

            int accent = Accent.colour();
            int inactiveColor = dark ? 0xFF2B2B30 : 0xFFE2E2E8;

            // Active track (left of handle)
            float activeEnd = thumbX - handleW * 0.5f - gap;
            if (activeEnd > pad + 2f * d) {
                paint.setColor(accent);
                canvas.drawRoundRect(pad, cy - trackH * 0.5f, activeEnd, cy + trackH * 0.5f,
                        trackR, trackR, paint);
            }

            // Inactive track (right of handle)
            float inactiveStart = thumbX + handleW * 0.5f + gap;
            float trackEnd = w - pad;
            if (trackEnd - inactiveStart > 4f * d) {
                paint.setColor(inactiveColor);
                canvas.drawRoundRect(inactiveStart, cy - trackH * 0.5f, trackEnd, cy + trackH * 0.5f,
                        trackR, trackR, paint);
                // End stop dot
                paint.setColor(accent);
                canvas.drawCircle(trackEnd - trackR, cy, 2f * d, paint);
            }

            // MD3 vertical pill handle
            paint.setColor(accent);
            canvas.drawRoundRect(
                    thumbX - handleW * 0.5f, cy - handleH * 0.5f,
                    thumbX + handleW * 0.5f, cy + handleH * 0.5f,
                    handleW * 0.5f, handleW * 0.5f, paint
            );
        }
    }

    private static LinearLayout makeCard(Context context, boolean dark) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(context, 12), dp(context, 12), dp(context, 12), dp(context, 12));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(dark ? 0xFF18181A : 0xFFF2F2F5);
        bg.setCornerRadius(dp(context, 18));
        bg.setStroke(Math.max(1, dp(context, 1)), dark ? 0x14FFFFFF : 0x10000000);
        card.setBackground(bg);
        return card;
    }

    private static View cardDivider(Context context, boolean dark) {
        View line = new View(context);
        line.setBackgroundColor(dark ? 0x14FFFFFF : 0x10000000);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(context, 1)));
        lp.topMargin = dp(context, 8);
        lp.bottomMargin = dp(context, 8);
        LinearLayout box = new LinearLayout(context);
        box.addView(line, lp);
        return box;
    }

    private static LinearLayout findContainer(Object assem, View root) {
        if (assem != null) {
            try {
                Field f = assem.getClass().getField("LLJJJJ");
                Object val = f.get(assem);
                if (val instanceof LinearLayout && ((LinearLayout) val).getOrientation() == LinearLayout.VERTICAL) {
                    return (LinearLayout) val;
                }
            } catch (Throwable ignored) {}
        }
        return findSheetColumn(root, 0);
    }

    private static LinearLayout findSheetColumn(View view, int depth) {
        if (view == null || depth > 10) return null;
        if (view instanceof LinearLayout) {
            LinearLayout ll = (LinearLayout) view;
            if (ll.getOrientation() == LinearLayout.VERTICAL && ll.getChildCount() >= 2 && containsOfflineLabel(ll, 0)) {
                return ll;
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                LinearLayout found = findSheetColumn(group.getChildAt(i), depth + 1);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static boolean containsOfflineLabel(View view, int depth) {
        if (view == null || depth > 4) return false;
        if (view instanceof TextView) {
            CharSequence cs = ((TextView) view).getText();
            if (cs != null) {
                String low = cs.toString().toLowerCase(Locale.ROOT);
                if (low.contains("скачиван") || low.contains("wi-fi") || low.contains("downloads")) {
                    return true;
                }
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (containsOfflineLabel(group.getChildAt(i), depth + 1)) return true;
            }
        }
        return false;
    }

    private static String formatCount(int n) {
        return Local.of("Комментариев на видео: ") + n;
    }

    private static String formatDbStats(OfflineComments.DbStats ds) {
        String base = Local.of("Размер БД: ") + formatBytes(ds.bytes)
                + "  ·  " + ds.videos + Local.of(" видео");
        if (ds.queued > 0) base += Local.of("  ·  В очереди: ") + ds.queued;
        return base;
    }

    private static String formatBytes(long bytes) {
        if (bytes < 1024L) return bytes + " Б";
        if (bytes < 1024L * 1024L) return String.format(Locale.ROOT, "%.1f КБ", bytes / 1024.0).replace('.', ',');
        return String.format(Locale.ROOT, "%.2f МБ", bytes / (1024.0 * 1024.0)).replace('.', ',');
    }

    private static TextView label(Context context, Skin skin, String text, float sp, boolean bold) {
        TextView tv = new TextView(context);
        tv.setText(text);
        tv.setTextColor(skin.text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        if (bold) tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return tv;
    }

    private static TextView pillButton(Context context, Skin skin, String text, boolean accent) {
        TextView btn = new TextView(context);
        btn.setText(text);
        btn.setGravity(Gravity.CENTER);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        btn.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        btn.setTextColor(accent ? Accent.colour() : skin.text);
        btn.setPadding(dp(context, 12), dp(context, 9), dp(context, 12), dp(context, 9));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(context, 14));
        bg.setColor((accent ? Accent.colour() : skin.text) & 0x00FFFFFF | 0x1A000000);
        btn.setBackground(bg);
        btn.setClickable(true);
        btn.setFocusable(true);
        return btn;
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
