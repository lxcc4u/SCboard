package com.scboard;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ImageDecoder;
import android.graphics.Movie;
import android.graphics.RectF;
import android.media.MediaMetadataRetriever;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

final class Walls {
    static final int OK = 0, BAD = 1, LONG = 2, BIG = 3;
    static final String FOLDER = "walls";
    static final int MAX = 15;
    private static final int LIMIT = 200 * 1024 * 1024, GIF_LIMIT = 60 * 1024 * 1024, VIDEO_MS = 10_000, SLACK = 200, FPS = 12, FRAME_SIDE = 640, LANES = 3, APP_SIDE = 960;

    static File still(Context c) {
        return new File(c.getFilesDir(), "wall");
    }

    static File sharp(Context c) {
        return new File(c.getFilesDir(), "wall.sharp");
    }

    static File frames(Context c) {
        return new File(c.getFilesDir(), "wall.frames");
    }

    static File motion(Context c) {
        return frames(c).exists() ? frames(c) : null;
    }

    static void clear(Context c) {
        still(c).delete();
        sharp(c).delete();
        frames(c).delete();
        c.getSharedPreferences("l", Context.MODE_PRIVATE).edit().remove(Motion.PLACE).remove("wallname").remove("wallpast").apply();
    }

    static String[] bundled(Context c) {
        try {
            String[] names = c.getAssets().list(FOLDER);
            if (names == null) return new String[0];
            java.util.LinkedHashMap<String, String> one = new java.util.LinkedHashMap<>();
            for (String name : names) {
                int dot = name.lastIndexOf('.');
                String base = (dot > 0 ? name.substring(0, dot) : name).toLowerCase(java.util.Locale.ROOT);
                String had = one.get(base);
                if (had == null || !had.endsWith(".mp4")) one.put(base, name);
            }
            return one.values().toArray(new String[0]);
        } catch (IOException e) {
            return new String[0];
        }
    }

    static File picked(Context c) {
        return new File(c.getCacheDir(), "wallpick");
    }

    static int load(Context c, InputStream source) {
        try {
            if (pull(source, picked(c))) return OK;
            picked(c).delete();
            return BIG;
        } catch (IOException | RuntimeException e) {
            picked(c).delete();
            return BAD;
        }
    }

    static boolean tooLong(int ms) {
        return ms > VIDEO_MS + SLACK;
    }

    static int length(File f) {
        MediaMetadataRetriever m = null;
        try {
            String type = sniff(f);
            if ("gif".equals(type)) {
                if (f.length() > GIF_LIMIT) return 0;
                byte[] safe = GifClean.clean(read(f));
                Movie movie = safe == null ? null : Movie.decodeByteArray(safe, 0, safe.length);
                return movie == null ? 0 : movie.duration();
            }
            if (!"video".equals(type)) return 0;
            m = new MediaMetadataRetriever();
            m.setDataSource(f.getPath());
            return number(m, MediaMetadataRetriever.METADATA_KEY_DURATION);
        } catch (IOException | RuntimeException | OutOfMemoryError e) {
            return 0;
        } finally {
            if (m != null) {
                try {
                    m.release();
                } catch (IOException | RuntimeException ignored) {
                }
            }
        }
    }

    static synchronized int apply(Context c, InputStream source, boolean crisp, int start, int span, RectF area, boolean app) {
        int side = app ? APP_SIDE : FRAME_SIDE;
        File raw = new File(c.getCacheDir(), "wallraw");
        File poster = new File(c.getCacheDir(), "wallposter");
        File moving = new File(c.getCacheDir(), "wallmoving");
        try {
            if (!pull(source, raw)) return BIG;
            String type = sniff(raw);
            if (type == null) return BAD;
            boolean animated = !type.equals("image");
            if (type.equals("video")) {
                int result = video(raw, moving, poster, start, span, area, side);
                if (result != OK) return result;
            } else if (animated) {
                if (raw.length() > GIF_LIMIT) return BIG;
                byte[] safe = GifClean.clean(read(raw));
                if (safe == null) return BAD;
                int result = gif(safe, moving, poster, start, span, area, side);
                if (result != OK) return result;
            } else save(cut(decode(raw), area), poster);
            if (app) clearApp(c);
            else clear(c);
            if (animated && !moving.renameTo(app ? appFrames(c) : frames(c))) return BAD;
            if (crisp && !animated && !app) sharp(c).createNewFile();
            return poster.renameTo(app ? app(c) : still(c)) ? OK : BAD;
        } catch (IOException | RuntimeException | OutOfMemoryError e) {
            return BAD;
        } finally {
            raw.delete();
            poster.delete();
            moving.delete();
        }
    }

