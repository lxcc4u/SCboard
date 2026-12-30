package com.scboard;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ImageDecoder;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.media.MediaMetadataRetriever;
import android.os.SystemClock;
import android.view.View;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class WallThumb extends View {
    static boolean hold, live;
    private static final int STEPS = 10, STEP_MS = 100, WIDE = 256, HIGH = 160;
    private static final ConcurrentHashMap<String, Bitmap[]> CACHE = new ConcurrentHashMap<>();
    private static final ExecutorService WORK = Executors.newFixedThreadPool(3);
    private static final java.util.Set<String> PENDING = ConcurrentHashMap.newKeySet();

    private final String key, label;
    private final Skin skin;
    private final boolean selected;
    private final long born;
    private final Context app;
    private final String file;
    private final File entry;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Path clip = new Path();
    private final Rect from = new Rect();
    private final RectF to = new RectF();

    WallThumb(Context c, Skin skin, String file, boolean selected, boolean fresh) {
        this(c, skin, file, null, selected, fresh);
    }

    WallThumb(Context c, Skin skin, File entry, boolean selected, boolean fresh) {
        this(c, skin, null, entry, selected, fresh);
    }

    private WallThumb(Context c, Skin skin, String file, File entry, boolean selected, boolean fresh) {
        super(c);
        paint.setTypeface(Fonts.get(c));
        this.skin = skin;
        this.selected = selected;
        born = fresh ? SystemClock.uptimeMillis() : 0L;
        if (file == null) {
            key = "past:" + entry.getPath();
            label = L.t(c, "Custom");
        } else {
            key = file;
            int dot = file.lastIndexOf('.');
            String base = dot > 0 ? file.substring(0, dot) : file;
            label = L.t(c, Character.toUpperCase(base.charAt(0)) + base.substring(1));
        }
        setContentDescription(label);
        setSelected(selected);
        setClickable(true);
        Ui.press(this);
        app = c.getApplicationContext();
        this.file = file;
        this.entry = entry;
    }

    private void load() {
        if (!live || CACHE.containsKey(key) || !PENDING.add(key)) return;
        WORK.execute(() -> {
            Bitmap[] frames = file == null ? own(entry) : bundled(app, file, key);
            CACHE.put(key, frames != null ? frames : new Bitmap[0]);
            PENDING.remove(key);
            postInvalidate();
        });
    }

    private boolean ready() {
        return CACHE.get(key) != null;
    }

    @Override
    public boolean dispatchTouchEvent(android.view.MotionEvent e) {
        return !ready() || super.dispatchTouchEvent(e);
    }

    @Override
    public boolean performClick() {
        if (!ready() || selected) return true;
        return super.performClick();
    }

    @Override
    public boolean performLongClick() {
        if (!ready()) return true;
        return super.performLongClick();
    }

    static void forget(File entry) {
        CACHE.remove("past:" + entry.getPath());
    }

    private static Bitmap still(ImageDecoder.Source source) throws IOException {
        return ImageDecoder.decodeBitmap(source, (decoder, info, src) -> {
            float s = Math.max(WIDE / (float) info.getSize().getWidth(), HIGH / (float) info.getSize().getHeight());
            decoder.setTargetSize(Math.max(1, Math.round(info.getSize().getWidth() * s)), Math.max(1, Math.round(info.getSize().getHeight() * s)));
        });
    }

    private static Bitmap[] own(File entry) {
        try {
            File moving = new File(entry, "frames");
            if (!moving.exists()) return new Bitmap[]{still(ImageDecoder.createSource(new File(entry, "still")))};
            try (DataInputStream in = new DataInputStream(new FileInputStream(moving))) {
                int count = Math.min(STEPS + 2, in.readInt());
                in.readInt();
                if (count < 1) return null;
                BitmapFactory.Options half = new BitmapFactory.Options();
                half.inSampleSize = 2;
                Bitmap[] frames = new Bitmap[count];
                for (int i = 0; i < count; i++) {
                    int size = in.readInt();
                    if (size < 1 || size > 2_000_000) return null;
                    byte[] data = new byte[size];
                    in.readFully(data);
                    frames[i] = BitmapFactory.decodeByteArray(data, 0, size, half);
                    if (frames[i] == null) return null;
                }
                return frames;
            }
        } catch (IOException | RuntimeException | OutOfMemoryError e) {
            return null;
        }
    }

    private static Bitmap[] bundled(Context c, String file, String key) {
        String path = Walls.FOLDER + "/" + file;
        try {
            if (!file.endsWith(".mp4")) return new Bitmap[]{still(ImageDecoder.createSource(c.getAssets(), path))};
            MediaMetadataRetriever m = new MediaMetadataRetriever();
            try (AssetFileDescriptor fd = c.getAssets().openFd(path)) {
                m.setDataSource(fd.getFileDescriptor(), fd.getStartOffset(), fd.getLength());
                Bitmap[] frames = new Bitmap[STEPS];
                for (int i = 0; i < STEPS; i++) {
                    frames[i] = m.getScaledFrameAtTime(i * STEP_MS * 1000L, MediaMetadataRetriever.OPTION_CLOSEST, WIDE, HIGH);
                    if (frames[i] == null) return null;
                }
                return frames;
            } finally {
                m.release();
            }
        } catch (IOException | RuntimeException | OutOfMemoryError e) {
            return null;
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        float d = getResources().getDisplayMetrics().density;
        float w = getWidth() - d * 4f, top = d * 4f, h = getHeight() - d * 22f, round = d * 14f;
        to.set(0, top, w, h);
        clip.reset();
        clip.addRoundRect(to, round, round, Path.Direction.CW);
        c.save();
        c.clipPath(clip);
        c.drawColor(skin.text & 0x00FFFFFF | 0x0F000000);
        Bitmap[] frames = CACHE.get(key);
        if (frames == null) {
            load();
            Spin.draw(c, w / 2f, (top + h) / 2f, d);
            postInvalidateDelayed(16);
        } else if (frames.length > 0) {
            Bitmap b = frames[(int) (SystemClock.uptimeMillis() / STEP_MS % frames.length)];
            float s = Math.max(w / b.getWidth(), h / b.getHeight());
            int sw = (int) (w / s), sh = (int) (h / s);
            int x = (b.getWidth() - sw) / 2, y = (b.getHeight() - sh) / 2;
            from.set(x, y, x + sw, y + sh);
            c.drawBitmap(b, from, to, paint);
            if (frames.length > 1) postInvalidateDelayed(STEP_MS);
        }
        c.restore();
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(d);
        paint.setColor(skin.hair);
        float in = paint.getStrokeWidth() / 2f;
        c.drawRoundRect(in, top + in, w - in, h - in, round - in, round - in, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(selected && !hold && ready() ? skin.text : skin.sub);
        paint.setFakeBoldText(selected && !hold && ready());
        paint.setTextSize(d * 12f);
        paint.setTextAlign(Paint.Align.CENTER);
        c.drawText(label, w / 2f, h + d * 16f, paint);
        paint.setFakeBoldText(false);
        if (selected && !hold && ready()) check(c, d);
    }

    private void check(Canvas c, float d) {
        float t = born == 0L ? 1f : Math.min(1f, (SystemClock.uptimeMillis() - born) / 300f);
        int alpha = (int) (255 * t);
        float r = d * 8f, cx = getWidth() - r, cy = r;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(skin.mark);
        paint.setAlpha(alpha);
        c.drawCircle(cx, cy, r, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(d * 1.6f);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(skin.onAccent);
        paint.setAlpha(alpha);
        c.drawLine(cx - r * 0.45f, cy, cx - r * 0.1f, cy + r * 0.34f, paint);
        c.drawLine(cx - r * 0.1f, cy + r * 0.34f, cx + r * 0.46f, cy - r * 0.3f, paint);
        paint.setAlpha(255);
        if (t < 1f) postInvalidateOnAnimation();
    }
}
