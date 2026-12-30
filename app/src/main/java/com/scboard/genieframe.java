package com.scboard;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;
import android.widget.FrameLayout;

final class GenieFrame extends FrameLayout {
    private static final int COLS = 24, ROWS = 48;
    private final float[] verts = new float[(COLS + 1) * (ROWS + 1) * 2];
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private Bitmap shot, old;
    private ThemeWave ripple;
    private float t, aimX, aimY, flowing = -1f, fromLeft, fromTop, fromWidth, fromHeight;
    private boolean veiled, stale;
    private long shotAt;
    private java.util.function.Consumer<Boolean> busy;
    private android.view.Choreographer.FrameCallback running;

    GenieFrame(Context c) {
        super(c);
        setWillNotDraw(false);
    }

    private float pullX, pullY, headX, headY, headSpeedX, headSpeedY, midX, midY, midSpeedX, midSpeedY;
    private boolean jelly, ticking;
    private long lastFrame;
    private final android.view.Choreographer.FrameCallback wave = this::waveStep;

    void wobble(float dx, float dy) {
        if (t > 0f || flowing >= 0f || veiled || getWidth() <= 0) return;
        float most = 44f * getResources().getDisplayMetrics().density;
        pullX = Math.max(-most, Math.min(most, pullX - dx));
        pullY = Math.max(-most * 0.6f, Math.min(most * 0.6f, pullY - dy * 0.75f));
        if (jelly) return;
        jelly = true;
        lastFrame = 0L;
        shot = null;
        if (busy != null) busy.accept(true);
        invalidate();
        android.view.Choreographer.getInstance().postFrameCallback(wave);
    }

    private void waveStep(long now) {
        if (!jelly) return;
        float dt = lastFrame == 0L ? 1f / 60f : Math.min(1f / 30f, (now - lastFrame) / 1e9f);
        lastFrame = now;
        while (dt > 0f) {
            float h = Math.min(dt, 1f / 240f);
            dt -= h;
            float fade = (float) Math.exp(-h * 11f);
            pullX *= fade;
            pullY *= fade;
            headSpeedX += ((pullX - headX) * 230f - headSpeedX * 23f) * h;
            headSpeedY += ((pullY - headY) * 260f - headSpeedY * 25f) * h;
            headX += headSpeedX * h;
            headY += headSpeedY * h;
            midSpeedX += ((headX - midX) * 420f - midSpeedX * 29f) * h;
            midSpeedY += ((headY - midY) * 460f - midSpeedY * 31f) * h;
            midX += midSpeedX * h;
            midY += midSpeedY * h;
        }
        float motion = Math.abs(headX) + Math.abs(headY) + Math.abs(midX) + Math.abs(midY)
            + Math.abs(pullX) + Math.abs(pullY);
        float speed = Math.abs(headSpeedX) + Math.abs(headSpeedY) + Math.abs(midSpeedX) + Math.abs(midSpeedY);
        if (motion < 1.5f && speed < 24f) {
            calm();
            return;
        }
        invalidate();
        android.view.Choreographer.getInstance().postFrameCallback(wave);
    }

    private void calm() {
        if (!jelly) return;
        jelly = false;
        android.view.Choreographer.getInstance().removeFrameCallback(wave);
        pullX = pullY = headX = headY = headSpeedX = headSpeedY = 0f;
        midX = midY = midSpeedX = midSpeedY = 0f;
        shot = null;
        if (busy != null) busy.accept(false);
        invalidate();
    }

    @Override
    public void invalidateDrawable(android.graphics.drawable.Drawable drawable) {
        if (drawable == getBackground()) stale = true;
        super.invalidateDrawable(drawable);
    }

    @Override
    protected void dispatchDraw(Canvas c) {
        super.dispatchDraw(c);
        if (!(getBackground() instanceof GlassDrawable) || !((GlassDrawable) getBackground()).loading()) return;
        Spin.draw(c, getWidth() / 2f, getHeight() / 2f, getResources().getDisplayMetrics().density);
        if (ticking) return;
        ticking = true;
        postDelayed(() -> {
            ticking = false;
            stale = true;
            invalidate();
        }, 16);
    }