    private static boolean pull(InputStream in, File to) throws IOException {
        if (in == null) throw new IOException();
        try (OutputStream out = new FileOutputStream(to)) {
            byte[] buffer = new byte[65536];
            int total = 0, n;
            while ((n = in.read(buffer)) > 0) {
                total += n;
                if (total > LIMIT) return false;
                out.write(buffer, 0, n);
            }
        }
        return true;
    }

    private static byte[] read(File f) throws IOException {
        return java.nio.file.Files.readAllBytes(f.toPath());
    }

    static String sniff(File f) throws IOException {
        byte[] h = new byte[12];
        try (InputStream in = new FileInputStream(f)) {
            if (in.readNBytes(h, 0, 12) < 12) return null;
        }
        String s = new String(h, java.nio.charset.StandardCharsets.ISO_8859_1);
        if (s.startsWith("GIF87a") || s.startsWith("GIF89a")) return "gif";
        if (s.startsWith("\u0089PNG") || s.startsWith("\u00FF\u00D8\u00FF")) return "image";
        if (s.startsWith("BM")) return "image";
        if (s.startsWith("RIFF") && s.startsWith("WEBP", 8)) return "image";
        if (s.startsWith("ftyp", 4)) {
            String brand = s.substring(8);
            if (brand.startsWith("hei") || brand.startsWith("mif") || brand.startsWith("avi")) return "image";
            return "video";
        }
        return s.startsWith("\u001AE\u00DF\u00A3") ? "video" : null;
    }

