package com.scboard;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Movie;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.ColorDrawable;
import android.media.MediaMetadataRetriever;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.File;
import java.nio.file.Files;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

final class TrimDialog {
    private static final int MAX = 10_000, MIN = 1_000, VIEW = 15_000, SLOTS = 7;

    interface Done {
        void accept(int start, int span, android.graphics.RectF crop);
    }

    static void show(Activity a, Skin s, File file, int ms, boolean trim, float aspect, Done done, Runnable cancel) {
        Dialog dialog = new Dialog(a, android.R.style.Theme_Black_NoTitleBar);
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundColor(0xFF000000);
        box.setFitsSystemWindows(true);
        View no = Ui.back(a, 0xFFFFFFFF);
        final boolean[] leaving = {false};
        no.setOnClickListener(v -> leave(dialog, leaving, null));
        LinearLayout.LayoutParams corner = new LinearLayout.LayoutParams(Ui.dp(a, 48), Ui.dp(a, 48));
        corner.gravity = Gravity.START;
        corner.setMargins(Ui.dp(a, 8), Ui.dp(a, 8), 0, 0);
        box.addView(no, corner);
        CropView preview = new CropView(a);
        if (aspect > 0f) preview.shape(aspect);
        box.addView(preview, new LinearLayout.LayoutParams(-1, 0, 1f));
        TextView length = Ui.text(a, s, "", 16f, 0xFFB8B8B8);
        length.setGravity(Gravity.CENTER);
        Strip strip = new Strip(a, s, ms, length);
        box.addView(strip, new LinearLayout.LayoutParams(-1, Ui.dp(a, 64)));
        length.setPadding(0, Ui.dp(a, 14), 0, Ui.dp(a, 6));
        box.addView(length);
        if (ms <= 0 || !trim) {
            strip.setVisibility(View.GONE);
            length.setVisibility(View.GONE);
        }

        final boolean[] used = {false};
        TextView yes = Ui.chip(a, s, "Confirm", true);
        yes.setOnClickListener(v -> {
            if (leaving[0]) return;
            used[0] = true;
            android.graphics.RectF crop = preview.crop();
            int start = strip.start, span = ms <= 0 ? MAX : strip.span;
            leave(dialog, leaving, () -> done.accept(start, span, crop));
        });
        yes.setTextSize(15f);
        yes.setTextColor(0xFF000000);
        yes.setBackground(Ui.solid(a, 0xFFFFFFFF, 18));
        yes.setPadding(Ui.dp(a, 30), 0, Ui.dp(a, 30), 0);
        LinearLayout.LayoutParams small = new LinearLayout.LayoutParams(-2, Ui.dp(a, 48));
        small.gravity = Gravity.END;
        small.setMargins(0, Ui.dp(a, 8), Ui.dp(a, 20), Ui.dp(a, 20));
        box.addView(yes, small);

        dialog.setContentView(box);
        dialog.setOnDismissListener(d -> {
            strip.open = false;
            if (!used[0]) cancel.run();
        });
        dialog.show();
        if (android.os.Build.VERSION.SDK_INT >= 33) dialog.getOnBackInvokedDispatcher().registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, () -> leave(dialog, leaving, null));
        else dialog.setOnKeyListener((d, code, event) -> {
            if (code != android.view.KeyEvent.KEYCODE_BACK) return false;
            if (event.getAction() == android.view.KeyEvent.ACTION_UP) leave(dialog, leaving, null);
            return true;
        });
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(0xFF000000));
            window.setLayout(-1, -1);
        }
        new Thread(() -> play(a, preview, strip, file)).start();
    }

    private static void leave(Dialog dialog, boolean[] leaving, Runnable after) {
        Window window = dialog.getWindow();
        if (leaving[0] || window == null) return;
        leaving[0] = true;
        window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        android.animation.ValueAnimator fade = android.animation.ValueAnimator.ofFloat(1f, 0f);
        fade.setDuration(320);
        fade.addUpdateListener(v -> {
            if (!dialog.isShowing()) return;
            android.view.WindowManager.LayoutParams p = window.getAttributes();
            p.alpha = (float) v.getAnimatedValue();
            window.setAttributes(p);
        });
        fade.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                if (!dialog.isShowing()) return;
                dialog.dismiss();
                if (after != null) after.run();
            }
        });
        fade.start();
    }

    private static final class Strip extends View {
        volatile int start, span, head, base;
        volatile boolean open = true;
        final ConcurrentHashMap<Integer, Bitmap> thumbs = new ConcurrentHashMap<>();
        final int ms, window, slot;
        private final Skin skin;
        private final TextView label;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private float down;
        private int mode, fromStart, fromSpan, fromBase;

        Strip(Context c, Skin skin, int ms, TextView label) {
            super(c);
            this.skin = skin;
            this.ms = ms;
            this.label = label;
            window = Math.min(ms, VIEW);
            slot = Math.max(1, window / SLOTS);
            span = Math.min(ms, MAX);
            tell();
        }

        private void tell() {
            label.setText(String.format(Locale.US, "%.1fs", span / 1000f));
            invalidate();
        }

        private float edge() {
            return Ui.dp(getContext(), 28);
        }

        private float x(int time) {
            return edge() + (time - base) * (getWidth() - edge() * 2f) / window;
        }

        private static int clamp(int v, int low, int high) {
            return Math.max(low, Math.min(high, v));
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                down = e.getX();
                fromStart = start;
                fromSpan = span;
                fromBase = base;
                float near = Ui.dp(getContext(), 24);
                if (Math.abs(down - x(start)) < near) mode = 1;
                else if (Math.abs(down - x(start + span)) < near) mode = 2;
                else mode = down > x(start) && down < x(start + span) ? 3 : 4;
                getParent().requestDisallowInterceptTouchEvent(true);
            } else if (e.getActionMasked() == MotionEvent.ACTION_MOVE) {
                int moved = (int) ((e.getX() - down) * window / Math.max(1f, getWidth() - edge() * 2f));
                if (mode == 1) {
                    int end = fromStart + fromSpan;
                    start = clamp(fromStart + moved, Math.max(0, end - MAX), end - MIN);
                    span = end - start;
                } else if (mode == 2) {
                    span = clamp(fromSpan + moved, MIN, Math.min(MAX, ms - start));
                } else if (mode == 3) {
                    start = clamp(fromStart + moved, 0, ms - span);
                } else {
                    base = clamp(fromBase - moved, 0, ms - window);
                    start = clamp(start, base, Math.max(base, base + window - span));
                }
                if (start < base) base = start;
                if (start + span > base + window) base = start + span - window;
                tell();
            }
            return true;
        }

        @Override
        protected void onDraw(Canvas c) {
            float d = getResources().getDisplayMetrics().density, h = getHeight(), top = d * 6f, bottom = h - d * 6f;
            for (int k = base / slot; k * slot < base + window + slot * 2 && k * slot < ms; k++) {
                Bitmap b = thumbs.get(k);
                RectF to = new RectF(x(k * slot), top, x((k + 1) * slot), bottom);
                if (b == null) {
                    p.setColor(0xFF2A2A2A);
                    c.drawRect(to, p);
                } else {
                    int side = Math.min(b.getWidth(), b.getHeight());
                    int bx = (b.getWidth() - side) / 2, by = (b.getHeight() - side) / 2;
                    c.drawBitmap(b, new Rect(bx, by, bx + side, by + side), to, p);
                }
            }
            float left = x(start), right = x(start + span), grip = d * 10f;
            p.setColor(0xA0000000);
            c.drawRect(0, top, left, bottom, p);
            c.drawRect(right, top, getWidth(), bottom, p);
            p.setColor(0xFFFFFFFF);
            c.drawRect(left, top - d * 3f, right, top, p);
            c.drawRect(left, bottom, right, bottom + d * 3f, p);
            c.drawRoundRect(left - grip, top - d * 3f, left, bottom + d * 3f, d * 4f, d * 4f, p);
            c.drawRoundRect(right, top - d * 3f, right + grip, bottom + d * 3f, d * 4f, d * 4f, p);
            float at = x(clamp(head, start, start + span));
            c.drawRect(at - d, 0, at + d, h, p);
            p.setColor(skin.mark);
            c.drawRect(left - grip * 0.6f, h / 2f - d * 8f, left - grip * 0.4f, h / 2f + d * 8f, p);
            c.drawRect(right + grip * 0.4f, h / 2f - d * 8f, right + grip * 0.6f, h / 2f + d * 8f, p);
        }
    }

    private static Bitmap frame(Movie gif, MediaMetadataRetriever video, int time, int side) {
        if (gif == null) return video.getScaledFrameAtTime(time * 1000L, MediaMetadataRetriever.OPTION_CLOSEST, side, side);
        float scale = Math.min(1f, side / (float) Math.max(gif.width(), gif.height()));
        Bitmap b = Bitmap.createBitmap(Math.max(1, (int) (gif.width() * scale)), Math.max(1, (int) (gif.height() * scale)), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.scale(scale, scale);
        gif.setTime(time);
        gif.draw(c, 0, 0);
        return b;
    }

    private static void play(Activity a, CropView preview, Strip strip, File file) {
        MediaMetadataRetriever video = null;
        try {
            if ("image".equals(Walls.sniff(file))) {
                Bitmap still = Walls.decode(file);
                a.runOnUiThread(() -> preview.frame(still));
                return;
            }
            Movie gif = null;
            byte[] safe = "gif".equals(Walls.sniff(file)) ? GifClean.clean(Files.readAllBytes(file.toPath())) : null;
            if (safe != null) gif = Movie.decodeByteArray(safe, 0, safe.length);
            if (gif == null) {
                video = new MediaMetadataRetriever();
                video.setDataSource(file.getPath());
            }
            int from = -1, at = 0;
            long last = System.currentTimeMillis();
            while (strip.open) {
                for (int k = strip.base / strip.slot, n = 0; n < SLOTS + 2 && k * strip.slot < strip.ms; k++, n++) {
                    if (strip.thumbs.containsKey(k)) continue;
                    Bitmap small = frame(gif, video, k * strip.slot, 160);
                    if (small != null) strip.thumbs.put(k, small);
                    break;
                }
                long now = System.currentTimeMillis();
                at = from == strip.start ? (int) ((at + now - last) % Math.max(1, strip.span)) : 0;
                from = strip.start;
                last = now;
                strip.head = from + at;
                Bitmap big = frame(gif, video, from + at, 720);
                a.runOnUiThread(() -> {
                    if (big != null) preview.frame(big);
                    strip.invalidate();
                });
                Thread.sleep(60);
            }
        } catch (Exception | OutOfMemoryError ignored) {
        } finally {
            if (video != null) {
                try {
                    video.release();
                } catch (Exception ignored) {
                }
            }
        }
    }
}
