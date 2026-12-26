package com.scboard;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

final class Icons {
    static final int SHIFT = 0, BACK = 1, ENTER = 2, GLOBE = 3, CLIP = 4, LOOK = 5, GEAR = 6, GRID = 7,
        CLOSE = 8, PIN = 9, TRASH = 10, CHEVRON_L = 11, CHEVRON_R = 12, PLAY = 13, CHECK = 14, DOWN = 15, MIC = 16, SMILE = 17, HAND = 18, SEARCH = 19, GO = 20, SEND = 21, NEXT = 22, EXPAND = 23;

    private static final Path SHIFT_P = new Path();
    private static final Path BACK_P = new Path();
    private static final Path ENTER_P = new Path();
    private static final Path TRASH_P = new Path();
    private static final Path TRASH_LID = new Path();
    private static final Path CHEV_L = new Path();
    private static final Path CHEV_R = new Path();
    private static final Path PLAY_P = new Path();
    private static final Path CHECK_P = new Path();
    private static final Path LOOK_P = new Path();
    private static final Path DOWN_P = new Path();
    private static final Path PIN_P = new Path();
    private static final android.graphics.RectF R = new android.graphics.RectF();

    static {
        SHIFT_P.moveTo(0f, -0.95f);
        SHIFT_P.lineTo(0.95f, 0.05f);
        SHIFT_P.lineTo(0.42f, 0.05f);
        SHIFT_P.lineTo(0.42f, 0.9f);
        SHIFT_P.lineTo(-0.42f, 0.9f);
        SHIFT_P.lineTo(-0.42f, 0.05f);
        SHIFT_P.lineTo(-0.95f, 0.05f);
        SHIFT_P.close();

        BACK_P.moveTo(-1f, 0f);
        BACK_P.lineTo(-0.45f, -0.72f);
        BACK_P.lineTo(0.95f, -0.72f);
        BACK_P.lineTo(0.95f, 0.72f);
        BACK_P.lineTo(-0.45f, 0.72f);
        BACK_P.close();

        ENTER_P.moveTo(0.85f, -0.7f);
        ENTER_P.lineTo(0.85f, 0.2f);
        ENTER_P.lineTo(-0.7f, 0.2f);
        ENTER_P.moveTo(-0.25f, -0.3f);
        ENTER_P.lineTo(-0.75f, 0.2f);
        ENTER_P.lineTo(-0.25f, 0.7f);

        TRASH_LID.moveTo(-0.3f, -0.55f);
        TRASH_LID.lineTo(-0.3f, -0.92f);
        TRASH_LID.lineTo(0.3f, -0.92f);
        TRASH_LID.lineTo(0.3f, -0.55f);
        TRASH_P.moveTo(-0.85f, -0.55f);
        TRASH_P.lineTo(0.85f, -0.55f);
        TRASH_P.moveTo(-0.62f, -0.55f);
        TRASH_P.lineTo(-0.5f, 0.95f);
        TRASH_P.lineTo(0.5f, 0.95f);
        TRASH_P.lineTo(0.62f, -0.55f);

        CHEV_L.moveTo(0.35f, -0.85f);
        CHEV_L.lineTo(-0.45f, 0f);
        CHEV_L.lineTo(0.35f, 0.85f);
        CHEV_R.moveTo(-0.35f, -0.85f);
        CHEV_R.lineTo(0.45f, 0f);
        CHEV_R.lineTo(-0.35f, 0.85f);

        PLAY_P.moveTo(-0.45f, -0.75f);
        PLAY_P.lineTo(0.8f, 0f);
        PLAY_P.lineTo(-0.45f, 0.75f);
        PLAY_P.close();

        CHECK_P.moveTo(-0.85f, 0.05f);
        CHECK_P.lineTo(-0.3f, 0.6f);
        CHECK_P.lineTo(0.85f, -0.6f);

        PIN_P.moveTo(-0.45f, -0.95f);
        PIN_P.lineTo(0.45f, -0.95f);
        PIN_P.lineTo(0.3f, -0.72f);
        PIN_P.lineTo(0.3f, -0.18f);
        PIN_P.lineTo(0.68f, 0.28f);
        PIN_P.lineTo(-0.68f, 0.28f);
        PIN_P.lineTo(-0.3f, -0.18f);
        PIN_P.lineTo(-0.3f, -0.72f);
        PIN_P.close();

        DOWN_P.moveTo(-0.85f, -0.35f);
        DOWN_P.lineTo(0f, 0.5f);
        DOWN_P.lineTo(0.85f, -0.35f);

        LOOK_P.moveTo(-0.95f, 0.8f);
        LOOK_P.lineTo(-0.38f, -0.8f);
        LOOK_P.lineTo(0.19f, 0.8f);
        LOOK_P.moveTo(-0.68f, 0.2f);
        LOOK_P.lineTo(-0.08f, 0.2f);
        LOOK_P.moveTo(0.95f, 0.1f);
        LOOK_P.lineTo(0.95f, 0.8f);
    }

