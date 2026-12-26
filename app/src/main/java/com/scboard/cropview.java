package com.scboard;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

final class CropView extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF box = new RectF(), image = new RectF();
    private final ScaleGestureDetector pinch;
    private float aspect;
    private Bitmap frame;
    private float zoom = 1f, cx = 0.5f, cy = 0.5f, lastX, lastY;
    private boolean moving;

    CropView(Context c) {
        super(c);
        aspect = Math.max(0.6f, Math.min(3f, c.getSharedPreferences("l", Context.MODE_PRIVATE).getFloat("aspect", 1.35f)));
        pinch = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector g) {
                zoom = Math.max(1f, Math.min(4f, zoom * g.getScaleFactor()));
                invalidate();
                return true;
            }
        });
    }

    void shape(float value) {
        aspect = value;
    }

    void frame(Bitmap b) {
        frame = b;
        invalidate();
    }

    private boolean place() {
        if (frame == null || getWidth() == 0 || getHeight() == 0) return false;
        float pad = Ui.dp(getContext(), 20);
        float w = Math.min(getWidth() - pad * 2f, (getHeight() - pad * 2f) * aspect), h = w / aspect;
        box.set((getWidth() - w) / 2f, (getHeight() - h) / 2f, (getWidth() + w) / 2f, (getHeight() + h) / 2f);
        float s = Math.max(w / frame.getWidth(), h / frame.getHeight()) * zoom;
        float iw = frame.getWidth() * s, ih = frame.getHeight() * s;
        float halfX = w / iw / 2f, halfY = h / ih / 2f;
        cx = Math.max(halfX, Math.min(1f - halfX, cx));
        cy = Math.max(halfY, Math.min(1f - halfY, cy));
        float left = box.centerX() - cx * iw, top = box.centerY() - cy * ih;
        image.set(left, top, left + iw, top + ih);
        return true;
    }

    RectF crop() {
        if (!place()) return null;
        return new RectF(Math.max(0f, (box.left - image.left) / image.width()), Math.max(0f, (box.top - image.top) / image.height()),
            Math.min(1f, (box.right - image.left) / image.width()), Math.min(1f, (box.bottom - image.top) / image.height()));
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        pinch.onTouchEvent(e);
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) moving = true;
        else if (e.getPointerCount() > 1) moving = false;
        else if (action == MotionEvent.ACTION_MOVE) {
            if (moving && place()) {
                cx -= (e.getX() - lastX) / image.width();
                cy -= (e.getY() - lastY) / image.height();
                invalidate();
            }
            moving = true;
        }
        lastX = e.getX();
        lastY = e.getY();
        return true;
    }

    @Override
    protected void onDraw(Canvas c) {
        if (!place()) {
            Spin.draw(c, getWidth() / 2f, getHeight() / 2f, getResources().getDisplayMetrics().density);
            postInvalidateDelayed(16);
            return;
        }
        float d = getResources().getDisplayMetrics().density;
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFFFFFFF);
        c.drawBitmap(frame, null, image, p);
        p.setColor(0xB0000000);
        c.drawRect(0, 0, getWidth(), box.top, p);
        c.drawRect(0, box.bottom, getWidth(), getHeight(), p);
        c.drawRect(0, box.top, box.left, box.bottom, p);
        c.drawRect(box.right, box.top, getWidth(), box.bottom, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(d);
        p.setColor(0x60FFFFFF);
        for (int i = 1; i < 3; i++) {
            float x = box.left + box.width() * i / 3f, y = box.top + box.height() * i / 3f;
            c.drawLine(x, box.top, x, box.bottom, p);
            c.drawLine(box.left, y, box.right, y, p);
        }
        p.setStrokeWidth(d * 2f);
        p.setColor(0xFFFFFFFF);
        c.drawRect(box, p);
    }
}
