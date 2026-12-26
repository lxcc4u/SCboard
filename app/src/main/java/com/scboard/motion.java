package com.scboard;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.HashMap;

final class Motion {
    static final String PLACE = "wallpos", APP_PLACE = "appwallpos", FADE = "wallfade";
    private static final long FADE_MS = 600, REVEAL_MS = 220;
    private static final class Kept {
        long stamp;
        volatile byte[][] data;
        volatile int delay;
        Bitmap frame;
    }

    private static final HashMap<String, Kept> CACHE = new HashMap<>();
    private final Kept kept;
    private final String place;

    private final File file;
    private final Runnable redraw;
    private final SharedPreferences prefs;
    private final long stamp;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint veil = new Paint();
    private HandlerThread thread;
    private Bitmap frame;
    private long start, revealed, total;
    private boolean failed, waiting;

    Motion(Context c, File file, Runnable redraw) {
        this.file = file;
        this.redraw = redraw;
        prefs = c.getSharedPreferences("l", Context.MODE_PRIVATE);
        stamp = file.lastModified();
        place = file.getName().startsWith("app") ? APP_PLACE : PLACE;
        Kept found = CACHE.get(file.getPath());
        if (found == null || found.stamp != stamp) {
            found = new Kept();
            found.stamp = stamp;
            CACHE.put(file.getPath(), found);
        }
        kept = found;
        if (kept.frame != null) {
            frame = kept.frame;
            revealed = -REVEAL_MS;
        }
    }

    boolean loading() {
        return frame == null && !failed;
    }

    boolean broken() {
        return failed;
    }

    boolean covering() {
        return frame != null && reveal() >= 1f;
    }

    private float reveal() {
        return Math.min(1f, (SystemClock.uptimeMillis() - revealed) / (float) REVEAL_MS);
    }

    void draw(Canvas c, Rect b, int alpha) {
        if (thread == null && !failed) begin();
        if (frame == null) return;
        float in = reveal();
        float s = Math.max(b.width() / (float) frame.getWidth(), b.height() / (float) frame.getHeight());
        int save = c.save();
        c.translate(b.left + (b.width() - frame.getWidth() * s) / 2f, b.top + (b.height() - frame.getHeight() * s) / 2f);
        c.scale(s, s);
        paint.setAlpha((int) (alpha * in));
        c.drawBitmap(frame, 0, 0, paint);
        c.restoreToCount(save);
        float shown = shown();
        if (shown < 1f) {
            veil.setColor(0xFF0B0F18);
            veil.setAlpha((int) (alpha * (1f - shown)));
            c.drawRect(b, veil);
        }
        if (in < 1f && !waiting) {
            waiting = true;
            main.postDelayed(() -> {
                waiting = false;
                redraw.run();
            }, 16);
        }
    }

    private float shown() {
        if (!prefs.getBoolean(FADE, true) || total < 4000) return 1f;
        long at = (SystemClock.uptimeMillis() - start) % total;
        float k = Math.max(0f, Math.min(1f, Math.min(at, total - at) / (float) FADE_MS));
        return k * k * (3f - 2f * k);
    }

    private void begin() {
        final HandlerThread own = new HandlerThread("wall");
        thread = own;
        total = 0;
        own.start();
        final Handler work = new Handler(own.getLooper());
        work.post(() -> {
            final byte[][] data;
            final int delay;
            if (kept.data != null) {
                delay = kept.delay;
                data = kept.data;
            } else {
                try (DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(file), 65536))) {
                    int count = in.readInt();
                    delay = Math.max(40, in.readInt());
                    if (count < 1 || count > 200) throw new IOException();
                    data = new byte[count][];
                    for (int i = 0; i < count; i++) {
                        int size = in.readInt();
                        if (size < 1 || size > 2_000_000) throw new IOException();
                        data[i] = new byte[size];
                        in.readFully(data[i]);
                    }
                } catch (IOException | OutOfMemoryError e) {
                    main.post(() -> {
                        failed = true;
                        redraw.run();
                    });
                    return;
                }
                kept.delay = delay;
                kept.data = data;
            }
            final long length = (long) delay * data.length;
            final long from = SystemClock.uptimeMillis();
            final long begun = from - Math.max(0, prefs.getLong(place, 0)) % length;
            main.post(() -> {
                if (thread != own) return;
                start = begun;
                total = length;
            });
            work.post(new Runnable() {
                private int last = -1;
                private long saved = from;

                @Override
                public void run() {
                    if (thread != own) return;
                    long now = SystemClock.uptimeMillis();
                    long at = (now - begun) % length;
                    int index = (int) (at / delay);
                    boolean fading = prefs.getBoolean(FADE, true)
                        && length >= 4000 && (at < FADE_MS || length - at < FADE_MS);
                    if (index != last) {
                        Bitmap next = BitmapFactory.decodeByteArray(data[index], 0, data[index].length);
                        if (next != null) {
                            last = index;
                            next.prepareToDraw();
                            main.post(() -> {
                                if (thread != own) return;
                                if (frame == null) revealed = SystemClock.uptimeMillis();
                                frame = next;
                                redraw.run();
                            });
                        }
                    } else if (fading) main.post(redraw);
                    if (now - saved > 1000) {
                        saved = now;
                        prefs.edit().putLong(place, at).apply();
                    }
                    if (data.length > 1) work.postDelayed(this, fading ? 33 : delay - at % delay);
                    else if (fading) work.postDelayed(this, 33);
                }
            });
        });
    }

    void stop() {
        HandlerThread own = thread;
        if (own == null) return;
        thread = null;
        own.quit();
        if (total > 0) prefs.edit().putLong(place, (SystemClock.uptimeMillis() - start) % total).apply();
        if (frame != null) kept.frame = frame;
    }
}
