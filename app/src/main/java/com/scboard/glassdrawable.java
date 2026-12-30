package com.scboard;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

final class GlassDrawable extends Drawable {
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint img = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint scrim = new Paint();
    private final Path clip = new Path();
    private final Rect src = new Rect();
    private final RectF rr = new RectF();
    private final float radius, density;
    private Skin skin;
    private Bitmap wall;
    private LinearGradient bg, sheen, scrimSh;

    GlassDrawable(Skin skin, Bitmap wall, float radius, float density) {
        this.skin = skin;
        this.wall = wall;
        this.radius = radius;
        this.density = density;
    }

    private Motion motion;

    void motion(android.content.Context c, java.io.File file) {
        stop();
        motion = file == null ? null : new Motion(c, file, this::invalidateSelf);
        invalidateSelf();
    }

    void stop() {
        if (motion != null) motion.stop();
    }

    boolean loading() {
        return wall != null && motion != null && motion.loading();
    }

    void set(Skin s, Bitmap w) {
        skin = s;
        wall = w;
        build();
        invalidateSelf();
    }

    @Override
    protected void onBoundsChange(Rect b) {
        build();
    }

    private void build() {
        Rect b = getBounds();
        if (b.isEmpty() || skin == null) return;
        float w = b.width(), h = b.height();
        clip.reset();
        rr.set(b.left, b.top, b.right, b.bottom);
        clip.addRoundRect(rr, radius, radius, Path.Direction.CW);
        bg = new LinearGradient(0, b.top, 0, b.bottom, skin.p.top, skin.p.bottom, Shader.TileMode.CLAMP);
        sheen = new LinearGradient(0, b.top, 0, b.top + density * 70f, 0x00FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP);
        boolean white = skin.p.name.equals("Pure White");
        scrimSh = new LinearGradient(0, b.top, 0, b.bottom, white ? 0x66FFFFFF : 0x70000000, white ? 0x99FFFFFF : 0xA0000000, Shader.TileMode.CLAMP);
    }

    java.util.function.IntSupplier extra;
    int see = 255;
    boolean spinner;
    private boolean liquid = true;

    void setLiquid(boolean on) {
        liquid = on;
        invalidateSelf();
    }

    @Override
    public void draw(Canvas c) {
        Rect b = getBounds();
        if (b.isEmpty() || skin == null || bg == null) return;
        int tone = see;
        c.save();
        c.clipPath(clip);
        boolean waits = spinner && loading();
        if (skin.black) {
            fill.setShader(null);
            fill.setColor(tone << 24 | 0x2B2B2B);
            c.drawRect(b, fill);
        } else if (wall != null) {
            if (spinner && motion != null) {
                fill.setColor(tone << 24);
                fill.setShader(bg);
                c.drawRect(b, fill);
            }
            int above = extra == null ? 0 : Math.max(0, Math.min(b.height() / 2, extra.getAsInt()));
            Rect area = new Rect(b.left, b.top + above, b.right, b.bottom);
            picture(c, area, tone);
            if (above > 0) {
                c.save();
                c.clipRect(b.left, b.top, b.right, area.top);
                c.scale(1f, -1f, 0f, area.top);
                picture(c, area, tone);
                c.restore();
            }
            if (!waits) {
                scrim.setShader(scrimSh);
                scrim.setAlpha(tone);
                c.drawRect(b, scrim);
            }
        } else {
            fill.setColor((tone << 24));
            fill.setShader(bg);
            c.drawRect(b, fill);
        }
        if (liquid && radius > 0f) {
            fill.setColor(0xFF000000);
            fill.setShader(sheen);
            c.drawRect(b.left, b.top, b.right, b.top + density * 70f, fill);
            fill.setShader(null);
        }
        c.restore();
        if (spinner && loading()) {
            Spin.draw(c, b.exactCenterX(), b.exactCenterY(), density);
            scheduleSelf(this::invalidateSelf, android.os.SystemClock.uptimeMillis() + 16);
        }
    }

    private void picture(Canvas c, Rect b, int tone) {
        c.save();
        c.clipRect(b);
        if (motion == null || motion.broken() || !spinner && !motion.covering()) {
            float s = Math.max(b.width() / (float) wall.getWidth(), b.height() / (float) wall.getHeight());
            int sw = (int) (b.width() / s), sh = (int) (b.height() / s);
            int x = (wall.getWidth() - sw) / 2, y = (wall.getHeight() - sh) / 2;
            src.set(x, y, x + sw, y + sh);
            img.setAlpha(tone);
            c.drawBitmap(wall, src, b, img);
        }
        if (motion != null) motion.draw(c, b, tone);
        c.restore();
    }

    @Override
    public void setAlpha(int alpha) {
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
