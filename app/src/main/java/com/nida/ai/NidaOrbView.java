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
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.LinearInterpolator;

/** Water-glass NIDA orb with a voice-reactive rainbow rim and fluid motion. */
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

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path orbClipPath = new Path();
    private final Path liquidPath = new Path();
    private final Path ripplePath = new Path();
    private final Path reflectionPath = new Path();
    private final float density;
    private int state = READY;
    private float pulse = 0.22f;
    private float rotation = 0f;
    private float audioLevel = 0f;
    private float smoothedAudio = 0f;
    private ValueAnimator pulseAnimator;
    private ValueAnimator rotationAnimator;

    public NidaOrbView(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        setContentDescription("NIDA water-glass assistant. Listening for Hey NIDA.");

        pulseAnimator = ValueAnimator.ofFloat(0f, 1f);
        pulseAnimator.setDuration(1900L);
        pulseAnimator.setRepeatCount(ValueAnimator.INFINITE);
        pulseAnimator.setRepeatMode(ValueAnimator.REVERSE);
        pulseAnimator.setInterpolator(new AccelerateDecelerateInterpolator());
        pulseAnimator.addUpdateListener(value -> {
            pulse = (float) value.getAnimatedValue();
            smoothedAudio += (audioLevel - smoothedAudio) * 0.24f;
            invalidate();
        });
        pulseAnimator.start();

        rotationAnimator = ValueAnimator.ofFloat(0f, 360f);
        rotationAnimator.setDuration(14000L);
        rotationAnimator.setRepeatCount(ValueAnimator.INFINITE);
        rotationAnimator.setInterpolator(new LinearInterpolator());
        rotationAnimator.addUpdateListener(value -> {
            rotation = (float) value.getAnimatedValue();
            invalidate();
        });
        rotationAnimator.start();
    }

    public void setState(int next) {
        state = next;
        switch (state) {
            case LISTENING:
                setContentDescription("NIDA is listening. The rainbow ring reacts to your voice.");
                break;
            case WORKING:
                setContentDescription("NIDA is thinking.");
                break;
            case ERROR:
                setContentDescription("NIDA needs attention.");
                break;
            default:
                setContentDescription("NIDA is ready and listening for Hey NIDA.");
        }
        invalidate();
    }

    /** RMS input is normalized to 0..1 by the microphone service. */
    public void setAudioLevel(float level) {
        audioLevel = Math.max(0f, Math.min(1f, level));
        postInvalidateOnAnimation();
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

    private float dp(float value) {
        return value * density;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float size = Math.min(getWidth(), getHeight());
        if (size <= 0f) return;

        float cx = getWidth() * 0.5f;
        float cy = getHeight() * 0.5f;
        float voice = smoothedAudio;
        float radius = size * (0.305f + voice * 0.012f);
        int color = accent();

        // Floating diffuse halo.
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new RadialGradient(cx, cy, radius * (2.25f + pulse * 0.10f + voice * 0.24f),
                new int[]{alpha(color, (int) (36 + pulse * 30 + voice * 80)),
                        alpha(color, 12), 0x000A1727},
                new float[]{0f, 0.46f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, radius * 2.25f, paint);
        paint.setShader(null);

        // Slow orbital glass contour.
        canvas.save();
        canvas.rotate(rotation, cx, cy);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1.1f));
        paint.setColor(alpha(color, 65 + (int) (voice * 90)));
        canvas.drawOval(cx - radius * 1.55f, cy - radius * 0.78f,
                cx + radius * 1.55f, cy + radius * 0.78f, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(alpha(color, 180));
        canvas.drawCircle(cx + radius * 1.52f, cy, dp(2.6f + voice * 2f), paint);
        canvas.drawCircle(cx - radius * 1.52f, cy, dp(1.8f), paint);
        canvas.restore();

        // Water-like translucent shell.
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new RadialGradient(
                cx - radius * 0.38f, cy - radius * 0.48f, radius * 1.85f,
                new int[]{0xE6FFFFFF, 0xB66FA9C5, 0xA75E79B7, 0xE90A1427},
                new float[]{0f, 0.22f, 0.68f, 1f},
                Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, radius, paint);
        paint.setShader(null);

        // A moving liquid surface inside the glass sphere.
        orbClipPath.reset();
        orbClipPath.addCircle(cx, cy, radius * 0.985f, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(orbClipPath);
        float phase = (float) (rotation * Math.PI / 180.0);
        float surface = cy + radius * (0.28f - voice * 0.22f);
        float amplitude = radius * (0.025f + voice * 0.12f);
        liquidPath.reset();
        liquidPath.moveTo(cx - radius, cy + radius);
        liquidPath.lineTo(cx - radius, surface);
        liquidPath.cubicTo(cx - radius * 0.55f, surface - amplitude,
                cx + radius * 0.18f, surface + amplitude * 0.85f,
                cx + radius, surface - amplitude * 0.45f);
        liquidPath.lineTo(cx + radius, cy + radius);
        liquidPath.close();
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(cx, surface - radius * 0.1f,
                cx, cy + radius, new int[]{
                alpha(0xFF8DE9E1, 28 + (int) (voice * 66)),
                alpha(0xFF77B9FF, 42 + (int) (voice * 72)),
                alpha(0xFFB88AFF, 52 + (int) (voice * 58))
        }, null, Shader.TileMode.CLAMP));
        canvas.drawPath(liquidPath, paint);
        paint.setShader(null);

        ripplePath.reset();
        float rippleY = surface + radius * 0.13f;
        ripplePath.moveTo(cx - radius * 0.86f, rippleY);
        ripplePath.cubicTo(cx - radius * 0.42f,
                rippleY - amplitude * 0.72f,
                cx + radius * 0.34f,
                rippleY + amplitude * 0.55f,
                cx + radius * 0.86f, rippleY - amplitude * 0.28f);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(dp(1.4f + voice * 1.1f));
        paint.setColor(alpha(0xFFFFFFFF, 65 + (int) (voice * 95)));
        canvas.drawPath(ripplePath, paint);

        // Three subtle bubbles drift upward at different phases.
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(alpha(0xFFFFFFFF, 78 + (int) (voice * 72)));
        for (int i = 0; i < BUBBLE_X.length; i++) {
            float drift = (float) Math.sin(phase * 0.8f + i * 2.1f);
            float bx = cx + radius * (BUBBLE_X[i] + drift * 0.035f);
            float by = cy + radius * (BUBBLE_Y[i] - (0.04f + voice * 0.08f)
                    * (0.5f + 0.5f * (float) Math.sin(phase + i)));
            float bubbleRadius = dp(1.6f + (i * 0.45f) + voice * 1.1f);
            canvas.drawCircle(bx, by, bubbleRadius, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(0.75f));
            paint.setColor(alpha(0xFFFFFFFF, 95));
            canvas.drawCircle(bx, by, bubbleRadius, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(alpha(0xFFFFFFFF, 78 + (int) (voice * 72)));
        }
        canvas.restore();

        // Rainbow ring: rotates and expands subtly with incoming speech.
        canvas.save();
        canvas.rotate(rotation * 0.42f, cx, cy);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(2.4f + voice * 4.0f));
        paint.setShader(new SweepGradient(cx, cy, RAINBOW, null));
        paint.setAlpha(state == LISTENING ? (int) (175 + voice * 80) : 158);
        canvas.drawCircle(cx, cy, radius + dp(4f + voice * 3f), paint);
        paint.setShader(null);
        canvas.restore();

        // A fine glass highlight around the edge.
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1.0f));
        paint.setShader(new LinearGradient(cx - radius, cy - radius,
                cx + radius, cy + radius,
                new int[]{0xDFFFFFFF, alpha(color, 170), 0x6684A8C8, 0xBFFFFFFF},
                null, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, radius, paint);
        paint.setShader(null);

        // Fluid inner glow that follows the microphone energy.
        float waveRadius = radius * (0.84f + voice * 0.14f + pulse * 0.03f);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new RadialGradient(
                cx - radius * 0.23f + (float) Math.sin(rotation * Math.PI / 180) * radius * 0.06f,
                cy - radius * 0.28f,
                waveRadius,
                new int[]{alpha(0xFFFFFFFF, 112), alpha(0xFF8EEBE4, 68),
                        alpha(0xFFB99AFF, 48), 0x00305B86},
                null, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, radius * 0.98f, paint);
        paint.setShader(null);

        // Curved water reflection.
        reflectionPath.reset();
        reflectionPath.moveTo(cx - radius * 0.56f, cy - radius * 0.31f);
        reflectionPath.cubicTo(cx - radius * 0.42f, cy - radius * 0.88f,
                cx + radius * 0.16f, cy - radius * 0.91f,
                cx + radius * 0.47f, cy - radius * 0.45f);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(dp(2.6f));
        paint.setColor(0xAFFFFFFF);
        canvas.drawPath(reflectionPath, paint);

        // Small moving bubbles / specular dots.
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x99FFFFFF);
        canvas.drawCircle(cx - radius * 0.52f, cy + radius * 0.25f,
                dp(2.4f + pulse * 1.5f), paint);
        canvas.drawCircle(cx + radius * 0.42f, cy - radius * 0.18f,
                dp(1.5f + voice * 2.2f), paint);

        // Monogram, softly lit from behind.
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new RadialGradient(cx, cy, radius * 0.72f,
                new int[]{alpha(color, 60), 0x00223852},
                null, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, radius * 0.7f, paint);
        paint.setShader(null);
        paint.setColor(Color.WHITE);
        paint.setTypeface(Typeface.create("sans-serif-rounded", Typeface.BOLD));
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(radius * 0.82f);
        Paint.FontMetrics fm = paint.getFontMetrics();
        float baseline = cy - (fm.ascent + fm.descent) * 0.5f;
        canvas.drawText("N", cx, baseline, paint);

        // State jewel.
        paint.setColor(state == ERROR ? 0xFFFF8293 : color);
        paint.setStyle(Paint.Style.FILL);
        canvas.drawCircle(cx + radius * 0.48f, cy + radius * 0.53f,
                dp(4.2f + voice * 2.5f), paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1.15f));
        paint.setColor(0xBFFFFFFF);
        canvas.drawCircle(cx + radius * 0.48f, cy + radius * 0.53f,
                dp(4.2f + voice * 2.5f), paint);
    }

    @Override
    protected void onDetachedFromWindow() {
        if (pulseAnimator != null) {
            pulseAnimator.cancel();
            pulseAnimator = null;
        }
        if (rotationAnimator != null) {
            rotationAnimator.cancel();
            rotationAnimator = null;
        }
        super.onDetachedFromWindow();
    }
}
