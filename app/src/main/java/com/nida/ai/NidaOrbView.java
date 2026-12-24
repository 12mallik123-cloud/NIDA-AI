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
import android.graphics.Typeface;
import android.graphics.DashPathEffect;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;

/** Glossy animated NIDA orb with state-aware glow, orbital ring and breathing core. */
public class NidaOrbView extends View {
    public static final int READY = 0;
    public static final int LISTENING = 1;
    public static final int WORKING = 2;
    public static final int ERROR = 3;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;
    private int state = READY;
    private float pulse = 0.25f;
    private float rotation = 0f;
    private ValueAnimator pulseAnimator;
    private ValueAnimator rotationAnimator;

    public NidaOrbView(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        setContentDescription("NIDA is ready. It listens for Hey NIDA. Drag to move.");

        pulseAnimator = ValueAnimator.ofFloat(0f, 1f);
        pulseAnimator.setDuration(1700L);
        pulseAnimator.setRepeatCount(ValueAnimator.INFINITE);
        pulseAnimator.setRepeatMode(ValueAnimator.REVERSE);
        pulseAnimator.setInterpolator(new AccelerateDecelerateInterpolator());
        pulseAnimator.addUpdateListener(value -> {
            pulse = (float) value.getAnimatedValue();
            invalidate();
        });
        pulseAnimator.start();

        rotationAnimator = ValueAnimator.ofFloat(0f, 360f);
        rotationAnimator.setDuration(11000L);
        rotationAnimator.setRepeatCount(ValueAnimator.INFINITE);
        rotationAnimator.setInterpolator(new android.view.animation.LinearInterpolator());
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
                setContentDescription("NIDA is listening for your command.");
                break;
            case WORKING:
                setContentDescription("NIDA is processing your command.");
                break;
            case ERROR:
                setContentDescription("NIDA encountered an error.");
                break;
            default:
                setContentDescription("NIDA is ready and listening for Hey NIDA.");
        }
        invalidate();
    }

    private int accent() {
        switch (state) {
            case LISTENING: return 0xFFFFC85B;
            case WORKING: return 0xFF77AFFF;
            case ERROR: return 0xFFFF748A;
            default: return 0xFF52E0CF;
        }
    }

    private int alpha(int color, int value) {
        return (color & 0x00FFFFFF) | ((Math.max(0, Math.min(255, value)) & 0xFF) << 24);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        float size = Math.min(getWidth(), getHeight());
        if (size <= 0) return;
        float cx = getWidth() * 0.5f;
        float cy = getHeight() * 0.5f;
        float radius = size * 0.305f;
        int color = accent();

        // Soft ambient glow around the orb.
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new RadialGradient(cx, cy, radius * (2.15f + pulse * 0.12f),
                new int[]{alpha(color, (int) (54 + pulse * 36)), alpha(color, 15), 0x00101B2E},
                new float[]{0f, 0.42f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, radius * 2.15f, paint);
        paint.setShader(null);

        // Slow orbiting elliptical rings.
        canvas.save();
        canvas.rotate(rotation, cx, cy);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.15f * density);
        paint.setColor(alpha(color, 88));
        paint.setPathEffect(new DashPathEffect(new float[]{dp(4), dp(7)}, 0));
        canvas.drawOval(cx - radius * 1.55f, cy - radius * 0.78f,
                cx + radius * 1.55f, cy + radius * 0.78f, paint);
        paint.setPathEffect(null);
        paint.setStrokeWidth(1.5f * density);
        paint.setColor(alpha(color, 170));
        canvas.drawCircle(cx + radius * 1.40f, cy, 3.5f * density, paint);
        canvas.drawCircle(cx - radius * 1.40f, cy, 2.2f * density, paint);
        canvas.restore();

        // Outer glass shell.
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new RadialGradient(
                cx - radius * 0.38f, cy - radius * 0.47f, radius * 2.0f,
                new int[]{0xFF536F94, 0xFF263E60, 0xFF111D32},
                new float[]{0f, 0.42f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, radius, paint);
        paint.setShader(null);

        // Thin luminous rim.
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.7f * density);
        paint.setShader(new LinearGradient(
                cx - radius, cy - radius, cx + radius, cy + radius,
                new int[]{0xCCFFFFFF, alpha(color, 220), 0x447FA6D0},
                null, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, radius - 1f * density, paint);
        paint.setShader(null);

        // Internal glossy highlight.
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new RadialGradient(
                cx - radius * 0.34f, cy - radius * 0.54f, radius * 0.95f,
                new int[]{0x66FFFFFF, 0x22FFFFFF, 0x00FFFFFF},
                new float[]{0f, 0.34f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, radius * 0.97f, paint);
        paint.setShader(null);

        // Small curved reflection at the top-left.
        Path reflection = new Path();
        reflection.moveTo(cx - radius * 0.55f, cy - radius * 0.33f);
        reflection.cubicTo(cx - radius * 0.37f, cy - radius * 0.88f,
                cx + radius * 0.12f, cy - radius * 0.87f,
                cx + radius * 0.39f, cy - radius * 0.53f);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2.4f * density);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(0x77FFFFFF);
        canvas.drawPath(reflection, paint);

        // Inner audio halo / state ring.
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth((2.0f + pulse * 1.2f) * density);
        paint.setColor(alpha(color, (int) (140 + pulse * 75)));
        canvas.drawCircle(cx, cy, radius * (0.69f + pulse * 0.035f), paint);

        // Core.
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new RadialGradient(cx - radius * 0.10f, cy - radius * 0.16f,
                radius * 0.78f,
                new int[]{0xFF243C5D, 0xFF132640, 0xFF0B1729},
                new float[]{0f, 0.68f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, radius * 0.66f, paint);
        paint.setShader(null);

        // NIDA monogram.
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.WHITE);
        paint.setTypeface(Typeface.create("sans-serif-rounded", Typeface.BOLD));
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(radius * 0.82f);
        Paint.FontMetrics fm = paint.getFontMetrics();
        float baseline = cy - (fm.ascent + fm.descent) * 0.5f;
        canvas.drawText("N", cx, baseline, paint);

        // Tiny live-state indicator.
        paint.setColor(color);
        paint.setStyle(Paint.Style.FILL);
        canvas.drawCircle(cx + radius * 0.49f, cy + radius * 0.52f,
                radius * 0.085f, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.1f * density);
        paint.setColor(0xAAFFFFFF);
        canvas.drawCircle(cx + radius * 0.49f, cy + radius * 0.52f,
                radius * 0.085f, paint);
    }

    private float dp(float value) {
        return value * density;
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
