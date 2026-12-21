package dev.tikflow;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewParent;

import java.util.Locale;

/**
 * Interactive Material 3 Battery Usage bar chart (Daily 24h & Weekly 7d).
 * Supports tapping or scrubbing across bars to inspect a specific hour or day.
 */
final class PowerChartView extends View {

    interface OnBarSelected {
        void onBarSelected(int index);
    }

    private final Skin skin;
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint basePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint selectedLabelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint peakPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint slotHighlightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Path barPath = new Path();
    private final float[] radii = new float[8];

    private float[] values = new float[24];
    private String[] labels = new String[0];
    private boolean weekly;
    private int selectedIndex = -1;
    private OnBarSelected listener;

    private float downX;
    private float downY;
    private int downSlot = -1;
    private boolean scrubbing;

    PowerChartView(Context context, Skin skin) {
        super(context);
        this.skin = skin;
        float d = context.getResources().getDisplayMetrics().density;

        gridPaint.setColor((skin.text & 0x00FFFFFF) | 0x18000000);
        gridPaint.setStyle(Paint.Style.STROKE);
        gridPaint.setStrokeWidth(Math.max(1f, d));
        gridPaint.setPathEffect(new DashPathEffect(new float[]{4f * d, 4f * d}, 0f));

        basePaint.setColor((skin.text & 0x00FFFFFF) | 0x26000000);
        basePaint.setStrokeWidth(Math.max(1f, d));

        textPaint.setColor(skin.muted());
        textPaint.setTextSize(10.5f * d);

        selectedLabelPaint.setColor(skin.text);
        selectedLabelPaint.setTextSize(11f * d);
        selectedLabelPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        selectedLabelPaint.setTextAlign(Paint.Align.CENTER);

        peakPaint.setColor(Accent.colour());
        peakPaint.setTextSize(10.5f * d);
        peakPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        peakPaint.setTextAlign(Paint.Align.CENTER);
    }

    void setOnBarSelected(OnBarSelected listener) {
        this.listener = listener;
    }

    void setData(float[] values, String[] labels, boolean weekly, int selectedIndex) {
        this.values = values != null ? values : new float[0];
        this.labels = labels != null ? labels : new String[0];
        this.weekly = weekly;
        this.selectedIndex = (selectedIndex >= 0 && selectedIndex < this.values.length) ? selectedIndex : -1;
        invalidate();
    }

    void setSelectedIndex(int index) {
        int next = (index >= 0 && index < values.length) ? index : -1;
        if (next == selectedIndex) return;
        selectedIndex = next;
        invalidate();
    }

