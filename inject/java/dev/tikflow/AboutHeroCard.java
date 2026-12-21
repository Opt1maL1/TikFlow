package dev.tikflow;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RenderEffect;
import android.graphics.RuntimeShader;
import android.graphics.Typeface;
import android.os.Build;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;

import java.util.Random;

/**
 * Interactive hero card for the "About TikFlow" screen:
 * light silver card with semi-transparent TikTok note watermarks in the corners,
 * bold centered TikFlow wordmark that inflates on rapid taps (and deflates if too slow),
 * shatters into particles at 20 taps, and emits strong liquid-glass refractive waves
 * with haptic feedback.
 */
final class AboutHeroCard extends FrameLayout {

    private static final int MAX_WAVES = 4;
    private static final long WAVE_DURATION_MS = 2500L;

    private static final float EXPLODE_CLICKS = 20f;
    private static final long DEFLATE_DELAY_MS = 380L;
    private static final float DEFLATE_RATE = 4.6f;
    private static final long RESPAWN_DELAY_MS = 2000L;
    private static final long RESPAWN_DURATION_MS = 900L;
    private static final int PARTICLE_COUNT = 340;

    private static final int STATE_FREE_FALL = 0;
    private static final int STATE_ON_FLOOR = 1;
    private static final int STATE_HOOKED = 2;
    private static final int STATE_LIFTED_FADE = 3;

    private static final String WAVE_AGSL =
            "uniform shader content;\n"
            + "uniform float2 uSize;\n"
            + "uniform float2 uCenter0;\n"
            + "uniform float2 uCenter1;\n"
            + "uniform float2 uCenter2;\n"
            + "uniform float2 uCenter3;\n"
            + "uniform float4 uParams0;\n"
            + "uniform float4 uParams1;\n"
            + "uniform float4 uParams2;\n"
            + "uniform float4 uParams3;\n"
            + "half4 sampleClamped(float2 p) {\n"
            + "    float2 c = clamp(p, float2(1.0), max(float2(1.0), uSize - float2(1.0)));\n"
            + "    return content.eval(c);\n"
            + "}\n"
            + "void accumWave(float2 fragCoord, float2 center, float4 params,\n"
            + "               inout float2 refractOffset, inout float2 chroma, inout half3 shadeAcc) {\n"
            + "    if (params.z < 0.5) return;\n"
            + "    float prog = params.x;\n"
            + "    float maxR = params.y;\n"
            + "    float strength = params.w;\n"
            + "    float2 delta = fragCoord - center;\n"
            + "    float dist = length(delta);\n"
            + "    float2 dir = dist > 0.001 ? (delta / dist) : float2(0.0, 0.0);\n"
            + "    float fade = 1.0 - smoothstep(0.68, 1.0, prog);\n"
            + "    float band = max(maxR * 0.125, 68.0);\n"
            + "    float r1 = prog * maxR;\n"
            + "    float d1 = (dist - r1) / band;\n"
            + "    float g1 = exp(-d1 * d1 * 3.4);\n"
            + "    float w1 = g1 * fade;\n"
            + "    float s1 = -d1 * g1 * fade;\n"
            + "    float p2 = max(0.0, prog - 0.13);\n"
            + "    float fade2 = p2 > 0.0 ? (1.0 - smoothstep(0.58, 0.92, prog)) : 0.0;\n"
            + "    float r2 = p2 * maxR * 0.84;\n"
            + "    float d2 = (dist - r2) / (band * 0.68);\n"
            + "    float g2 = exp(-d2 * d2 * 3.8);\n"
            + "    float w2 = g2 * fade2 * 0.65;\n"
            + "    float s2 = -d2 * g2 * fade2 * 0.65;\n"
            + "    refractOffset += dir * (s1 * 185.0 + w1 * 68.0 + s2 * 78.0 + w2 * 28.0) * strength;\n"
            + "    chroma += dir * (w1 * 92.0 + abs(s1) * 58.0 + w2 * 36.0) * strength;\n"
            + "    float spec = clamp(s1, 0.0, 1.0) * 0.13 + clamp(s2, 0.0, 1.0) * 0.05;\n"
            + "    float trough = clamp(-s1, 0.0, 1.0) * 0.12 + clamp(-s2, 0.0, 1.0) * 0.04;\n"
            + "    half3 prism = half3(0.84 + 0.16 * sin(d1 * 4.5),\n"
            + "                        0.92 + 0.08 * sin(d1 * 4.5 + 2.1),\n"
            + "                        1.00);\n"
            + "    shadeAcc += (prism * half(spec) - half3(trough)) * half(min(strength, 1.45));\n"
            + "}\n"
            + "half4 main(float2 fragCoord) {\n"
            + "    float2 refractOffset = float2(0.0, 0.0);\n"
            + "    float2 chroma = float2(0.0, 0.0);\n"
            + "    half3 shadeAcc = half3(0.0);\n"
            + "    accumWave(fragCoord, uCenter0, uParams0, refractOffset, chroma, shadeAcc);\n"
            + "    accumWave(fragCoord, uCenter1, uParams1, refractOffset, chroma, shadeAcc);\n"
            + "    accumWave(fragCoord, uCenter2, uParams2, refractOffset, chroma, shadeAcc);\n"
            + "    accumWave(fragCoord, uCenter3, uParams3, refractOffset, chroma, shadeAcc);\n"
            + "    half4 cR = sampleClamped(fragCoord + refractOffset + chroma);\n"
            + "    half4 cG = sampleClamped(fragCoord + refractOffset);\n"
            + "    half4 cB = sampleClamped(fragCoord + refractOffset - chroma);\n"
            + "    half4 col = half4(cR.r, cG.g, cB.b, max(cG.a, max(cR.a, cB.a)));\n"
            + "    col.rgb = clamp(col.rgb + clamp(shadeAcc, half3(-0.16), half3(0.18)), half3(0.0), half3(1.0));\n"
            + "    return col;\n"
            + "}\n";

