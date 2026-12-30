package com.scboard;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.View;

final class Spin extends View {
    Spin(Context c, Skin s) {
        super(c);
        tint(s);
    }

    private static int color = 0xFFFFFFFF;

    static void tint(Skin s) {
        float back = s.wall ? 0.05f : android.graphics.Color.luminance(s.p.top);
        float mark = android.graphics.Color.luminance(s.mark);
        float ratio = (Math.max(back, mark) + 0.05f) / (Math.min(back, mark) + 0.05f);
        color = ratio >= 2f ? s.mark : s.text;
    }

    static void draw(Canvas c, float cx, float cy, float density) {
        draw(c, cx, cy, density, density * 13f);
    }

    private static void draw(Canvas c, float cx, float cy, float density, float r) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.min(density * 3f, r / 4f));
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(color);
        long now = SystemClock.uptimeMillis();
        float turn = now % 900 * 0.4f;
        float sweep = 70f + 150f * (float) Math.abs(Math.sin(now % 1400 / 1400f * Math.PI));
        c.drawArc(cx - r, cy - r, cx + r, cy + r, turn, sweep, false, p);
    }

    @Override
    protected void onDraw(Canvas c) {
        float d = getResources().getDisplayMetrics().density;
        draw(c, getWidth() / 2f, getHeight() / 2f, d, Math.min(d * 13f, Math.min(getWidth(), getHeight()) * 0.4f));
        postInvalidateOnAnimation();
    }
}
