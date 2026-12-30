package com.scboard;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.TextView;

final class Ui {
    static int dp(Context c, float v) {
        return (int) (v * c.getResources().getDisplayMetrics().density + 0.5f);
    }

    static GradientDrawable card(Context c, Skin s, float radiusDp) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{s.cardTop, s.cardBot});
        g.setCornerRadius(dp(c, radiusDp));
        return g;
    }

    static GradientDrawable solid(Context c, int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(c, radiusDp));
        return g;
    }

    static GradientDrawable picked(Context c, Skin s, float radiusDp) {
        GradientDrawable g = solid(c, s.accent, radiusDp);
        if (s.mark != s.accent) g.setStroke(dp(c, 2), s.mark);
        return g;
    }

    static TextView text(Context c, Skin s, String t, float sp, int color) {
        TextView v = new TextView(c);
        v.setTypeface(Fonts.get(c));
        v.setText(L.t(c, t));
        v.setTextColor(color);
        v.setTextSize(sp);
        v.setTextScaleX(1f);
        v.setIncludeFontPadding(false);
        return v;
    }

    static View back(Context c, final int color) {
        View v = new View(c) {
            private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);

            @Override
            protected void onDraw(android.graphics.Canvas canvas) {
                p.setColor(color);
                p.setStrokeWidth(dp(getContext(), 2.2f));
                p.setStrokeCap(android.graphics.Paint.Cap.ROUND);
                float x = getWidth() / 2f, y = getHeight() / 2f, r = dp(getContext(), 10);
                canvas.drawLine(x - r, y, x + r, y, p);
                canvas.drawLine(x - r, y, x - r * 0.15f, y - r * 0.85f, p);
                canvas.drawLine(x - r, y, x - r * 0.15f, y + r * 0.85f, p);
            }
        };
        v.setContentDescription(L.t(c, "Back"));
        press(v);
        return v;
    }

    static View cross(Context c, final int color) {
        View v = new View(c) {
            private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);

            @Override
            protected void onDraw(android.graphics.Canvas canvas) {
                p.setColor(color);
                p.setStrokeWidth(dp(getContext(), 2.2f));
                p.setStrokeCap(android.graphics.Paint.Cap.ROUND);
                Icons.draw(canvas, Icons.CLOSE, getWidth() / 2f, getHeight() / 2f, dp(getContext(), 8), p, false);
            }
        };
        v.setContentDescription(L.t(c, "Cancel"));
        press(v);
        return v;
    }

    static TextView chip(Context c, Skin s, String t, boolean on) {
        TextView v = text(c, s, t, 14f, on ? s.onAccent : s.text);
        v.setGravity(Gravity.CENTER);
        v.setSingleLine(true);
        v.setPadding(dp(c, 14), dp(c, 8), dp(c, 14), dp(c, 8));
        v.setBackground(on ? picked(c, s, 18) : card(c, s, 18));
        press(v);
        return v;
    }

    static final int GRAY = 0x40808080;

    static void shade(View v, boolean on) {
        if (!on) {
            v.setForeground(null);
            return;
        }
        float radius = dp(v.getContext(), 12);
        if (v instanceof IconButton) radius = v.getHeight() / 2f;
        else if (v.getBackground() instanceof GradientDrawable) radius = ((GradientDrawable) v.getBackground()).getCornerRadius();
        GradientDrawable g = new GradientDrawable();
        g.setColor(GRAY);
        g.setCornerRadius(radius);
        v.setForeground(g);
    }

    static void highlight(final View v) {
        v.setOnTouchListener((view, e) -> {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) shade(view, true);
            else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) shade(view, false);
            return false;
        });
    }

    static void press(final View v) {
        v.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(View view, MotionEvent e) {
                int a = e.getActionMasked();
                if (a == MotionEvent.ACTION_DOWN) {
                    shade(view, true);
                    view.animate().cancel();
                    view.animate().scaleX(0.95f).scaleY(0.95f).alpha(0.85f).setDuration(70).start();
                } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                    shade(view, false);
                    view.animate().cancel();
                    view.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(220).setInterpolator(new DecelerateInterpolator(2f)).start();
                }
                return false;
            }
        });
    }

    static final class IconButton extends View {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int size;
        private int icon, bg, fg;
        private boolean filled;

        IconButton(Context c, Skin s, int icon, int sizeDp) {
            super(c);
            this.icon = icon;
            this.size = dp(c, sizeDp);
            this.bg = s.cardTop;
            this.fg = s.text;
            ink.setStyle(Paint.Style.STROKE);
            ink.setStrokeCap(Paint.Cap.ROUND);
            ink.setStrokeJoin(Paint.Join.ROUND);
            ink.setStrokeWidth(Math.max(1.5f, size / 15f));
            press(this);
            setClickable(true);
        }

        void style(int bg, int fg, boolean filled) {
            this.bg = bg;
            this.fg = fg;
            this.filled = filled;
            invalidate();
        }

        @Override
        protected void onMeasure(int w, int h) {
            setMeasuredDimension(size, size);
        }

        @Override
        protected void onDraw(Canvas c) {
            float r = size / 2f;
            fill.setColor(bg);
            c.drawCircle(r, r, r, fill);
            ink.setColor(fg);
            Icons.draw(c, icon, r, r, size * 0.27f, ink, filled);
        }
    }

    static final class Toggle extends View {
        interface Listener {
            void changed(boolean on);
        }

        private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint knob = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int w, h, onColor, offColor, onKnob;
        private boolean on;
        private final boolean outline;
        private float t;
        private Listener listener;

        Toggle(Context c, Skin s, boolean on) {
            super(c);
            this.on = on;
            this.t = on ? 1f : 0f;
            w = dp(c, 52);
            h = dp(c, 30);
            onColor = s.mark;
            offColor = s.black ? 0x00000000 : s.dark ? 0x40FFFFFF : 0x40000000;
            outline = s.black;
            onKnob = android.graphics.Color.luminance(onColor) > 0.5f ? 0xFF15171C : 0xFFFFFFFF;
            setClickable(true);
            setOnClickListener(v -> {
                this.on = !this.on;
                invalidate();
                if (listener != null) listener.changed(this.on);
            });
        }

        void setListener(Listener l) {
            listener = l;
        }

        @Override
        protected void onMeasure(int a, int b) {
            setMeasuredDimension(w, h);
        }

        @Override
        protected void onDraw(Canvas c) {
            float target = on ? 1f : 0f;
            float diff = target - t;
            if (Math.abs(diff) > 0.01f) {
                t += diff * 0.28f;
                postInvalidateOnAnimation();
            } else t = target;
            int alpha = (int) ((offColor >>> 24) + (255 - (offColor >>> 24)) * t);
            int mixed = Skin.mix(offColor | 0xFF000000, onColor, t);
            track.setColor((mixed & 0x00FFFFFF) | (alpha << 24));
            c.drawRoundRect(0, 0, w, h, h / 2f, h / 2f, track);
            if (outline && !on) {
                Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
                edge.setStyle(Paint.Style.STROKE);
                edge.setStrokeWidth(dp(getContext(), 1));
                edge.setColor(0xFFFFFFFF);
                c.drawRoundRect(1, 1, w - 1, h - 1, h / 2f, h / 2f, edge);
            }
            float pad = dp(getContext(), 3);
            float kr = h / 2f - pad;
            float cx = pad + kr + (w - 2 * pad - 2 * kr) * t;
            knob.setColor(Skin.mix(0xFFFFFFFF, onKnob, t));
            c.drawCircle(cx, h / 2f, kr, knob);
        }
    }
}
