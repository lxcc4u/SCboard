package com.scboard;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.View;

final class Spin extends View {
    private int own;

    Spin(Context c) {
        super(c);
    }

    Spin(Context c, int own) {
        super(c);
        this.own = own;
    }

    private static int color = 0xFFE6E8EE;

    static void tint(Skin s) {
        float back = s.wall ? 0.05f : android.graphics.Color.luminance(s.p.top);
        float mark = android.graphics.Color.luminance(s.mark);
        float ratio = (Math.max(back, mark) + 0.05f) / (Math.min(back, mark) + 0.05f);
        color = ratio >= 2f ? s.mark : s.text;
    }

    static void draw(Canvas c, float cx, float cy, float density) {
        draw(c, cx, cy, density, color);
    }

    private static void draw(Canvas c, float cx, float cy, float density, int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(density * 3f);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(color);
        long now = SystemClock.uptimeMillis();
        float turn = now % 900 * 0.4f;
        float sweep = 70f + 150f * (float) Math.abs(Math.sin(now % 1400 / 1400f * Math.PI));
        float r = density * 13f;
        c.drawArc(cx - r, cy - r, cx + r, cy + r, turn, sweep, false, p);
    }

    @Override
    protected void onDraw(Canvas c) {
        draw(c, getWidth() / 2f, getHeight() / 2f, getResources().getDisplayMetrics().density, own != 0 ? own : color);
        postInvalidateOnAnimation();
    }
}
