package dev.tikflow;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

/**
 * Custom TikFlow vector glyph: TikTok music note silhouette with a cute smiley face
 * on its lower curve, matching the app icon.
 */
final class TikFlowGlyph extends Drawable {

    private final Paint notePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint facePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint smilePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path notePath = new Path();
    private final Path smilePath = new Path();

    static Drawable make(int noteColor, int faceColor) {
        return new TikFlowGlyph(noteColor, faceColor);
    }

    private TikFlowGlyph(int noteColor, int faceColor) {
        notePaint.setColor(noteColor);
        notePaint.setStyle(Paint.Style.FILL);

        facePaint.setColor(faceColor);
        facePaint.setStyle(Paint.Style.FILL);

        smilePaint.setColor(faceColor);
        smilePaint.setStyle(Paint.Style.STROKE);
        smilePaint.setStrokeCap(Paint.Cap.ROUND);
        smilePaint.setStrokeJoin(Paint.Join.ROUND);

        buildPaths();
    }

    private void buildPaths() {
        notePath.reset();
        notePath.moveTo(56f, 10f);
        notePath.lineTo(68f, 10f);
        notePath.cubicTo(69f, 22f, 77f, 30f, 89f, 31f);
        notePath.lineTo(89f, 43f);
        notePath.cubicTo(81f, 43f, 74f, 40f, 68f, 36f);
        notePath.lineTo(68f, 65f);
        notePath.cubicTo(68f, 80f, 56f, 91f, 41f, 91f);
        notePath.cubicTo(26f, 91f, 15f, 80f, 15f, 65f);
        notePath.cubicTo(15f, 50f, 27f, 39f, 42f, 39f);
        notePath.cubicTo(44f, 39f, 46f, 39.3f, 48f, 40f);
        notePath.lineTo(48f, 52f);
        notePath.cubicTo(46f, 51.2f, 44f, 50.8f, 42f, 50.8f);
        notePath.cubicTo(34f, 50.8f, 27f, 57f, 27f, 65f);
        notePath.cubicTo(27f, 73f, 33.5f, 79.2f, 41.5f, 79.2f);
        notePath.cubicTo(50f, 79.2f, 56f, 73f, 56f, 64f);
        notePath.close();

        smilePath.reset();
        smilePath.moveTo(22.8f, 64.2f);
        smilePath.quadTo(25.2f, 67.8f, 27.6f, 63.4f);
    }

    @Override
    public void draw(Canvas canvas) {
        Rect b = getBounds();
        int w = b.width();
        int h = b.height();
        if (w <= 0 || h <= 0) return;

        float scale = Math.min(w, h) / 100f;
        canvas.save();
        canvas.translate(b.left + (w - 100f * scale) * 0.5f, b.top + (h - 100f * scale) * 0.5f);
        canvas.scale(scale, scale);

        canvas.drawPath(notePath, notePaint);

        // Cute eyes & smile on the lower-left curve
        canvas.drawCircle(20.6f, 61.5f, 2.7f, facePaint);
        canvas.drawCircle(29.8f, 59.5f, 2.7f, facePaint);
        smilePaint.setStrokeWidth(2.4f);
        canvas.drawPath(smilePath, smilePaint);

        canvas.restore();
    }

    @Override
    public void setAlpha(int alpha) {
        notePaint.setAlpha(alpha);
        facePaint.setAlpha(alpha);
        smilePaint.setAlpha(alpha);
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
        notePaint.setColorFilter(colorFilter);
        facePaint.setColorFilter(colorFilter);
        smilePaint.setColorFilter(colorFilter);
    }

    @Override
    @SuppressWarnings("deprecation")
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
