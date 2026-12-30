package com.scboard;

import android.graphics.*;

final class GlassPreview {
    private GlassPreview() {
    }

    private static final java.util.WeakHashMap<Bitmap, java.util.HashMap<String, Bitmap>> BENT = new java.util.WeakHashMap<>();

    static void sides(Canvas c, Paint p, Bitmap src, float k, float ox, float oy, RectF r) {
        upright = true;
        lens(c, p, src, k, ox, oy, r, r.height() / 2f);
        upright = false;
    }

    private static boolean upright;

    static void lens(Canvas c, Paint p, Bitmap src, float k, float ox, float oy, RectF r, float radius) {
        lens(c, p, src, k, ox, oy, r, radius, 1f);
    }

    static void lens(Canvas c, Paint p, Bitmap src, float k, float ox, float oy, RectF r, float radius, float res) {
        java.util.HashMap<String, Bitmap> known = BENT.get(src);
        if (known == null) BENT.put(src, known = new java.util.HashMap<>());
        String key = src.getGenerationId() + " " + r.left + " " + r.top + " " + r.right + " " + r.bottom + " " + radius + " " + res + " " + ox + " " + oy + " " + upright;
        Bitmap out = known.get(key);
        if (out == null) {
            if (known.size() > 240) known.clear();
            known.put(key, out = refract(src, k, ox, oy, r, radius, res));
        }
        c.drawBitmap(out, null, r, p);
    }

    private static Bitmap refract(Bitmap src, float k, float ox, float oy, RectF r, float radius, float res) {
        int w = Math.max(1, Math.round(r.width() * res)), h = Math.max(1, Math.round(r.height() * res));
        float hx = r.width() / 2f, hy = r.height() / 2f;
        float round = Math.max(1f, Math.min(radius, Math.min(hx, hy)));
        float bevel = Math.max(1f, Math.min(hx, hy) * 0.8f);
        int steps = 96;
        float[] push = new float[steps + 1];
        for (int i = 0; i <= steps; i++) {
            float t = i / (float) steps, away = 1f - t;
            double tilt = Math.atan(away / Math.max(0.16, Math.sqrt(1f - away * away)));
            push[i] = (float) Math.tan(tilt - Math.asin(Math.sin(tilt) / 1.5)) * bevel * 1.25f;
        }
        int sx = Math.max(0, (int) ((r.left - ox - bevel) * k)), sy = Math.max(0, (int) ((r.top - oy - bevel) * k));
        int ex = Math.min(src.getWidth(), (int) ((r.right - ox + bevel) * k) + 2), ey = Math.min(src.getHeight(), (int) ((r.bottom - oy + bevel) * k) + 2);
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        int sw = ex - sx, sh = ey - sy;
        if (sw < 2 || sh < 2) return out;
        int[] from = new int[sw * sh];
        src.getPixels(from, 0, sw, sx, sy, sw, sh);
        int[] to = new int[w * h];
        for (int y = 0; y < h; y++) {
            float qy = (y + 0.5f) / res - hy;
            for (int x = 0; x < w; x++) {
                float qx = (x + 0.5f) / res - hx;
                float wx = Math.abs(qx) - hx + round, wy = Math.abs(qy) - hy + round;
                float cx = Math.max(wx, 0f), cy = Math.max(wy, 0f);
                float corner = (float) Math.sqrt(cx * cx + cy * cy);
                float dist = corner + Math.min(Math.max(wx, wy), 0f) - round;
                float cover = Math.max(0f, Math.min(1f, 0.5f - dist * res));
                if (cover <= 0f) continue;
                float nx, ny;
                if (corner > 0.001f) {
                    nx = cx / corner;
                    ny = cy / corner;
                } else {
                    nx = wx > wy ? 1f : 0f;
                    ny = 1f - nx;
                }
                if (qx < 0f) nx = -nx;
                if (qy < 0f) ny = -ny;
                float t = Math.max(0f, Math.min(1f, -dist / bevel));
                float move = push[(int) (t * steps)];
                float bx = r.left - ox + hx + qx * 0.92f, by = r.top - oy + hy + qy * (upright ? 1f : 0.92f);
                float lift = upright ? 0f : ny * move;
                int red = sample(from, sw, sh, (bx - nx * move) * k - sx, (by - lift) * k - sy);
                int green = sample(from, sw, sh, (bx - nx * move) * k - sx, (by - lift) * k - sy);
                int blue = sample(from, sw, sh, (bx - nx * move) * k - sx, (by - lift) * k - sy);
                int alpha = (int) ((green >>> 24) * cover);
                to[y * w + x] = alpha << 24
                    | Math.min(255, (red >> 16 & 255)) << 16
                    | Math.min(255, (green >> 8 & 255)) << 8
                    | Math.min(255, (blue & 255));
            }
        }
        out.setPixels(to, 0, w, 0, 0, w, h);
        return out;
    }

    private static int sample(int[] from, int w, int h, float x, float y) {
        x = Math.max(0f, Math.min(w - 1.001f, x - 0.5f));
        y = Math.max(0f, Math.min(h - 1.001f, y - 0.5f));
        int ix = (int) x, iy = (int) y, at = iy * w + ix;
        int fx = (int) ((x - ix) * 256), fy = (int) ((y - iy) * 256);
        return mix(mix(from[at], from[at + 1], fx), mix(from[at + w], from[at + w + 1], fx), fy);
    }

    private static int mix(int a, int b, int f) {
        int low = a & 0x00FF00FF, high = a >>> 8 & 0x00FF00FF;
        low = (low + (((b & 0x00FF00FF) - low) * f >> 8)) & 0x00FF00FF;
        high = (high + (((b >>> 8 & 0x00FF00FF) - high) * f >> 8)) & 0x00FF00FF;
        return low | high << 8;
    }
}