    private static final class WaveSlot {
        boolean active;
        long startMs;
        float cx;
        float cy;
        float maxR;
        float progress;
        float strength = 1f;
    }

    private static final class Particle {
        boolean active;
        float x;
        float y;
        float vx;
        float vy;
        float size;
        float angle;
        float vAngle;
        float life;
        float maxLife;
        int color;
        int shape;
        int state;
        float hookOffsetX;
        float hookOffsetY;
        float hookReleaseProgress;
    }

    private final WaveSlot[] waves = new WaveSlot[MAX_WAVES];
    private final Particle[] particles = new Particle[PARTICLE_COUNT];
    private final CardContent contentView;
    private final RuntimeShader shader;
    private final Random random = new Random();

    private boolean loopRunning = false;
    private long lastFrameMs = 0L;
    private boolean handledDown = false;

    private float inflateLevel = 0f;
    private float scaleBounce = 0f;
    private long lastTapMs = 0L;
    private boolean exploded = false;
    private long explodedAtMs = 0L;
    private float respawnProgress = 1f;
    private long respawnStartMs = 0L;
    private float prevWordmarkY = 0f;
    private String wordmarkText = Version.BRAND;

    private final Runnable frameTick = new Runnable() {
        @Override
        public void run() {
            stepFrame();
        }
    };

