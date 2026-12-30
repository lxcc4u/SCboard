package com.scboard;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.view.View;

final class ThemePreview extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Skin look;
    private final boolean on;

    ThemePreview(Context c, int theme, boolean on) {
        super(c);
        this.look = new Skin(c, theme, false);
        this.on = on;
        setClickable(true);
        Ui.press(this);
    }

    private void box(Canvas c, float l, float t, float r, float b, float rad, int color) {
        p.setColor(color);
        c.drawRoundRect(l, t, r, b, rad, rad, p);
    }

    @Override
    protected void onDraw(Canvas c) {
        float d = getResources().getDisplayMetrics().density;
        float w = getWidth() - d * 4f, top = d * 4f, h = getHeight() - top;
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(0, top, 0, top + h, look.black ? 0xFF2B2B2B : look.p.top, look.black ? 0xFF2B2B2B : look.p.bottom, Shader.TileMode.CLAMP));
        c.drawRoundRect(0, top, w, top + h, d * 7f, d * 7f, p);
        p.setShader(null);
        float pad = d * 4f, unit = (w - pad * 2f) / 6f, row = (h - pad * 2f) / 4f;
        int[] counts = {6, 5, 6};
        for (int r = 0; r < 3; r++) {
            float x = pad + (6 - counts[r]) * unit / 2f, y = top + pad + r * row;
            for (int i = 0; i < counts[r]; i++) box(c, x + i * unit + d * 0.6f, y + d * 0.6f, x + (i + 1) * unit - d * 0.6f, y + row - d * 0.6f, d * 1.5f, look.keyTop);
        }
        float y = top + pad + row * 3f;
        box(c, pad + unit, y + d * 0.6f, pad + unit * 4.4f, y + row - d * 0.2f, d * 1.5f, look.keyTop);
        box(c, pad + unit * 4.8f, y + d * 0.6f, w - pad, y + row - d * 0.2f, d * 1.5f, look.black ? look.fnTop : look.accent);
        if (on) {
            float r = d * 6.5f, cx = getWidth() - r, cy = r;
            p.setColor(look.mark);
            c.drawCircle(cx, cy, r, p);
            p.setColor(look.onAccent);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(d * 1.5f);
            p.setStrokeCap(Paint.Cap.ROUND);
            c.drawLine(cx - r * 0.45f, cy, cx - r * 0.1f, cy + r * 0.33f, p);
            c.drawLine(cx - r * 0.1f, cy + r * 0.33f, cx + r * 0.45f, cy - r * 0.3f, p);
        }
    }
}
