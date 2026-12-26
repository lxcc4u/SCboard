package com.scboard;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;

final class ThemeWave extends View {
    private final Bitmap before;
    private final float x, y;
    private final int color;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path hole = new Path();
    private float t;

    private ThemeWave(Context c, Bitmap before, float x, float y, int color) {
        super(c);
        this.before = before;
        this.x = x;
        this.y = y;
        this.color = color;
    }

    static void play(Activity a, Bitmap before, float x, float y, int color) {
        if (before == null) return;
        ViewGroup decor = (ViewGroup) a.getWindow().getDecorView();
        ThemeWave wave = new ThemeWave(a, before, x, y, color);
        decor.addView(wave, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        wave.run(wave::invalidate, () -> decor.removeView(wave));
    }

    static ThemeWave over(Context c, Bitmap before, float x, float y, int color) {
        return new ThemeWave(c, before, x, y, color);
    }

    void run(Runnable frame, Runnable end) {
        ValueAnimator run = ValueAnimator.ofFloat(0f, 1f);
        run.setDuration(1000);
        run.setInterpolator(new PathInterpolator(0.45f, 0f, 0.2f, 1f));
        run.addUpdateListener(v -> {
            t = (float) v.getAnimatedValue();
            frame.run();
        });
        run.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                end.run();
            }
        });
        run.start();
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        return true;
    }

    private float radius(float w, float h) {
        float d = getResources().getDisplayMetrics().density;
        float far = (float) Math.hypot(Math.max(x, w - x), Math.max(y, h - y));
        return (far + d * 40f) * t;
    }

    Path circle(float w, float h) {
        hole.reset();
        hole.addCircle(x, y, radius(w, h), Path.Direction.CW);
        return hole;
    }

    @Override
    protected void onDraw(Canvas c) {
        render(c, getWidth(), getHeight());
    }

    void render(Canvas c, float w, float h) {
        float d = getResources().getDisplayMetrics().density;
        float r = radius(w, h);
        circle(w, h);
        c.save();
        c.clipOutPath(hole);
        c.drawBitmap(before, 0, 0, null);
        c.restore();
        float fade = Math.min(1f, (1f - t) * 4f);
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(color);
        paint.setAlpha((int) (255 * fade));
        paint.setStrokeWidth(d * 4f);
        c.drawCircle(x, y, r, paint);
        paint.setStrokeWidth(d * 1.5f);
        c.drawCircle(x, y, Math.max(0f, r - d * 14f), paint);
    }
}