    AboutHeroCard(Context context) {
        super(context);
        for (int i = 0; i < MAX_WAVES; i++) {
            waves[i] = new WaveSlot();
        }
        for (int i = 0; i < PARTICLE_COUNT; i++) {
            particles[i] = new Particle();
        }
        shader = createShaderIfSupported();

        final float density = context.getResources().getDisplayMetrics().density;
        final float cornerRadius = 26f * density;
        setClipToOutline(true);
        setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), cornerRadius);
            }
        });

        contentView = new CardContent(context);
        addView(contentView, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        setClickable(true);
        setFocusable(true);
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        loopRunning = false;
        removeCallbacks(frameTick);
        for (WaveSlot w : waves) w.active = false;
        for (Particle p : particles) p.active = false;
        inflateLevel = 0f;
        scaleBounce = 0f;
        exploded = false;
        respawnProgress = 1f;
        wordmarkText = Version.BRAND;
        if (Build.VERSION.SDK_INT >= 31) {
            contentView.setRenderEffect(null);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            float x = event.getX();
            float y = event.getY();
            if (x >= 0 && y >= 0 && x <= getWidth() && y <= getHeight()) {
                handledDown = true;
                handleTap(x, y);
            }
            return true;
        }
        if (action == MotionEvent.ACTION_UP) {
            float x = event.getX();
            float y = event.getY();
            if (x >= 0 && y >= 0 && x <= getWidth() && y <= getHeight()) {
                performClick();
            }
            handledDown = false;
            return true;
        }
        if (action == MotionEvent.ACTION_CANCEL) {
            handledDown = false;
            return true;
        }
        return super.onTouchEvent(event);
    }

    @Override
    public boolean performClick() {
        super.performClick();
        if (!handledDown) {
            handleTap(getWidth() * 0.5f, getHeight() * 0.5f);
        }
        return true;
    }

    private void handleTap(float cx, float cy) {
        if (getWidth() <= 0 || getHeight() <= 0) return;
        long now = SystemClock.uptimeMillis();
        if (exploded) {
            spawnWave(cx, cy, 0.9f);
            HapticEngine.playCustomTap(this, 0.15f);
            return;
        }
        inflateLevel = Math.min(EXPLODE_CLICKS, inflateLevel + 1f);
        lastTapMs = now;
        scaleBounce = 0.14f;
        if (inflateLevel >= EXPLODE_CLICKS) {
            triggerExplosion(cx, cy);
        } else {
            float ratio = inflateLevel / EXPLODE_CLICKS;
            spawnWave(cx, cy, 1.0f + ratio * 0.38f);
            HapticEngine.playCustomTap(this, ratio);
        }
        ensureLoopRunning();
    }

    private void triggerExplosion(float tapX, float tapY) {
        long now = SystemClock.uptimeMillis();
        float w = getWidth();
        float h = getHeight();
        float d = getResources().getDisplayMetrics().density;

        exploded = true;
        explodedAtMs = now;
        inflateLevel = 0f;
        scaleBounce = 0f;
        respawnProgress = 0f;

        spawnWave(w * 0.5f, h * 0.5f, 1.75f);
        spawnWave(tapX, tapY, 1.25f);
        HapticEngine.playCustomExplosion(this);

        float textW = Math.min(w * 0.72f, 220f * d);
        float textH = 54f * d;
        float cx = w * 0.5f;
        float cy = h * 0.5f;
        int accent = Accent.colour();
        int[] palette = {
                0xFF141414, 0xFF141414, 0xFF2B2B2B,
                0xFF00E5FF, 0xFFFE2C55, accent,
                0xFFFFB800, 0xFFFFFFFF
        };

        for (int i = 0; i < PARTICLE_COUNT; i++) {
            Particle p = particles[i];
            p.active = true;
            float ox = (random.nextFloat() - 0.5f) * textW;
            float oy = (random.nextFloat() - 0.5f) * textH;
            p.x = cx + ox;
            p.y = cy + oy;

            double baseAngle = Math.atan2(oy, ox);
            if (Math.abs(ox) < 4f && Math.abs(oy) < 4f) {
                baseAngle = random.nextFloat() * Math.PI * 2.0;
            }
            double angle = baseAngle + (random.nextFloat() - 0.5f) * 0.85;
            float speed = (380f + random.nextFloat() * 820f) * d;
            p.vx = (float) Math.cos(angle) * speed;
            p.vy = (float) Math.sin(angle) * speed - 170f * d;

            p.size = (2.6f + random.nextFloat() * 6.2f) * d;
            p.angle = random.nextFloat() * 360f;
            p.vAngle = (random.nextFloat() - 0.5f) * 760f;
            p.maxLife = 1.0f;
            p.life = p.maxLife;
            p.color = palette[random.nextInt(palette.length)];
            p.shape = random.nextInt(3);
            p.state = STATE_FREE_FALL;
            p.hookOffsetX = 0f;
            p.hookOffsetY = 0f;
            p.hookReleaseProgress = 0.6f;
        }
    }

    private void spawnWave(float cx, float cy, float strength) {
        if (getWidth() <= 0 || getHeight() <= 0) return;
        float maxR = (float) Math.hypot(
                Math.max(cx, getWidth() - cx),
                Math.max(cy, getHeight() - cy)
        ) * 1.18f;

        WaveSlot target = null;
        for (WaveSlot w : waves) {
            if (!w.active) {
                target = w;
                break;
            }
        }
        if (target == null) {
            target = waves[0];
            for (int i = 1; i < MAX_WAVES; i++) {
                if (waves[i].startMs < target.startMs) {
                    target = waves[i];
                }
            }
        }

        target.active = true;
        target.startMs = SystemClock.uptimeMillis();
        target.cx = cx;
        target.cy = cy;
        target.maxR = maxR;
        target.progress = 0f;
        target.strength = strength;

        ensureLoopRunning();
    }

    private void ensureLoopRunning() {
        if (!loopRunning) {
            loopRunning = true;
            lastFrameMs = SystemClock.uptimeMillis();
            postOnAnimation(frameTick);
        }
    }

    private void stepFrame() {
        long now = SystemClock.uptimeMillis();
        float dt = lastFrameMs == 0L ? 0.016f : Math.min(0.05f, Math.max(0.001f, (now - lastFrameMs) / 1000f));
        lastFrameMs = now;

        boolean anyWave = false;
        for (WaveSlot w : waves) {
            if (!w.active) continue;
            long elapsed = now - w.startMs;
            if (elapsed >= WAVE_DURATION_MS) {
                w.active = false;
                w.progress = 0f;
            } else {
                float t = Math.max(0f, Math.min(1f, (float) elapsed / WAVE_DURATION_MS));
                w.progress = 1f - (float) Math.pow(1f - t, 2.2);
                anyWave = true;
            }
        }

        if (!exploded && inflateLevel > 0f && now - lastTapMs > DEFLATE_DELAY_MS) {
            inflateLevel = Math.max(0f, inflateLevel - DEFLATE_RATE * dt);
        }
        if (Math.abs(scaleBounce) > 0.0005f) {
            scaleBounce *= (float) Math.exp(-16.0 * dt);
        } else {
            scaleBounce = 0f;
        }

        float w = getWidth();
        float h = getHeight();
        float d = getResources().getDisplayMetrics().density;

        if (exploded && now - explodedAtMs >= RESPAWN_DELAY_MS) {
            exploded = false;
            respawnStartMs = now;
            respawnProgress = 0f;
            wordmarkText = Version.BRAND.equals(wordmarkText) ? "TokFlow" : Version.BRAND;
            prevWordmarkY = h + 64f * d;
        }
        float currentWordmarkY = h * 0.5f;
        float wordmarkVy = 0f;
        if (!exploded && respawnProgress < 1f) {
            float t = Math.max(0f, Math.min(1f, (float) (now - respawnStartMs) / RESPAWN_DURATION_MS));
            respawnProgress = t;
            currentWordmarkY = computeFlyInY(h, d, t);
            wordmarkVy = (currentWordmarkY - prevWordmarkY) / dt;
            prevWordmarkY = currentWordmarkY;
        }

        float gravity = 260f * d;
        float drag = (float) Math.exp(-1.85 * dt);
        float textHalfW = Math.min(w * 0.36f, 118f * d);
        float textHalfH = 34f * d;
        float cx = w * 0.5f;

        boolean anyParticle = false;
        for (Particle p : particles) {
            if (!p.active) continue;

            if (p.state == STATE_FREE_FALL) {
                p.vx *= drag;
                p.vy = p.vy * drag + gravity * dt;
                p.x += p.vx * dt;
                p.y += p.vy * dt;
                p.angle += p.vAngle * dt;
                if (w > 0 && (p.x < 0f || p.x > w)) {
                    p.x = Math.max(0f, Math.min(w, p.x));
                    p.vx = -p.vx * 0.55f;
                }
                float floorY = h - p.size * 0.45f;
                if (h > 0 && p.y >= floorY) {
                    p.y = floorY;
                    if (Math.abs(p.vy) < 28f * d) {
                        p.vy = 0f;
                        p.vAngle *= 0.25f;
                        p.state = STATE_ON_FLOOR;
                    } else {
                        p.vy = -p.vy * 0.28f;
                        p.vx *= 0.72f;
                    }
                }
                if (!exploded && respawnProgress < 1f) {
                    tryHookToWordmark(p, cx, currentWordmarkY, textHalfW, textHalfH);
                }
                anyParticle = true;
            } else if (p.state == STATE_ON_FLOOR) {
                p.vx *= (float) Math.exp(-4.5 * dt);
                p.x = Math.max(0f, Math.min(w, p.x + p.vx * dt));
                p.vAngle *= (float) Math.exp(-4.5 * dt);
                p.angle += p.vAngle * dt;
                if (!exploded && respawnProgress < 1f) {
                    if (!tryHookToWordmark(p, cx, currentWordmarkY, textHalfW, textHalfH)
                            && respawnProgress >= 0.82f) {
                        p.state = STATE_LIFTED_FADE;
                        p.vy = -(75f + random.nextFloat() * 115f) * d;
                        p.vx = (random.nextFloat() - 0.5f) * 65f * d;
                        p.maxLife = 0.55f + random.nextFloat() * 0.40f;
                        p.life = p.maxLife;
                    }
                }
                anyParticle = true;
            } else if (p.state == STATE_HOOKED) {
                if (exploded) {
                    p.state = STATE_FREE_FALL;
                } else {
                    p.x = cx + p.hookOffsetX;
                    p.y = currentWordmarkY + p.hookOffsetY;
                    p.angle += p.vAngle * 0.35f * dt;
                    if (respawnProgress >= p.hookReleaseProgress || respawnProgress >= 1f) {
                        p.state = STATE_LIFTED_FADE;
                        p.vy = Math.min(-90f * d, wordmarkVy * 0.55f) - random.nextFloat() * 70f * d;
                        p.vx = (random.nextFloat() - 0.5f) * 95f * d;
                        p.maxLife = 0.55f + random.nextFloat() * 0.45f;
                        p.life = p.maxLife;
                    }
                }
                anyParticle = true;
            } else {
                // STATE_LIFTED_FADE
                p.life -= dt;
                if (p.life <= 0f) {
                    p.active = false;
                    continue;
                }
                p.vx *= (float) Math.exp(-1.5 * dt);
                p.vy = p.vy * (float) Math.exp(-1.2 * dt) + gravity * 0.25f * dt;
                p.x += p.vx * dt;
                p.y += p.vy * dt;
                p.angle += p.vAngle * 0.5f * dt;
                anyParticle = true;
            }
        }

        boolean keepRunning = anyWave
                || inflateLevel > 0.001f
                || Math.abs(scaleBounce) > 0.001f
                || exploded
                || anyParticle
                || respawnProgress < 1f;

        if (Build.VERSION.SDK_INT >= 33 && shader != null) {
            if (anyWave) {
                try {
                    shader.setFloatUniform("uSize", w, h);
                    for (int i = 0; i < MAX_WAVES; i++) {
                        WaveSlot wave = waves[i];
                        shader.setFloatUniform("uCenter" + i, wave.cx, wave.cy);
                        shader.setFloatUniform("uParams" + i,
                                wave.progress, wave.maxR, wave.active ? 1f : 0f, wave.strength);
                    }
                    contentView.setRenderEffect(
                            RenderEffect.createRuntimeShaderEffect(shader, "content")
                    );
                } catch (Throwable ignored) {
                }
            } else {
                contentView.setRenderEffect(null);
            }
        }
        contentView.invalidate();

        if (!keepRunning) {
            loopRunning = false;
            lastFrameMs = 0L;
            return;
        }
        postOnAnimation(frameTick);
    }

    private float computeFlyInY(float h, float d, float t) {
        float startY = h + 64f * d;
        float endY = h * 0.5f;
        // Ease-out back curve for springy bottom fly-in
        float c1 = 1.70158f;
        float c3 = c1 + 1f;
        float u = t - 1f;
        float eased = 1f + c3 * u * u * u + c1 * u * u;
        return startY + (endY - startY) * eased;
    }

    private boolean tryHookToWordmark(Particle p, float cx, float wordmarkY, float halfW, float halfH) {
        if (Math.abs(p.x - cx) <= halfW && Math.abs(p.y - wordmarkY) <= halfH) {
            p.state = STATE_HOOKED;
            p.hookOffsetX = p.x - cx;
            p.hookOffsetY = p.y - wordmarkY;
            p.hookReleaseProgress = 0.45f + random.nextFloat() * 0.45f;
            return true;
        }
        return false;
    }

    private static RuntimeShader createShaderIfSupported() {
        if (Build.VERSION.SDK_INT < 33) return null;
        try {
            return new RuntimeShader(WAVE_AGSL);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private final class CardContent extends View {

        private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint wmStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint wmFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint wmShadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint titlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint particlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path notePath = new Path();
        private final Path diamondPath = new Path();
        private final Rect textBounds = new Rect();

        CardContent(Context context) {
            super(context);
            float d = context.getResources().getDisplayMetrics().density;

            bgPaint.setColor(0xFFD2D2D2);
            bgPaint.setStyle(Paint.Style.FILL);

            wmFillPaint.setColor(0x22FFFFFF);
            wmFillPaint.setStyle(Paint.Style.FILL);

            wmShadowPaint.setColor(0x18000000);
            wmShadowPaint.setStyle(Paint.Style.STROKE);
            wmShadowPaint.setStrokeWidth(2.2f * d);
            wmShadowPaint.setStrokeJoin(Paint.Join.ROUND);

            wmStrokePaint.setColor(0x36FFFFFF);
            wmStrokePaint.setStyle(Paint.Style.STROKE);
            wmStrokePaint.setStrokeWidth(2.0f * d);
            wmStrokePaint.setStrokeJoin(Paint.Join.ROUND);

            titlePaint.setColor(0xFF141414);
            titlePaint.setTextSize(46f * context.getResources().getDisplayMetrics().scaledDensity);
            if (Build.VERSION.SDK_INT >= 28) {
                titlePaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, 900, false));
            } else {
                titlePaint.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
            }
            titlePaint.setStyle(Paint.Style.FILL_AND_STROKE);
            titlePaint.setStrokeWidth(1.6f * d);
            titlePaint.setStrokeJoin(Paint.Join.ROUND);
            titlePaint.setTextAlign(Paint.Align.CENTER);
            titlePaint.setLetterSpacing(-0.045f);

            ringPaint.setStyle(Paint.Style.STROKE);
            particlePaint.setStyle(Paint.Style.FILL);

            buildNotePath(notePath);
        }

        private void buildNotePath(Path p) {
            p.reset();
            p.moveTo(56f, 10f);
            p.lineTo(68f, 10f);
            p.cubicTo(69f, 22f, 77f, 30f, 89f, 31f);
            p.lineTo(89f, 43f);
            p.cubicTo(81f, 43f, 74f, 40f, 68f, 36f);
            p.lineTo(68f, 65f);
            p.cubicTo(68f, 80f, 56f, 91f, 41f, 91f);
            p.cubicTo(26f, 91f, 15f, 80f, 15f, 65f);
            p.cubicTo(15f, 50f, 27f, 39f, 42f, 39f);
            p.cubicTo(44f, 39f, 46f, 39.3f, 48f, 40f);
            p.lineTo(48f, 52f);
            p.cubicTo(46f, 51.2f, 44f, 50.8f, 42f, 50.8f);
            p.cubicTo(34f, 50.8f, 27f, 57f, 27f, 65f);
            p.cubicTo(27f, 73f, 33.5f, 79.2f, 41.5f, 79.2f);
            p.cubicTo(50f, 79.2f, 56f, 73f, 56f, 64f);
            p.close();
        }

        private void drawWatermark(Canvas canvas, float cx, float cy, float size, float angleDeg) {
            canvas.save();
            canvas.translate(cx, cy);
            canvas.rotate(angleDeg);
            float scale = size / 100f;
            canvas.scale(scale, scale);
            canvas.translate(-50f, -50f);

            canvas.save();
            canvas.translate(-2.5f, -2.0f);
            canvas.drawPath(notePath, wmShadowPaint);
            canvas.restore();

            canvas.drawPath(notePath, wmFillPaint);
            canvas.drawPath(notePath, wmStrokePaint);
            canvas.restore();
        }

        private int wordmarkColor(float ratio) {
            if (ratio <= 0.65f) return 0xFF141414;
            float t = (ratio - 0.65f) / 0.35f;
            int r = Math.round(0x14 + (0x6E - 0x14) * t);
            int g = Math.round(0x14 + (0x11 - 0x14) * t);
            int b = Math.round(0x14 + (0x1E - 0x14) * t);
            return Color.rgb(r, g, b);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            if (w <= 0 || h <= 0) return;

            float d = getResources().getDisplayMetrics().density;
            canvas.drawRect(0f, 0f, w, h, bgPaint);

            drawWatermark(canvas, w * 0.08f, h * 0.08f, h * 0.36f, -18f);
            drawWatermark(canvas, w * 0.90f, h * 0.14f, h * 0.68f, 12f);
            drawWatermark(canvas, w * 0.22f, h * 0.96f, h * 0.44f, 24f);
            drawWatermark(canvas, w * 0.84f, h * 0.95f, h * 0.62f, -14f);

            if (!exploded) {
                float ratio = Math.max(0f, Math.min(1f, inflateLevel / EXPLODE_CLICKS));
                float baseScale;
                float textCenterY = h * 0.5f;
                if (respawnProgress < 1f) {
                    textCenterY = computeFlyInY(h, d, respawnProgress);
                    baseScale = 1.0f;
                    titlePaint.setAlpha(255);
                } else {
                    baseScale = 1.0f + ratio * 0.88f + scaleBounce;
                    titlePaint.setAlpha(255);
                }

                float scaleX = baseScale * (1f + 0.06f * ratio);
                float scaleY = baseScale * (1f - 0.03f * ratio);
                float jitterX = 0f;
                float jitterY = 0f;
                if (inflateLevel >= 10f) {
                    float shakeStrength = (float) Math.pow((inflateLevel - 10f) / 10f, 1.5) * 5f * d;
                    jitterX = (random.nextFloat() * 2f - 1f) * shakeStrength;
                    jitterY = (random.nextFloat() * 2f - 1f) * shakeStrength;
                }

                titlePaint.setColor(wordmarkColor(ratio));
                titlePaint.getTextBounds(wordmarkText, 0, wordmarkText.length(), textBounds);
                float textBaselineOffset = -textBounds.exactCenterY();

                canvas.save();
                canvas.translate(w * 0.5f + jitterX, textCenterY + jitterY);
                canvas.scale(scaleX, scaleY);
                canvas.drawText(wordmarkText, 0f, textBaselineOffset, titlePaint);
                canvas.restore();
            }

            for (Particle p : particles) {
                if (!p.active) continue;
                float alphaFrac = p.state == STATE_LIFTED_FADE
                        ? Math.max(0f, Math.min(1f, p.life / p.maxLife))
                        : 1f;
                int alpha = Math.round(255f * (float) Math.pow(alphaFrac, 0.7));
                particlePaint.setColor((alpha << 24) | (p.color & 0x00FFFFFF));

                canvas.save();
                canvas.translate(p.x, p.y);
                canvas.rotate(p.angle);
                float s = p.size * (0.45f + 0.55f * alphaFrac);
                if (p.shape == 0) {
                    canvas.drawRect(-s * 0.7f, -s * 0.42f, s * 0.7f, s * 0.42f, particlePaint);
                } else if (p.shape == 1) {
                    diamondPath.reset();
                    diamondPath.moveTo(0f, -s);
                    diamondPath.lineTo(s * 0.7f, 0f);
                    diamondPath.lineTo(0f, s);
                    diamondPath.lineTo(-s * 0.7f, 0f);
                    diamondPath.close();
                    canvas.drawPath(diamondPath, particlePaint);
                } else {
                    canvas.drawCircle(0f, 0f, s * 0.55f, particlePaint);
                }
                canvas.restore();
            }

            if (Build.VERSION.SDK_INT < 33) {
                for (WaveSlot wave : waves) {
                    if (!wave.active) continue;
                    float r = wave.progress * wave.maxR;
                    int alpha = (int) (185f * (1f - wave.progress));

                    ringPaint.setStrokeWidth(22f * d);
                    ringPaint.setColor(((alpha / 2) << 24) | 0x0000E5FF);
                    canvas.drawCircle(wave.cx, wave.cy, r + 6f * d, ringPaint);

                    ringPaint.setStrokeWidth(16f * d);
                    ringPaint.setColor(((alpha / 2) << 24) | 0x00FF2A85);
                    canvas.drawCircle(wave.cx, wave.cy, Math.max(0f, r - 6f * d), ringPaint);

                    ringPaint.setStrokeWidth(5f * d);
                    ringPaint.setColor(((alpha / 3) << 24) | 0x00FFFFFF);
                    canvas.drawCircle(wave.cx, wave.cy, r, ringPaint);
                }
            }
        }
    }
}
