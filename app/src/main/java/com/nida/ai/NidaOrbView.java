package com.nida.ai;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;

/** Small animated NIDA bubble shown above other apps while the assistant is enabled. */
public class NidaOrbView extends View {
    public static final int READY = 0;
    public static final int LISTENING = 1;
    public static final int WORKING = 2;
    public static final int ERROR = 3;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;
    private int state = READY;
    private float pulse = 0.35f;
    private ValueAnimator animator;

    public NidaOrbView(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        setContentDescription("NIDA is listening for Hey NIDA. Tap to manually arm a command. Drag to move.");
        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(1500);
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setRepeatMode(ValueAnimator.REVERSE);
        animator.setInterpolator(new AccelerateDecelerateInterpolator());
        animator.addUpdateListener(value -> {
            pulse = (float) value.getAnimatedValue();
            invalidate();
        });
        animator.start();
    }

    public void setState(int next) {
        state = next;
        switch (state) {
            case LISTENING: setContentDescription("NIDA is listening for your command."); break;
            case WORKING: setContentDescription("NIDA is processing your command."); break;
            case ERROR: setContentDescription("NIDA encountered an error. Tap to try again."); break;
            default: setContentDescription("NIDA is ready and listening for Hey NIDA. Drag to move.");
        }
        invalidate();
    }

    private int accent() {
        switch (state) {
            case LISTENING: return 0xFFFFC857;
            case WORKING: return 0xFF7DA8FF;
            case ERROR: return 0xFFFF6B78;
            default: return 0xFF48DCC8;
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        float cx = w * 0.5f;
        float cy = h * 0.5f;
        float radius = Math.min(w, h) * 0.40f;
        int color = accent();

        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new RadialGradient(cx, cy, radius * (1.75f + pulse * 0.10f),
                new int[]{withAlpha(color, (int) (45 + pulse * 25)), 0x00101828},
                null, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, radius * 1.75f, paint);
        paint.setShader(null);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.5f * density);
        paint.setColor(withAlpha(color, 120));
        canvas.drawCircle(cx, cy, radius + (2f + pulse * 2f) * density, paint);

        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new RadialGradient(cx - radius * 0.28f, cy - radius * 0.34f,
                radius * 1.7f,
                new int[]{0xFF435A7F, 0xFF16243D, 0xFF0A1222},
                new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, radius, paint);
        paint.setShader(null);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.2f * density);
        paint.setColor(withAlpha(color, 210));
        canvas.drawCircle(cx, cy, radius - 1f * density, paint);

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.WHITE);
        paint.setTypeface(Typeface.create("sans-serif-rounded", Typeface.BOLD));
        paint.setTextSize(25f * density);
        paint.setTextAlign(Paint.Align.CENTER);
        Paint.FontMetrics fm = paint.getFontMetrics();
        float baseline = cy - (fm.ascent + fm.descent) * 0.5f;
        canvas.drawText("N", cx, baseline, paint);

        paint.setColor(color);
        paint.setStyle(Paint.Style.FILL);
        canvas.drawCircle(cx + radius * 0.63f, cy + radius * 0.62f,
                4.3f * density, paint);
    }

    private int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((Math.max(0, Math.min(255, alpha)) & 0xFF) << 24);
    }

    @Override
    protected void onDetachedFromWindow() {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        super.onDetachedFromWindow();
    }
}
