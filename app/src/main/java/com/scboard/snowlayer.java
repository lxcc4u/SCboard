package com.scboard;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.View;

final class SnowLayer extends View {
    private static final float[] ARMS = arms();
    private final Paint flake = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean on, dark;

    SnowLayer(Context c) {
        super(c);
    }

    void set(boolean on, boolean dark) {
        this.on = on;
        this.dark = dark;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        if (!on) return;
        float d = getResources().getDisplayMetrics().density;
        paint(c, flake, getWidth(), getHeight(), d, SystemClock.uptimeMillis() / 1000.0, dark);
        postInvalidateOnAnimation();
    }

    static void paint(Canvas c, Paint flake, float w, float h, float d, double t, boolean dark) {
        flake.setStyle(Paint.Style.STROKE);
        flake.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < 26; i++) {
            float r = d * (1.1f + (i % 4) * 0.55f);
            double fall = d * (24f + (i * 37 % 23));
            double span = h + r * 4f;
            float y = (float) ((t * fall + i * 0.754877 % 1.0 * span) % span) - r * 2f;
            float x = (float) ((i * 0.618034 + 0.07) % 1.0 * w + Math.sin(t * (0.6 + i % 5 * 0.13) + i) * d * 8f);
            float size = r * 1.9f, turn = (float) (t * 20 + i * 37) % 60f;
            flake.setStrokeWidth(Math.max(d * 0.7f, r * 0.4f) / size);
            if (!dark) {
                flake.setColor(0x44445577);
                drawFlake(c, flake, x, y + d * 0.8f, size, turn);
            }
            flake.setColor(((180 + i % 4 * 25) << 24) | 0xFFFFFF);
            drawFlake(c, flake, x, y, size, turn);
        }
    }

    private static void drawFlake(Canvas c, Paint flake, float x, float y, float size, float turn) {
        c.save();
        c.translate(x, y);
        c.rotate(turn);
        c.scale(size, size);
        c.drawLines(ARMS, flake);
        c.restore();
    }

    private static float[] arms() {
        float[] base = {0f, 0f, 0f, -1f, 0f, -0.55f, -0.28f, -0.82f, 0f, -0.55f, 0.28f, -0.82f};
        float[] out = new float[base.length * 6];
        for (int arm = 0; arm < 6; arm++) {
            float cos = (float) Math.cos(arm * Math.PI / 3), sin = (float) Math.sin(arm * Math.PI / 3);
            for (int i = 0; i < base.length; i += 2) {
                out[arm * base.length + i] = base[i] * cos - base[i + 1] * sin;
                out[arm * base.length + i + 1] = base[i] * sin + base[i + 1] * cos;
            }
        }
        return out;
    }
}