    @Override
    protected void onDetachedFromWindow() {
        calm();
        super.onDetachedFromWindow();
    }

    private void drawJelly(Canvas c) {
        float w = shot.getWidth(), h = shot.getHeight();
        float stretch = Math.max(-0.12f, Math.min(0.12f, -headY / h));
        int i = 0;
        for (int row = 0; row <= ROWS; row++) {
            float v = row / (float) ROWS;
            float up = 1f - v;
            float tip = up * up;
            float belly = 4f * v * up;
            float shiftX = headX * tip + midX * belly * 0.75f;
            float shiftY = headY * tip + midY * belly * 0.55f;
            float width = w * (1f - stretch * (float) Math.sin(Math.PI * (0.15f + 0.7f * v)) * 0.7f);
            for (int col = 0; col <= COLS; col++) {
                float u = col / (float) COLS;
                float side = 4f * (u - 0.5f) * (u - 0.5f);
                verts[i++] = w / 2f + (u - 0.5f) * width + shiftX;
                verts[i++] = v * h + shiftY + headY * side * tip * 0.25f;
            }
        }
        paint.setAlpha(255);
        c.drawBitmapMesh(shot, COLS, ROWS, verts, 0, null, 0, paint);
    }

    void follow(java.util.function.Consumer<Boolean> listener) {
        busy = listener;
    }

    float progress() {
        return t;
    }

    void aim(float x, float y) {
        aimX = x;
        aimY = y;
    }

    void veil(boolean on) {
        veiled = on;
        invalidate();
    }

    boolean veiled() {
        return veiled;
    }

    void sweep(Bitmap before, float x, float y, int color) {
        if (before == null) return;
        ThemeWave next = ThemeWave.over(getContext(), before, x, y, color);
        ripple = next;
        next.run(this::invalidate, () -> {
            if (ripple != next) return;
            ripple = null;
            invalidate();
        });
        invalidate();
    }

    static Bitmap capture(View v) {
        try {
            android.graphics.Picture picture = new android.graphics.Picture();
            Canvas c = picture.beginRecording(v.getWidth(), v.getHeight());
            if (v instanceof GenieFrame) ((GenieFrame) v).plain(c);
            else v.draw(c);
            picture.endRecording();
            return Bitmap.createBitmap(picture);
        } catch (RuntimeException | OutOfMemoryError e) {
            return null;
        }
    }

    private void plain(Canvas c) {
        super.draw(c);
    }

    private boolean refresh() {
        if (getWidth() <= 0 || getHeight() <= 0) return false;
        long now = android.os.SystemClock.uptimeMillis();
        boolean resized = shot == null || shot.getWidth() != getWidth() || shot.getHeight() != getHeight();
        if (!resized && t > 0f) return true;
        if (resized || stale && now - shotAt >= 30) {
            Bitmap next = capture(this);
            if (next == null) return shot != null;
            shot = next;
            stale = false;
            shotAt = now;
        }
        return true;
    }

    @Override
    public void onDescendantInvalidated(View child, View target) {
        stale = true;
        super.onDescendantInvalidated(child, target);
        if (shot != null) invalidate();
    }

    void setGenie(float value) {
        if (value > 0f) calm();
        if (value <= 0f || getWidth() <= 0 || getHeight() <= 0) {
            release();
            return;
        }
        if (!refresh()) {
            veiled = false;
            setAlpha(1f - value);
            return;
        }
        t = Math.min(1f, value);
        if (busy != null) busy.accept(true);
        invalidate();
    }

    void play(float from, float to, long ms, final Runnable end) {
        stop();
        setAlpha(1f);
        setGenie(from);
        veiled = false;
        invalidate();
        run(from, to, ms, this::setGenie, end);
    }

    void flow(Bitmap before, float left, float top, float width, float height, long ms, Runnable end) {
        stop();
        calm();
        old = before;
        fromLeft = left;
        fromTop = top;
        fromWidth = width;
        fromHeight = height;
        flowing = 0f;
        veiled = false;
        setAlpha(1f);
        invalidate();
        run(0f, 1f, ms, value -> {
            flowing = value;
            invalidate();
        }, end);
    }

    void endFlow() {
        if (flowing < 0f) return;
        flowing = -1f;
        old = null;
        shot = null;
        invalidate();
    }

