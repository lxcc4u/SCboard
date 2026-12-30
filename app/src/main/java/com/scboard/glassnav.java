package com.scboard;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.view.MotionEvent;
import android.view.View;
import java.util.function.IntConsumer;

final class GlassNav extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF bar = new RectF(), lens = new RectF();
    private final NavIcon[] icons = new NavIcon[3], lit = new NavIcon[3];
    private float at, lift;
    private boolean held, smooth = true;
    private ValueAnimator move;
    private Bitmap base, face;
    private Skin look;
    IntConsumer pick;

    GlassNav(Context c) {
        super(c);
        p.setTypeface(Fonts.get(c));
    }

    void show(Skin s, int tab, boolean anim) {
        smooth = anim;
        look = s;
        for (int i = 0; i < 3; i++) {
            icons[i] = new NavIcon(getContext(), i, 0xFF80848D);
            lit[i] = new NavIcon(getContext(), i, 0xFFFFFFFF);
        }
        if (!held) slide(tab);
        invalidate();
    }

    private void rise(float to) {
        if (move != null) move.cancel();
        if (!smooth) return;
        float from = at, low = lift;
        move = ValueAnimator.ofFloat(0f, 1f);
        move.setDuration(180);
        move.addUpdateListener(a -> {
            float t = (float) a.getAnimatedValue(), e = 1f - (1f - t) * (1f - t);
            at = from + (to - from) * e;
            lift = low + (1f - low) * e;
            invalidate();
        });
        move.start();
    }

    private void slide(int to) {
        if (move != null) move.cancel();
        float from = at, high = lift;
        if (!smooth || from == to && high == 0f) {
            at = to;
            lift = 0f;
            invalidate();
            return;
        }
        move = ValueAnimator.ofFloat(0f, 1f);
        move.setDuration(380);
        move.addUpdateListener(a -> {
            float t = (float) a.getAnimatedValue(), e = 1f - (1f - t) * (1f - t) * (1f - t);
            at = from + (to - from) * e;
            lift = Math.max(high * (1f - t), from == to ? 0f : (float) Math.sin(Math.PI * t));
            invalidate();
        });
        move.start();
    }

    @Override
    protected void onDraw(Canvas c) {
        if (icons[0] == null || getWidth() == 0) return;
        float d = getResources().getDisplayMetrics().density;
        float cell = getWidth() / 3f, mid = getHeight() / 2f, x = cell * (at + 0.5f);
        if (base == null || base.getWidth() != getWidth() || base.getHeight() != getHeight()) base = Bitmap.createBitmap(getWidth(), getHeight(), Bitmap.Config.ARGB_8888);
        base.eraseColor(0);
        Canvas b = new Canvas(base);
        bar.set(d, d, getWidth() - d, getHeight() - d);
        pill(b, bar, 0xFF15171C, 0x2EFFFFFF, d);
        lens.set(x - cell / 2f + 5 * d, 6 * d, x + cell / 2f - 5 * d, getHeight() - 6 * d);
        p.setColor((int) (255 * (1f - lift)) << 24 | 0x292C33);
        b.drawRoundRect(lens, lens.height() / 2f, lens.height() / 2f, p);
        int size = (int) (44 * d);
        for (int i = 0; i < 3; i++) item(b, i, Math.abs(at - i) < 0.5f, cell, size, d);
        if (lift <= 0.02f) {
            c.drawBitmap(base, 0, 0, null);
            return;
        }
        float hw = cell / 2f - 3 * d + 6 * d * lift, hh = mid - 9 * d + 7 * d * lift;
        float cx = Math.max(bar.left + d + hw, Math.min(bar.right - d - hw, x));
        lens.set(cx - hw, mid - hh, cx + hw, mid + hh);
        if (face == null || face.getWidth() != getWidth() * 2 || face.getHeight() != getHeight() * 2) face = Bitmap.createBitmap(getWidth() * 2, getHeight() * 2, Bitmap.Config.ARGB_8888);
        face.eraseColor(0xFF292C33);
        Canvas f = new Canvas(face);
        float zoom = 1f + 0.3f * lift;
        f.scale(2f, 2f);
        f.translate(cx, mid);
        f.scale(zoom, zoom);
        f.translate(-x, -(mid - 3 * d * lift));
        for (int i = 0; i < 3; i++) item(f, i, true, cell, size, d);
        Path hole = new Path();
        hole.addRoundRect(lens, hh, hh, Path.Direction.CW);
        c.save();
        c.clipOutPath(hole);
        c.drawBitmap(base, 0, 0, null);
        c.restore();
        p.setColor(0xFF000000);
        GlassPreview.sides(c, p, face, 2f, 0f, 0f, lens);
        pill(c, lens, 0x14FFFFFF, 0x38FFFFFF, d);
    }

    private void item(Canvas c, int i, boolean on, float cell, int size, float d) {
        NavIcon icon = on ? lit[i] : icons[i];
        float x = cell * (i + 0.5f);
        icon.layout(0, 0, size, size);
        c.save();
        c.translate(x - size / 2f, getHeight() / 2f - size / 2f - 9 * d);
        icon.draw(c);
        c.restore();
        p.setStyle(Paint.Style.FILL);
        p.setColor(on ? 0xFFFFFFFF : 0xFF80848D);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(12 * d);
        p.setFakeBoldText(true);
        c.drawText(L.t(getContext(), new String[]{"Home", "Keyboard", "Settings"}[i]), x, getHeight() / 2f + 21 * d, p);
        p.setFakeBoldText(false);
    }

    private void pill(Canvas c, RectF r, int body, int line, float d) {
        float round = r.height() / 2f;
        p.setStyle(Paint.Style.FILL);
        p.setColor(body);
        c.drawRoundRect(r, round, round, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(d * 0.8f);
        p.setColor(line);
        c.drawRoundRect(r, round, round, p);
        p.setStyle(Paint.Style.FILL);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (!isEnabled()) return false;
        float cell = getWidth() / 3f;
        float spot = Math.max(0f, Math.min(2f, e.getX() / cell - 0.5f));
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            held = true;
            getParent().requestDisallowInterceptTouchEvent(true);
            rise(spot);
        } else if (action == MotionEvent.ACTION_MOVE) {
            if (move != null) move.cancel();
            at = spot;
            lift = 1f;
            invalidate();
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            held = false;
            int to = Math.round(action == MotionEvent.ACTION_UP ? spot : at);
            if (pick != null) pick.accept(to);
            slide(to);
        }
        return true;
    }
}
