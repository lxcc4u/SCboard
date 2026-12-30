package com.scboard;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

final class NavIcon extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int kind;
    int line;

    NavIcon(Context c, int kind, int color) {
        super(c);
        this.kind = kind;
        p.setColor(color);
        p.setStrokeCap(Paint.Cap.ROUND);
    }

    @Override
    protected void onDraw(Canvas c) {
        float u = getResources().getDisplayMetrics().density;
        int color = p.getColor();
        c.save();
        c.translate(getWidth() / 2f - 12 * u, getHeight() / 2f - 12 * u);
        c.scale(u, u);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2f);
        if (kind == 0) {
            c.drawLines(new float[]{3, 11, 12, 3, 12, 3, 21, 11, 5, 10, 5, 21, 5, 21, 19, 21, 19, 21, 19, 10}, p);
        } else if (kind == 1) {
            for (int i = 0; i < 4; i++) c.drawRoundRect(3 + i % 2 * 11, 3 + i / 2 * 11, 10 + i % 2 * 11, 10 + i / 2 * 11, 2, 2, p);
        } else if (kind == 2) {
            c.drawCircle(12, 12, 6, p);
            for (int i = 0; i < 8; i++) {
                c.drawLine(12, 3, 12, 6, p);
                c.rotate(45, 12, 12);
            }
        } else if (kind == 3) {
            c.drawCircle(12, 12, 9, p);
            c.drawPoints(new float[]{8, 9, 13, 7, 17, 11, 8, 15}, p);
        } else if (kind == 4) {
            c.drawRoundRect(3, 4, 21, 20, 3, 3, p);
            c.drawLines(new float[]{4, 18, 10, 11, 10, 11, 15, 17, 15, 17, 17, 14, 17, 14, 20, 18}, p);
        } else if (kind == 5) {
            c.drawCircle(12, 12, 9, p);
            c.drawLine(12, 11, 12, 16, p);
            c.drawPoint(12, 8, p);
        } else {
            c.drawRoundRect(2, 5, 22, 19, 3, 3, p);
            c.drawPoints(new float[]{6, 9, 10, 9, 14, 9, 18, 9, 6, 12, 10, 12, 14, 12, 18, 12}, p);
            c.drawLine(8, 16, 16, 16, p);
        }
        if (line != 0) {
            p.setColor(line);
            p.setStrokeWidth(3f);
            c.drawLine(3, 29, 21, 29, p);
            p.setColor(color);
        }
        c.restore();
    }
}