    private void run(final float from, final float to, final long ms, final java.util.function.Consumer<Float> step, final Runnable end) {
        running = new android.view.Choreographer.FrameCallback() {
            private long last;
            private float done;

            @Override
            public void doFrame(long now) {
                if (running != this) return;
                if (last != 0L) done += Math.min(now - last, 32000000L) / 1000000f / Math.max(1L, ms);
                last = now;
                float part = Math.min(1f, done);
                step.accept(from + (to - from) * part);
                if (running != this) return;
                if (part < 1f) {
                    android.view.Choreographer.getInstance().postFrameCallback(this);
                    return;
                }
                running = null;
                end.run();
            }
        };
        android.view.Choreographer.getInstance().postFrameCallback(running);
    }

    void stop() {
        android.view.Choreographer.FrameCallback a = running;
        running = null;
        if (a != null) android.view.Choreographer.getInstance().removeFrameCallback(a);
    }

    void release() {
        t = 0f;
        if (flowing < 0f) shot = null;
        if (busy != null) busy.accept(false);
        invalidate();
    }

    private static float smooth(float x) {
        float v = Math.max(0f, Math.min(1f, x));
        return v * v * (3f - 2f * v);
    }

    @Override
    public void draw(Canvas c) {
        if (flowing >= 0f) {
            drawFlow(c);
            return;
        }
        if (t <= 0f) {
            if (veiled) return;
            if (jelly && refresh()) drawJelly(c);
            else if (ripple != null) {
                c.save();
                c.clipPath(ripple.circle(getWidth(), getHeight()));
                super.draw(c);
                c.restore();
                ripple.render(c, getWidth(), getHeight());
            } else super.draw(c);
            return;
        }
        if (!refresh()) return;
        float w = shot.getWidth(), h = shot.getHeight();
        float bend = smooth(t / 0.45f);
        float slide = smooth((t - 0.28f) / 0.72f);
        int i = 0;
        for (int row = 0; row <= ROWS; row++) {
            float top = h * row / ROWS;
            float y = top + (aimY - top) * slide;
            float near = (float) Math.pow(smooth(y / Math.max(1f, aimY)), 1.3);
            float f = bend * (0.14f + 0.86f * near);
            float left = aimX * f;
            float right = w + (aimX - w) * f;
            for (int col = 0; col <= COLS; col++) {
                verts[i++] = left + (right - left) * col / COLS;
                verts[i++] = y;
            }
        }
        paint.setAlpha((int) (255 * (1f - smooth((t - 0.9f) / 0.1f))));
        c.drawBitmapMesh(shot, COLS, ROWS, verts, 0, null, 0, paint);
    }

    private void drawFlow(Canvas c) {
        if (!refresh()) {
            super.draw(c);
            return;
        }
        float w = shot.getWidth(), h = shot.getHeight();
        boolean down = fromTop + fromHeight / 2f < h / 2f;
        int i = 0;
        for (int row = 0; row <= ROWS; row++) {
            float v = row / (float) ROWS;
            float lead = down ? 1f - v : v;
            float move = smooth((flowing - 0.34f * lead) / 0.66f);
            float pinch = 1f - 0.34f * (float) Math.sin(Math.PI * move) * (down ? 1f - v * 0.5f : 0.5f + v * 0.5f);
            float left = fromLeft * (1f - move);
            float width = fromWidth + (w - fromWidth) * move;
            float middle = left + width / 2f;
            float y = (fromTop + v * fromHeight) * (1f - move) + v * h * move;
            for (int col = 0; col <= COLS; col++) {
                verts[i++] = middle + width * pinch * (col / (float) COLS - 0.5f);
                verts[i++] = y;
            }
        }
        if (old != null) {
            paint.setAlpha((int) (255 * (1f - smooth((flowing - 0.55f) / 0.35f))));
            c.drawBitmapMesh(old, COLS, ROWS, verts, 0, null, 0, paint);
        }
        paint.setAlpha((int) (255 * smooth((flowing - 0.2f) / 0.5f)));
        c.drawBitmapMesh(shot, COLS, ROWS, verts, 0, null, 0, paint);
    }
}