    static void draw(Canvas c, int type, float cx, float cy, float r, Paint p, boolean filled) {
        float sw = p.getStrokeWidth();
        Paint.Style old = p.getStyle();
        c.save();
        c.translate(cx, cy);
        c.scale(r, r);
        p.setStrokeWidth(sw / r);
        p.setStyle(Paint.Style.STROKE);
        switch (type) {
            case SHIFT:
                if (filled) p.setStyle(Paint.Style.FILL_AND_STROKE);
                c.drawPath(SHIFT_P, p);
                break;
            case BACK:
                c.drawPath(BACK_P, p);
                c.drawLine(-0.12f, -0.32f, 0.55f, 0.32f, p);
                c.drawLine(0.55f, -0.32f, -0.12f, 0.32f, p);
                break;
            case ENTER:
                c.drawPath(ENTER_P, p);
                break;
            case GLOBE:
                c.drawCircle(0f, 0f, 0.92f, p);
                R.set(-0.42f, -0.92f, 0.42f, 0.92f);
                c.drawOval(R, p);
                c.drawLine(-0.92f, 0f, 0.92f, 0f, p);
                c.drawLine(-0.78f, -0.45f, 0.78f, -0.45f, p);
                c.drawLine(-0.78f, 0.45f, 0.78f, 0.45f, p);
                break;
            case CLIP:
                R.set(-0.68f, -0.72f, 0.68f, 0.95f);
                c.drawRoundRect(R, 0.2f, 0.2f, p);
                R.set(-0.34f, -1f, 0.34f, -0.5f);
                c.drawRoundRect(R, 0.16f, 0.16f, p);
                c.drawLine(-0.32f, 0.1f, 0.32f, 0.1f, p);
                c.drawLine(-0.32f, 0.5f, 0.32f, 0.5f, p);
                break;
            case LOOK:
                c.drawPath(LOOK_P, p);
                c.drawCircle(0.58f, 0.45f, 0.36f, p);
                break;
            case GEAR:
                c.drawCircle(0f, 0f, 0.4f, p);
                c.drawCircle(0f, 0f, 0.68f, p);
                for (int i = 0; i < 8; i++) {
                    double a = Math.PI / 4.0 * i;
                    float ca = (float) Math.cos(a), sa = (float) Math.sin(a);
                    c.drawLine(ca * 0.68f, sa * 0.68f, ca * 0.96f, sa * 0.96f, p);
                }
                break;
            case GRID:
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(-0.46f, -0.46f, 0.3f, p);
                c.drawCircle(0.46f, -0.46f, 0.3f, p);
                c.drawCircle(-0.46f, 0.46f, 0.3f, p);
                c.drawCircle(0.46f, 0.46f, 0.3f, p);
                break;
            case CLOSE:
                c.drawLine(-0.72f, -0.72f, 0.72f, 0.72f, p);
                c.drawLine(0.72f, -0.72f, -0.72f, 0.72f, p);
                break;
            case PIN:
                c.rotate(45f);
                if (filled) p.setStyle(Paint.Style.FILL_AND_STROKE);
                c.drawPath(PIN_P, p);
                p.setStyle(Paint.Style.STROKE);
                c.drawLine(0f, 0.28f, 0f, 1.05f, p);
                break;
            case TRASH:
                c.drawPath(TRASH_P, p);
                c.drawPath(TRASH_LID, p);
                break;
            case CHEVRON_L:
                c.drawPath(CHEV_L, p);
                break;
            case CHEVRON_R:
                c.drawPath(CHEV_R, p);
                break;
            case PLAY:
                p.setStyle(Paint.Style.FILL);
                c.drawPath(PLAY_P, p);
                break;
            case CHECK:
                c.drawPath(CHECK_P, p);
                break;
            case DOWN:
                c.drawPath(DOWN_P, p);
                break;
            case MIC:
                R.set(-0.34f, -0.95f, 0.34f, 0.25f);
                c.drawRoundRect(R, 0.34f, 0.34f, p);
                R.set(-0.68f, -0.62f, 0.68f, 0.56f);
                c.drawArc(R, 0f, 180f, false, p);
                c.drawLine(0f, 0.56f, 0f, 0.95f, p);
                c.drawLine(-0.36f, 0.95f, 0.36f, 0.95f, p);
                break;
            case SMILE:
                c.drawCircle(0f, 0f, 0.95f, p);
                R.set(-0.5f, -0.4f, 0.5f, 0.55f);
                c.drawArc(R, 25f, 130f, false, p);
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(-0.34f, -0.28f, 0.12f, p);
                c.drawCircle(0.34f, -0.28f, 0.12f, p);
                break;
            case HAND:
                R.set(-0.62f, -0.98f, 0.62f, 0.98f);
                c.drawRoundRect(R, 0.24f, 0.24f, p);
                R.set(-0.1f, 0.12f, 0.44f, 0.72f);
                c.drawRoundRect(R, 0.1f, 0.1f, p);
                break;
            case SEARCH:
                c.drawCircle(-0.18f, -0.18f, 0.62f, p);
                c.drawLine(0.27f, 0.27f, 0.88f, 0.88f, p);
                break;
            case GO:
                c.drawLine(-0.9f, 0f, 0.85f, 0f, p);
                c.drawLine(0.2f, -0.65f, 0.85f, 0f, p);
                c.drawLine(0.2f, 0.65f, 0.85f, 0f, p);
                break;
            case SEND:
                c.drawLine(-0.85f, -0.8f, 0.95f, 0f, p);
                c.drawLine(0.95f, 0f, -0.85f, 0.8f, p);
                c.drawLine(-0.85f, 0.8f, -0.55f, 0f, p);
                c.drawLine(-0.55f, 0f, -0.85f, -0.8f, p);
                c.drawLine(-0.55f, 0f, 0.95f, 0f, p);
                break;
            case NEXT:
                c.drawLine(-0.9f, 0f, 0.5f, 0f, p);
                c.drawLine(-0.1f, -0.6f, 0.5f, 0f, p);
                c.drawLine(-0.1f, 0.6f, 0.5f, 0f, p);
                c.drawLine(0.9f, -0.7f, 0.9f, 0.7f, p);
                break;
            case EXPAND:
                c.drawLine(0.15f, -0.15f, 0.8f, -0.8f, p);
                c.drawLine(0.25f, -0.8f, 0.8f, -0.8f, p);
                c.drawLine(0.8f, -0.8f, 0.8f, -0.25f, p);
                c.drawLine(-0.15f, 0.15f, -0.8f, 0.8f, p);
                c.drawLine(-0.8f, 0.25f, -0.8f, 0.8f, p);
                c.drawLine(-0.8f, 0.8f, -0.25f, 0.8f, p);
                break;
            default:
                break;
        }
        c.restore();
        p.setStrokeWidth(sw);
        p.setStyle(old);
    }
}
