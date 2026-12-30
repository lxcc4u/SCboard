package com.scboard;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;

final class Tabs extends View {
    private final Skin skin;
    private final String[] names;
    private final java.util.function.IntConsumer pick;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int now;
    private float at;
    private android.animation.ValueAnimator glide;

    Tabs(Context c, Skin skin, String first, String second, int selected, java.util.function.IntConsumer pick) {
        super(c);
        paint.setTypeface(Fonts.get(c));
        this.skin = skin;
        this.pick = pick;
        names = new String[]{first, second};
        now = selected;
        at = selected;
        setClickable(true);
        setContentDescription(names[now]);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_UP) {
            int next = e.getX() < getWidth() / 2f ? 0 : 1;
            if (next != now) {
                now = next;
                setContentDescription(names[now]);
                if (glide != null) glide.cancel();
                glide = android.animation.ValueAnimator.ofFloat(at, now);
                glide.setDuration(260);
                glide.setInterpolator(new android.view.animation.DecelerateInterpolator(2f));
                glide.addUpdateListener(a -> {
                    at = (float) a.getAnimatedValue();
                    invalidate();
                });
                glide.start();
                pick.accept(now);
            }
            performClick();
        }
        return true;
    }

    @Override
    protected void onDraw(Canvas c) {
        float d = getResources().getDisplayMetrics().density;
        float w = getWidth(), h = getHeight(), gap = d * 4f, half = (w - gap * 2f) / 2f;
        paint.setColor(skin.text & 0x00FFFFFF | 0x14000000);
        c.drawRoundRect(0, 0, w, h, h / 2f, h / 2f, paint);
        paint.setColor(skin.mark);
        float left = gap + half * at;
        c.drawRoundRect(left, gap, left + half, h - gap, h / 2f, h / 2f, paint);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(d * 14f);
        paint.setFakeBoldText(true);
        for (int i = 0; i < 2; i++) {
            paint.setColor(i == now ? skin.onAccent : skin.sub);
            c.drawText(names[i], gap + half * (i + 0.5f), h / 2f - (paint.ascent() + paint.descent()) / 2f, paint);
        }
    }
}
