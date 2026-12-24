package com.nida.ai;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.Typeface;
import android.os.Build;
import android.os.SystemClock;
import android.view.View;
import android.view.animation.LinearInterpolator;

/**
 * NIDA glass orb.
 *
 * All gradients are cached when the view size or state changes. A single
 * throttled animator drives the visual state at a maximum of roughly 30 fps.
 * The view keeps Android's normal hardware-accelerated rendering path.
 */
public class NidaOrbView extends View {
    public static final int READY = 0;
    public static final int LISTENING = 1;
    public static final int WORKING = 2;
    public static final int ERROR = 3;

    private static final int[] RAINBOW = {
            0xFFFF7EB6, 0xFFFFB66D, 0xFFFFE987, 0xFF75E4B4,
            0xFF65D4FF, 0xFF8A9CFF, 0xFFCA8AFF, 0xFFFF7EB6
    };
    private static final float[] BUBBLE_X = {-0.40f, 0.18f, 0.53f};
    private static final float[] BUBBLE_Y = {0.43f, 0.58f, 0.32f};
    private static final Typeface MONOGRAM_TYPEFACE =
            Typeface.create("sans-serif-rounded", Typeface.BOLD);

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path orbClipPath = new Path();
    private final Path liquidPath = new Path();
    private final Path ripplePath = new Path();
    private final Path reflectionPath = new Path();
    private final float density;

    private Shader haloShader;
    private Shader shellShader;
    private Shader liquidShader;
    private Shader ringShader;
    private Shader edgeShader;
    private Shader coreShader;

    private int state = READY;
    private float pulse = 0.5f;
    private float rotation = 0f;
    private float audioLevel = 0f;
    private float smoothedAudio = 0f;
    private float orbRadius = 0f;
    private float centerX = 0f;
    private float centerY = 0f;
    private long lastFrameUptime = 0L;
    private ValueAnimator visualAnimator;

    public NidaOrbView(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        paint.setDither(true);
        paint.setFilterBitmap(true);
        setContentDescription("NIDA animated voice assistant orb.");
    }

    private float dp(float value) {
        return value * density;
    }

    private int accent() {
        switch (state) {
            case LISTENING: return 0xFF8DE9E1;
            case WORKING: return 0xFF8AAEFF;
            case ERROR: return 0xFFFF8798;
            default: return 0xFF73DED2;
        }
    }

    private int alpha(int color, int amount) {
        return (color & 0x00FFFFFF)
                | ((Math.max(0, Math.min(255, amount)) & 0xFF) << 24);
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        centerX = width * 0.5f;
        centerY = height * 0.5f;
        orbRadius = Math.min(width, height) * 0.305f;
        rebuildShaders();
    }

    private void rebuildShaders() {
        if (getWidth() <= 0 || getHeight() <= 0 || orbRadius <= 0f) return;
        int color = accent();

        haloShader = new RadialGradient(centerX, centerY, orbRadius * 2.28f,
                new int[]{alpha(color, 76), alpha(color, 28), 0x000A1727},
                new float[]{0f, 0.48f, 1f}, Shader.TileMode.CLAMP);

        shellShader = new RadialGradient(
                centerX - orbRadius * 0.38f, centerY - orbRadius * 0.48f,
                orbRadius * 1.85f,
                new int[]{0xE6FFFFFF, 0xB66FA9C5, 0xA75E79B7, 0xE90A1427},
                new float[]{0f, 0.22f, 0.68f, 1f}, Shader.TileMode.CLAMP);

        liquidShader = new LinearGradient(centerX, centerY - orbRadius * 0.1f,
                centerX, centerY + orbRadius,
                new int[]{0x668DE9E1, 0x8877B9FF, 0x82B88AFF},
                null, Shader.TileMode.CLAMP);

        ringShader = new SweepGradient(centerX, centerY, RAINBOW, null);

        edgeShader = new LinearGradient(centerX - orbRadius, centerY - orbRadius,
                centerX + orbRadius, centerY + orbRadius,
                new int[]{0xDFFFFFFF, alpha(color, 170), 0x6684A8C8, 0xBFFFFFFF},
                null, Shader.TileMode.CLAMP);

        coreShader = new RadialGradient(centerX - orbRadius * 0.23f,
                centerY - orbRadius * 0.28f, orbRadius * 0.84f,
                new int[]{0x70FFFFFF, alpha(color, 78), 0x48B99AFF, 0x00305B86},
                null, Shader.TileMode.CLAMP);

        orbClipPath.reset();
        orbClipPath.addCircle(centerX, centerY, orbRadius * 0.985f, Path.Direction.CW);
    }