    static Bitmap decode(File f) throws IOException {
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(f), (decoder, info, source) -> {
            int side = Math.max(info.getSize().getWidth(), info.getSize().getHeight());
            if (side > 32768) throw new IllegalArgumentException();
            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            decoder.setTargetSampleSize(Math.max(1, side / 1080));
        });
    }

    private static Bitmap cut(Bitmap b, RectF area) {
        if (area == null) return b;
        int x = Math.max(0, Math.min(b.getWidth() - 2, Math.round(area.left * b.getWidth())));
        int y = Math.max(0, Math.min(b.getHeight() - 2, Math.round(area.top * b.getHeight())));
        int w = Math.max(2, Math.min(b.getWidth() - x, Math.round(area.width() * b.getWidth())));
        int h = Math.max(2, Math.min(b.getHeight() - y, Math.round(area.height() * b.getHeight())));
        return Bitmap.createBitmap(b, x, y, w, h);
    }

    private static void save(Bitmap b, File to) throws IOException {
        try (OutputStream out = new FileOutputStream(to)) {
            if (!b.compress(Bitmap.CompressFormat.WEBP_LOSSY, 85, out)) throw new IOException();
        }
    }

    static File[] history(Context c, boolean app) {
        File[] found = new File(c.getFilesDir(), app ? "apppast" : "past").listFiles(File::isDirectory);
        if (found == null) return new File[0];
        Arrays.sort(found, (a, b) -> b.getName().compareTo(a.getName()));
        return found;
    }

    static String remember(Context c, boolean app) {
        String id = String.valueOf(System.currentTimeMillis());
        File entry = new File(new File(c.getFilesDir(), app ? "apppast" : "past"), id);
        try {
            if (!entry.mkdirs()) return "";
            Files.copy((app ? app(c) : still(c)).toPath(), new File(entry, "still").toPath());
            File moving = app ? appFrames(c) : frames(c);
            if (moving.exists()) Files.copy(moving.toPath(), new File(entry, "frames").toPath());
            if (!app && sharp(c).exists()) new File(entry, "sharp").createNewFile();
        } catch (IOException e) {
            drop(entry);
            return "";
        }
        return id;
    }

    static synchronized int restore(Context c, boolean app, File entry) {
        try {
            File from = new File(entry, "still");
            if (!from.exists()) return BAD;
            File moving = new File(entry, "frames");
            if (app) {
                clearApp(c);
                if (moving.exists()) Files.copy(moving.toPath(), appFrames(c).toPath());
                Files.copy(from.toPath(), app(c).toPath());
                return OK;
            }
            clear(c);
            if (moving.exists()) Files.copy(moving.toPath(), frames(c).toPath());
            if (new File(entry, "sharp").exists()) sharp(c).createNewFile();
            Files.copy(from.toPath(), still(c).toPath());
            return OK;
        } catch (IOException e) {
            return BAD;
        }
    }

    static void drop(File entry) {
        File[] inside = entry.listFiles();
        if (inside != null) for (File f : inside) f.delete();
        entry.delete();
    }

    static File app(Context c) {
        return new File(c.getFilesDir(), "appwall");
    }

    static File appFrames(Context c) {
        return new File(c.getFilesDir(), "appwall.frames");
    }

    static File appMotion(Context c) {
        return appFrames(c).exists() ? appFrames(c) : null;
    }

    static void clearApp(Context c) {
        app(c).delete();
        appFrames(c).delete();
        c.getSharedPreferences("l", Context.MODE_PRIVATE).edit().remove(Motion.APP_PLACE).apply();
    }

    private static byte[] pack(Bitmap frame) throws IOException {
        ByteArrayOutputStream jpeg = new ByteArrayOutputStream(65536);
        if (!frame.compress(Bitmap.CompressFormat.JPEG, 86, jpeg)) throw new IOException();
        return jpeg.toByteArray();
    }

    private static void write(File to, byte[][] frames, int delay) throws IOException {
        try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(to), 65536))) {
            out.writeInt(frames.length);
            out.writeInt(delay);
            for (byte[] frame : frames) {
                out.writeInt(frame.length);
                out.write(frame);
            }
        }
    }

    private static void grab(File from, File poster, byte[][] out, int first, int step, int start, int fw, int fh, RectF area) throws IOException {
        MediaMetadataRetriever m = new MediaMetadataRetriever();
        try {
            m.setDataSource(from.getPath());
            for (int i = first; i < out.length; i += step) {
                Bitmap frame = m.getScaledFrameAtTime(start * 1000L + i * 1_000_000L / FPS, MediaMetadataRetriever.OPTION_CLOSEST, fw, fh);
                if (frame == null) throw new IOException();
                frame = cut(frame, area);
                if (i == 0) save(frame, poster);
                out[i] = pack(frame);
                frame.recycle();
            }
        } finally {
            m.release();
        }
    }

    private static boolean together(File from, File poster, byte[][] out, int start, int fw, int fh, RectF area) {
        ExecutorService pool = Executors.newFixedThreadPool(LANES);
        try {
            ArrayList<Future<?>> jobs = new ArrayList<>();
            for (int lane = 0; lane < LANES; lane++) {
                final int first = lane;
                jobs.add(pool.submit(() -> {
                    grab(from, poster, out, first, LANES, start, fw, fh, area);
                    return null;
                }));
            }
            boolean ok = true;
            for (Future<?> job : jobs) {
                try {
                    job.get();
                } catch (ExecutionException e) {
                    ok = false;
                }
            }
            return ok;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } finally {
            pool.shutdown();
        }
    }

    private static int number(MediaMetadataRetriever m, int key) {
        String v = m.extractMetadata(key);
        return v == null ? 0 : Integer.parseInt(v);
    }

    private static int gif(byte[] data, File to, File poster, int start, int span, RectF area, int side) throws IOException {
        Movie movie = Movie.decodeByteArray(data, 0, data.length);
        if (movie == null || movie.width() <= 0 || movie.height() <= 0) return BAD;
        int ms = movie.duration();
        RectF part = area == null ? new RectF(0f, 0f, 1f, 1f) : area;
        float pw = movie.width() * part.width(), ph = movie.height() * part.height();
        float scale = Math.min(1f, side / Math.max(pw, ph));
        int w = Math.max(2, Math.round(pw * scale)), h = Math.max(2, Math.round(ph * scale));
        int length = Math.max(0, Math.min(Math.min(VIDEO_MS, span), ms - start));
        int step = length < 1500 ? 50 : 1000 / FPS;
        int count = Math.max(1, Math.min(120, (length + step - 1) / step));
        Bitmap frame = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(frame);
        canvas.scale(scale, scale);
        canvas.translate(-part.left * movie.width(), -part.top * movie.height());
        byte[][] frames = new byte[count][];
        for (int i = 0; i < count; i++) {
            frame.eraseColor(0xFF000000);
            movie.setTime(start + i * step);
            movie.draw(canvas, 0, 0);
            if (i == 0) save(frame, poster);
            frames[i] = pack(frame);
        }
        write(to, frames, step);
        return OK;
    }

    private static int video(File from, File to, File poster, int start, int span, RectF area, int side) throws IOException {
        MediaMetadataRetriever m = new MediaMetadataRetriever();
        try {
            m.setDataSource(from.getPath());
            int ms = number(m, MediaMetadataRetriever.METADATA_KEY_DURATION);
            int w = number(m, MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH);
            int h = number(m, MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT);
            if (ms <= 0 || w <= 0 || h <= 0 || Math.max(w, h) > 8192) return BAD;
            int turn = number(m, MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION);
            if (turn == 90 || turn == 270) {
                int swap = w;
                w = h;
                h = swap;
            }
            float share = area == null ? 1f : Math.max(area.width(), area.height());
            float scale = Math.min(1f, side / (Math.max(w, h) * share));
            int fw = Math.max(2, Math.round(w * scale)), fh = Math.max(2, Math.round(h * scale));
            int count = Math.max(1, Math.min(Math.min(VIDEO_MS, span) * FPS / 1000, (ms - start) * FPS / 1000));
            byte[][] frames = new byte[count][];
            if (!together(from, poster, frames, start, fw, fh, area)) grab(from, poster, frames, 0, 1, start, fw, fh, area);
            write(to, frames, 1000 / FPS);
            return OK;
        } finally {
            m.release();
        }
    }
}
