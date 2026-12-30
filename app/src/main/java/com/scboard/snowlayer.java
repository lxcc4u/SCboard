package com.scboard;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.View;

final class SnowLayer extends View {
    private static final float[] ARMS = arms();
    private static final int COUNT = 26, KINDS = 4;
    private final Paint flake = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Bitmap[] sprites = new Bitmap[KINDS];
    private final Matrix place = new Matrix();
    private final float d;
    private final SharedPreferences prefs;
    private final Path pane = new Path(), limit = new Path();
    private final RectF paneRect = new RectF();
    private final Rect seen = new Rect();
    private final int[] mine = new int[2], theirs = new int[2];
    private boolean on, dark, held, keep;
    private double clock;
    private long last;
    private View behind;

    SnowLayer(Context c) {
        super(c);
        d = c.getResources().getDisplayMetrics().density;
        prefs = c.getSharedPreferences("l", Context.MODE_PRIVATE);
        for (int i = 0; i < KINDS; i++) sprites[i] = sprite(i);
    }

    void set(boolean on, boolean dark) {
        this.on = on;
        this.dark = dark;
        last = 0;
        invalidate();
    }

    void remember() {
        keep = true;
        clock = prefs.getFloat("snowClock", 0f);
    }

    void hold(boolean value) {
        held = value;
        last = 0;
        invalidate();
    }

    void behind(View view) {
        behind = view;
    }

    @Override
    protected void onMeasure(int w, int h) {
        setMeasuredDimension(MeasureSpec.getMode(w) == MeasureSpec.EXACTLY ? MeasureSpec.getSize(w) : 0,
            MeasureSpec.getMode(h) == MeasureSpec.EXACTLY ? MeasureSpec.getSize(h) : 0);
    }

    @Override
    public void onVisibilityAggregated(boolean visible) {
        super.onVisibilityAggregated(visible);
        last = 0;
        if (visible) invalidate();
        else if (keep) prefs.edit().putFloat("snowClock", (float) clock).apply();
    }

    @Override
    public boolean hasOverlappingRendering() {
        return false;
    }

    void copy(Canvas c) {
        if (on) flakes(c, 1f);
    }

    @Override
    protected void onDraw(Canvas c) {
        if (!on) return;
        long now = getDrawingTime();
        if (!held) {
            if (last != 0) clock += Math.max(0L, Math.min(now - last, 50L)) / 1000.0 * pace(prefs.getInt("snowspeed", 40));
            last = now;
        }
        if (findPane()) {
            c.save();
            c.clipOutPath(pane);
            flakes(c, 1f);
            c.restore();
            c.save();
            c.clipPath(pane);
            flakes(c, 0.28f);
            c.restore();
        } else flakes(c, 1f);
        if (!held) postInvalidateOnAnimation();
    }

    private boolean findPane() {
        if (behind == null || !behind.isShown() || !behind.getGlobalVisibleRect(seen)) return false;
        getLocationInWindow(mine);
        behind.getLocationInWindow(theirs);
        float x = theirs[0] - mine[0], y = theirs[1] - mine[1];
        paneRect.set(x, y, x + behind.getWidth(), y + behind.getHeight());
        pane.reset();
        pane.addRoundRect(paneRect, d * 30f, d * 30f, Path.Direction.CW);
        limit.reset();
        limit.addRect(seen.left - mine[0], seen.top - mine[1], seen.right - mine[0], seen.bottom - mine[1], Path.Direction.CW);
        pane.op(limit, Path.Op.INTERSECT);
        return !pane.isEmpty();
    }

    static double pace(int speed) {
        double s = Math.max(0, Math.min(100, speed)) / 100.0;
        return 0.4 + s * 3.0 + s * s * s * 8.0;
    }

    private void flakes(Canvas c, float strength) {
        float w = getWidth(), h = getHeight();
        double t = clock;
        for (int i = 0; i < COUNT; i++) {
            int kind = i % KINDS;
            float r = d * (1.1f + kind * 0.55f);
            double fall = d * (24f + (i * 37 % 23));
            double span = h + r * 4f;
            float y = (float) ((t * fall + i * 0.754877 % 1.0 * span) % span) - r * 2f;
            float x = (float) ((i * 0.618034 + 0.07) % 1.0 * w + Math.sin(t * 0.35 * (0.6 + i % 5 * 0.13) + i) * d * 8f);
            float turn = (float) ((t * 8 + i * 37) % 60.0);
            Bitmap b = sprites[kind];
            if (!dark) {
                flake.setColor(0x44445577);
                flake.setAlpha((int) (0x44 * strength));
                stamp(c, b, x, y + d * 0.8f, turn);
            }
            flake.setColor(0xFFFFFFFF);
            flake.setAlpha((int) ((180 + kind * 25) * strength));
            stamp(c, b, x, y, turn);
        }
    }

    private void stamp(Canvas c, Bitmap b, float x, float y, float turn) {
        place.setTranslate(-b.getWidth() / 2f, -b.getHeight() / 2f);
        place.postRotate(turn);
        place.postTranslate(x, y);
        c.drawBitmap(b, place, flake);
    }

    private Bitmap sprite(int kind) {
        float r = d * (1.1f + kind * 0.55f);
        float size = r * 1.9f, stroke = Math.max(d * 0.7f, r * 0.4f);
        int side = (int) Math.ceil((size + stroke) * 2f) + 2;
        Bitmap b = Bitmap.createBitmap(side, side, Bitmap.Config.ALPHA_8);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(stroke / size);
        c.translate(side / 2f, side / 2f);
        c.scale(size, size);
        c.drawLines(ARMS, p);
        return b;
    }

    private static float[] arms() {
        float[] base = {0f, 0f, 0f, -1f, 0f, -0.55f, -0.28f, -0.82f, 0f, -0.55f, 0.28f, -0.82f};
        float[] out = new float[base.length * 6];
        for (int arm = 0; arm < 6; arm++) {
            float cos = (float) Math.cos(arm * Math.PI / 3), sin = (float) Math.sin(arm * Math.PI / 3);
            for (int i = 0; i < base.length; i += 2) {
                out[arm * base.length + i] = base[i] * cos - base[i + 1] * sin;
                out[arm * base.length + i + 1] = base[i] * sin + base[i + 1] * cos;
            }
        }
        return out;
    }
}