    public void setState(int next) {
        if (state == next) return;
        state = next;
        switch (state) {
            case LISTENING:
                setContentDescription("NIDA is listening. The orb reacts to your voice.");
                break;
            case WORKING:
                setContentDescription("NIDA is processing a command.");
                break;
            case ERROR:
                setContentDescription("NIDA needs attention.");
                break;
            default:
                setContentDescription("NIDA is ready.");
        }
        rebuildShaders();
        invalidate();
    }

    /** RMS input is normalized to 0..1 by the microphone service. */
    public void setAudioLevel(float level) {
        audioLevel = Math.max(0f, Math.min(1f, level));
        if (visualAnimator == null || !visualAnimator.isStarted()) {
            postInvalidateOnAnimation();
        }
    }

    public void resumeVisuals() {
        if (visualAnimator != null && visualAnimator.isStarted()) return;
        if (Build.VERSION.SDK_INT >= 26 && !ValueAnimator.areAnimatorsEnabled()) {
            invalidate();
            return;
        }
        if (visualAnimator == null) {
            visualAnimator = ValueAnimator.ofFloat(0f, 1f);
            visualAnimator.setDuration(18000L);
            visualAnimator.setRepeatCount(ValueAnimator.INFINITE);
            visualAnimator.setInterpolator(new LinearInterpolator());
            visualAnimator.addUpdateListener(value -> {
                long now = SystemClock.uptimeMillis();
                if (now - lastFrameUptime < 32L) return;
                lastFrameUptime = now;
                float phase = (float) value.getAnimatedValue();
                rotation = phase * 360f;
                pulse = 0.38f + 0.62f
                        * (0.5f - 0.5f * (float) Math.cos(phase * Math.PI * 6.0));
                smoothedAudio += (audioLevel - smoothedAudio) * 0.22f;
                postInvalidateOnAnimation();
            });
        }
        lastFrameUptime = 0L;
        visualAnimator.start();
    }

