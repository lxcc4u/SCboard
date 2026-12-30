package com.scboard;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Picture;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;
import android.widget.ImageView;

final class Fade {
    private static PathInterpolator ease() {
        return new PathInterpolator(0.16f, 1f, 0.3f, 1f);
    }

    static void enter(View v, long delay) {
        v.animate().cancel();
        v.setAlpha(0f);
        v.setScaleX(1.03f);
        v.setScaleY(1.03f);
        v.animate().alpha(1f).scaleX(1f).scaleY(1f).setStartDelay(delay).setDuration(450).setInterpolator(ease()).start();
        blur(v, 1f, 0f, delay, 450);
    }

    static void after(View v, Runnable end) {
        v.animate().cancel();
        v.setAlpha(0f);
        v.postOnAnimation(() -> v.postOnAnimation(() -> {
            enter(v, 0);
            v.postDelayed(end, 450);
        }));
    }

    static void leave(View v, Runnable end) {
        v.animate().cancel();
        v.animate().alpha(0f).scaleX(0.94f).scaleY(0.94f).setStartDelay(0).setDuration(500).setInterpolator(ease()).withEndAction(end).start();
        blur(v, 0f, 1f);
    }

    static void back(View v) {
        v.animate().cancel();
        v.animate().alpha(1f).scaleX(1f).scaleY(1f).setStartDelay(0).setDuration(500).setInterpolator(ease()).start();
        blur(v, 1f, 0f);
    }

    private static final java.util.WeakHashMap<View, android.animation.ValueAnimator> running = new java.util.WeakHashMap<>();

    private static void blur(View v, float from, float to) {
        blur(v, from, to, 0, 500);
    }

    static void blur(View v, float from, float to, long delay, long time) {
        if (android.os.Build.VERSION.SDK_INT < 31) return;
        android.animation.ValueAnimator old = running.remove(v);
        if (old != null) old.cancel();
        android.animation.ValueAnimator run = android.animation.ValueAnimator.ofFloat(from, to);
        run.setStartDelay(delay);
        run.setDuration(time);
        run.setInterpolator(ease());
        run.addUpdateListener(a -> {
            float r = (float) a.getAnimatedValue() * Ui.dp(v.getContext(), 6);
            v.setRenderEffect(r < 0.5f ? null : android.graphics.RenderEffect.createBlurEffect(r, r, android.graphics.Shader.TileMode.CLAMP));
        });
        running.put(v, run);
        run.start();
    }

    static void cross(View target, Runnable change) {
        ViewGroup host = (ViewGroup) target.getParent();
        Bitmap before = null;
        if (target.getWidth() > 0 && target.getHeight() > 0) {
            try {
                Picture picture = new Picture();
                Canvas c = picture.beginRecording(target.getWidth(), target.getHeight());
                c.translate(-target.getScrollX(), -target.getScrollY());
                target.draw(c);
                picture.endRecording();
                before = Bitmap.createBitmap(picture);
            } catch (RuntimeException | OutOfMemoryError ignored) {
            }
        }
        change.run();
        if (before != null) {
            ImageView old = new ImageView(target.getContext());
            old.setImageBitmap(before);
            old.setTranslationX(target.getLeft());
            old.setTranslationY(target.getTop());
            host.addView(old, host.indexOfChild(target) + 1, new ViewGroup.LayoutParams(before.getWidth(), before.getHeight()));
            leave(old, () -> host.removeView(old));
        }
        enter(target, 0);
    }
}