    private int slotForX(float x) {
        int n = values.length;
        if (n <= 0 || getWidth() <= 0) return -1;
        float d = getResources().getDisplayMetrics().density;
        float leftPad = 8f * d;
        float rightPad = 40f * d;
        float chartW = Math.max(1f, getWidth() - leftPad - rightPad);
        if (x < leftPad || x > leftPad + chartW) return -1;
        int idx = (int) (((x - leftPad) / chartW) * n);
        if (idx < 0) idx = 0;
        if (idx >= n) idx = n - 1;
        return idx;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int n = values.length;
        if (n <= 0) return super.onTouchEvent(event);

        float d = getResources().getDisplayMetrics().density;
        float slop = 8f * d;

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = event.getX();
                downY = event.getY();
                downSlot = slotForX(downX);
                scrubbing = false;
                return downSlot >= 0;

            case MotionEvent.ACTION_MOVE: {
                float dx = Math.abs(event.getX() - downX);
                float dy = Math.abs(event.getY() - downY);
                if (!scrubbing && dx > slop && dx > dy) {
                    scrubbing = true;
                    ViewParent parent = getParent();
                    if (parent != null) parent.requestDisallowInterceptTouchEvent(true);
                }
                if (scrubbing) {
                    int slot = slotForX(event.getX());
                    if (slot >= 0 && slot != selectedIndex) {
                        selectAndNotify(slot);
                    }
                }
                return true;
            }

            case MotionEvent.ACTION_UP: {
                if (scrubbing) {
                    scrubbing = false;
                    ViewParent parent = getParent();
                    if (parent != null) parent.requestDisallowInterceptTouchEvent(false);
                } else {
                    int slot = slotForX(event.getX());
                    if (slot >= 0) {
                        int next = (slot == selectedIndex) ? -1 : slot;
                        selectAndNotify(next);
                    }
                }
                return true;
            }

            case MotionEvent.ACTION_CANCEL:
                scrubbing = false;
                ViewParent parent = getParent();
                if (parent != null) parent.requestDisallowInterceptTouchEvent(false);
                return true;

            default:
                return super.onTouchEvent(event);
        }
    }

    private void selectAndNotify(int next) {
        if (next == selectedIndex) return;
        selectedIndex = next;
        if (HapticEngine.isEnabled()) {
            HapticEngine.play(this, HapticEngine.TICK_SCROLL);
        }
        invalidate();
        if (listener != null) {
            listener.onBarSelected(selectedIndex);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int n = values.length;
        if (n == 0) return;

        float d = getResources().getDisplayMetrics().density;
        float leftPad = 8f * d;
        float rightPad = 40f * d;
        float topPad = 22f * d;
        float bottomPad = 26f * d;

        float chartW = Math.max(1f, getWidth() - leftPad - rightPad);
        float chartH = Math.max(1f, getHeight() - topPad - bottomPad);

        float maxVal = 0f;
        int peakIdx = -1;
        for (int i = 0; i < n; i++) {
            if (values[i] > maxVal) {
                maxVal = values[i];
                peakIdx = i;
            }
        }
        float scaleMax = maxVal >= 1f ? maxVal : 10f;

        textPaint.setTextAlign(Paint.Align.LEFT);
        float baselineY = topPad + chartH;
        canvas.drawLine(leftPad, baselineY, leftPad + chartW, baselineY, basePaint);
        for (int g = 1; g <= 2; g++) {
            float y = topPad + chartH * (1f - g / 2f);
            canvas.drawLine(leftPad, y, leftPad + chartW, y, gridPaint);
            float labelVal = scaleMax * (g / 2f);
            String txt = labelVal >= 100f
                    ? String.valueOf(Math.round(labelVal))
                    : String.format(Locale.ROOT, "%.0f", labelVal);
            canvas.drawText(txt, leftPad + chartW + 8f * d, y + 3.5f * d, textPaint);
        }
        canvas.drawText("0", leftPad + chartW + 8f * d, baselineY + 3.5f * d, textPaint);

        float slotW = chartW / n;
        float barW = Math.max(5f * d, slotW * (weekly ? 0.42f : 0.60f));
        float r = Math.min(barW / 2f, 7f * d);
        radii[0] = r; radii[1] = r;
        radii[2] = r; radii[3] = r;
        radii[4] = 0f; radii[5] = 0f;
        radii[6] = 0f; radii[7] = 0f;

        int accent = Accent.colour();
        int normalBar = (accent & 0x00FFFFFF) | 0x8C000000;
        int dimBar = (accent & 0x00FFFFFF) | 0x3D000000;
        boolean hasSelection = selectedIndex >= 0 && selectedIndex < n;

        if (hasSelection) {
            float sx = leftPad + slotW * selectedIndex;
            float pillPad = Math.max(2f * d, (slotW - barW) * 0.25f);
            rect.set(sx + pillPad * 0.5f, topPad - 6f * d, sx + slotW - pillPad * 0.5f, baselineY + 2f * d);
            slotHighlightPaint.setColor((accent & 0x00FFFFFF) | 0x16000000);
            canvas.drawRoundRect(rect, 8f * d, 8f * d, slotHighlightPaint);
        }

        for (int i = 0; i < n; i++) {
            float v = Math.max(0f, values[i]);
            if (v <= 0f) continue;
            float cx = leftPad + slotW * (i + 0.5f);
            float h = Math.max(r * 1.4f, chartH * (v / scaleMax));
            rect.set(cx - barW / 2f, baselineY - h, cx + barW / 2f, baselineY);
            barPath.reset();
            barPath.addRoundRect(rect, radii, Path.Direction.CW);
            if (hasSelection) {
                barPaint.setColor(i == selectedIndex ? accent : dimBar);
            } else {
                barPaint.setColor(i == peakIdx ? accent : normalBar);
            }
            canvas.drawPath(barPath, barPaint);
        }

        int labelIdx = hasSelection ? selectedIndex : peakIdx;
        if (labelIdx >= 0 && labelIdx < n) {
            float val = Math.max(0f, values[labelIdx]);
            if (val >= 0.05f || hasSelection) {
                float cx = leftPad + slotW * (labelIdx + 0.5f);
                float h = val > 0f ? Math.max(r * 1.4f, chartH * (val / scaleMax)) : 0f;
                String valTxt = val >= 10f
                        ? String.valueOf(Math.round(val))
                        : String.format(Locale.ROOT, "%.1f", val).replace('.', ',');
                peakPaint.setColor(accent);
                canvas.drawText(valTxt, cx, Math.max(12f * d, baselineY - h - 6f * d), peakPaint);
            }
        }

        textPaint.setTextAlign(Paint.Align.CENTER);
        float labelY = baselineY + 17f * d;
        if (weekly) {
            for (int i = 0; i < n; i++) {
                String lbl = i < labels.length && labels[i] != null ? labels[i] : "";
                float cx = leftPad + slotW * (i + 0.5f);
                canvas.drawText(lbl, cx, labelY, (hasSelection && i == selectedIndex) ? selectedLabelPaint : textPaint);
            }
        } else {
            int[] marks = {0, 6, 12, 18, 23};
            for (int m : marks) {
                if (m < n) {
                    float cx = leftPad + slotW * (m + 0.5f);
                    canvas.drawText(String.format(Locale.US, "%02d", m), cx, labelY,
                            (hasSelection && m == selectedIndex) ? selectedLabelPaint : textPaint);
                }
            }
            if (hasSelection) {
                boolean isMark = false;
                for (int m : marks) {
                    if (m == selectedIndex) {
                        isMark = true;
                        break;
                    }
                }
                if (!isMark) {
                    float cx = leftPad + slotW * (selectedIndex + 0.5f);
                    canvas.drawText(String.format(Locale.US, "%02d", selectedIndex), cx, labelY, selectedLabelPaint);
                }
            }
        }
    }
}