    public void pauseVisuals() {
        if (visualAnimator != null) {
            visualAnimator.cancel();
        }
        visualAnimator = null;
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        resumeVisuals();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (orbRadius <= 0f) return;

        float voice = smoothedAudio;
        int color = accent();
        float radius = orbRadius * (1f + voice * 0.012f);

        // Soft light beyond the orb.
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(haloShader);
        paint.setAlpha((int) (122 + pulse * 28 + voice * 70));
        canvas.drawCircle(centerX, centerY, orbRadius * 2.25f, paint);
        paint.setShader(null);
        paint.setAlpha(255);

        // Orbit line and its two small light nodes.
        canvas.save();
        canvas.rotate(rotation, centerX, centerY);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1.1f));
        paint.setColor(alpha(color, 65 + (int) (voice * 90)));
        canvas.drawOval(centerX - radius * 1.55f, centerY - radius * 0.78f,
                centerX + radius * 1.55f, centerY + radius * 0.78f, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(alpha(color, 180));
        canvas.drawCircle(centerX + radius * 1.52f, centerY, dp(2.6f + voice * 2f), paint);
        canvas.drawCircle(centerX - radius * 1.52f, centerY, dp(1.8f), paint);
        canvas.restore();

        // Glass body.
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(shellShader);
        canvas.drawCircle(centerX, centerY, radius, paint);
        paint.setShader(null);

        // Liquid surface, clipped to the glass.
        canvas.save();
        canvas.clipPath(orbClipPath);
        float phase = (float) (rotation * Math.PI / 180.0);
        float surface = centerY + radius * (0.28f - voice * 0.22f);
        float amplitude = radius * (0.025f + voice * 0.12f);

        liquidPath.reset();
        liquidPath.moveTo(centerX - radius, centerY + radius);
        liquidPath.lineTo(centerX - radius, surface);
        liquidPath.cubicTo(centerX - radius * 0.55f, surface - amplitude,
                centerX + radius * 0.18f, surface + amplitude * 0.85f,
                centerX + radius, surface - amplitude * 0.45f);
        liquidPath.lineTo(centerX + radius, centerY + radius);
        liquidPath.close();

        paint.setStyle(Paint.Style.FILL);
        paint.setShader(liquidShader);
        paint.setAlpha(135 + (int) (voice * 85));
        canvas.drawPath(liquidPath, paint);
        paint.setShader(null);
        paint.setAlpha(255);

        // Fine moving surface ripple.
        ripplePath.reset();
        float rippleY = surface + radius * 0.13f;
        ripplePath.moveTo(centerX - radius * 0.86f, rippleY);
        ripplePath.cubicTo(centerX - radius * 0.42f,
                rippleY - amplitude * 0.72f,
                centerX + radius * 0.34f,
                rippleY + amplitude * 0.55f,
                centerX + radius * 0.86f, rippleY - amplitude * 0.28f);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(dp(1.4f + voice * 1.1f));
        paint.setColor(alpha(0xFFFFFFFF, 65 + (int) (voice * 95)));
        canvas.drawPath(ripplePath, paint);

        // Small bubbles move with the same animation phase.
        paint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < BUBBLE_X.length; i++) {
            float drift = (float) Math.sin(phase * 0.8f + i * 2.1f);
            float bx = centerX + radius * (BUBBLE_X[i] + drift * 0.035f);
            float by = centerY + radius * (BUBBLE_Y[i] - (0.04f + voice * 0.08f)
                    * (0.5f + 0.5f * (float) Math.sin(phase + i)));
            float bubbleRadius = dp(1.6f + (i * 0.45f) + voice * 1.1f);
            paint.setColor(alpha(0xFFFFFFFF, 78 + (int) (voice * 72)));
            canvas.drawCircle(bx, by, bubbleRadius, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(0.75f));
            paint.setColor(alpha(0xFFFFFFFF, 95));
            canvas.drawCircle(bx, by, bubbleRadius, paint);
            paint.setStyle(Paint.Style.FILL);
        }
        canvas.restore();

        // A rotating iridescent rim.
        canvas.save();
        canvas.rotate(rotation * 0.42f, centerX, centerY);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(2.4f + voice * 3.6f));
        paint.setShader(ringShader);
        paint.setAlpha(state == LISTENING ? (int) (175 + voice * 80) : 158);
        canvas.drawCircle(centerX, centerY, radius + dp(4f + voice * 3f), paint);
        paint.setShader(null);
        paint.setAlpha(255);
        canvas.restore();

        // Thin reflective glass edge.
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1.0f));
        paint.setShader(edgeShader);
        canvas.drawCircle(centerX, centerY, radius, paint);
        paint.setShader(null);

        // Core glow and glass reflection.
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(coreShader);
        paint.setAlpha(130 + (int) (voice * 75));
        canvas.drawCircle(centerX, centerY, radius * 0.98f, paint);
        paint.setShader(null);
        paint.setAlpha(255);

        reflectionPath.reset();
        reflectionPath.moveTo(centerX - radius * 0.56f, centerY - radius * 0.31f);
        reflectionPath.cubicTo(centerX - radius * 0.42f, centerY - radius * 0.88f,
                centerX + radius * 0.16f, centerY - radius * 0.91f,
                centerX + radius * 0.47f, centerY - radius * 0.45f);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(dp(2.6f));
        paint.setColor(0xAFFFFFFF);
        canvas.drawPath(reflectionPath, paint);

        // Monogram with a small state light.
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x99FFFFFF);
        canvas.drawCircle(centerX - radius * 0.52f, centerY + radius * 0.25f,
                dp(2.4f + pulse * 1.5f), paint);
        paint.setColor(Color.WHITE);
        paint.setTypeface(MONOGRAM_TYPEFACE);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(radius * 0.82f);
        Paint.FontMetrics fm = paint.getFontMetrics();
        float baseline = centerY - (fm.ascent + fm.descent) * 0.5f;
        canvas.drawText("N", centerX, baseline, paint);

        paint.setColor(state == ERROR ? 0xFFFF8293 : color);
        canvas.drawCircle(centerX + radius * 0.48f, centerY + radius * 0.53f,
                dp(4.2f + voice * 2.5f), paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1.15f));
        paint.setColor(0xBFFFFFFF);
        canvas.drawCircle(centerX + radius * 0.48f, centerY + radius * 0.53f,
                dp(4.2f + voice * 2.5f), paint);
    }

    @Override
    protected void onDetachedFromWindow() {
        pauseVisuals();
        super.onDetachedFromWindow();
    }
}
