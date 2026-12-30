package com.scboard;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
final class LensCard extends Drawable {
    private final float d, round;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private int alpha = 255;
    LensCard(Context c, float radius) {
        d = c.getResources().getDisplayMetrics().density;
        round = radius * d;
    }
    @Override
    public void draw(Canvas c) {
        r.set(getBounds());
        if (r.isEmpty()) return;
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF101114);
        p.setAlpha(alpha);
        c.drawRoundRect(r, round, round, p);
        r.inset(d * 0.5f, d * 0.5f);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(d);
        p.setColor(0xFF2A2C31);
        p.setAlpha(alpha);
        c.drawRoundRect(r, round, round, p);
    }
    @Override
    public void setAlpha(int value) {
        alpha = value;
        invalidateSelf();
    }
    @Override
    public void setColorFilter(ColorFilter filter) {
        p.setColorFilter(filter);
    }
    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
