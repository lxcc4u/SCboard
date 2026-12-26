package com.scboard;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class ClipStore {
    static final class Item {
        String t, f, m;
        boolean p;

        boolean media() {
            return f != null;
        }

        boolean video() {
            return m != null && m.startsWith("video/");
        }
    }

    private static final int LIMIT = 30;
    private final Context ctx;
    private final SharedPreferences prefs;
    private final ArrayList<Item> items = new ArrayList<>();

    ClipStore(Context c) {
        ctx = c.getApplicationContext();
        prefs = ctx.getSharedPreferences("l", Context.MODE_PRIVATE);
        load();
    }

    private String cached;

    private void load() {
        String raw = prefs.getString("clips", "[]");
        if (raw.equals(cached)) return;
        cached = raw;
        items.clear();
        try {
            JSONArray a = new JSONArray(raw);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o == null) continue;
                Item it = new Item();
                it.t = o.has("t") ? o.optString("t") : null;
                it.f = o.has("f") ? o.optString("f") : null;
                it.m = o.has("m") ? o.optString("m") : null;
                it.p = o.optBoolean("p");
                if (it.t != null || it.f != null) items.add(it);
            }
        } catch (JSONException ignored) {
        }
    }

    private void persist() {
        JSONArray a = new JSONArray();
        try {
            for (Item it : items) {
                JSONObject o = new JSONObject();
                if (it.t != null) o.put("t", it.t);
                if (it.f != null) o.put("f", it.f);
                if (it.m != null) o.put("m", it.m);
                o.put("p", it.p);
                a.put(o);
            }
        } catch (JSONException ignored) {
        }
        cached = a.toString();
        prefs.edit().putString("clips", cached).apply();
    }

    ArrayList<Item> list() {
        load();
        return items;
    }

    private void trim() {
        int free = 0;
        for (int i = 0; i < items.size(); i++) {
            Item it = items.get(i);
            if (!it.p && ++free > LIMIT) {
                dropFile(it);
                items.remove(i--);
            }
        }
    }

    private void dropFile(Item it) {
        if (it.f != null) new File(ctx.getFilesDir(), "clip_" + it.f).delete();
    }

    void addText(String text) {
        load();
        Item n = new Item();
        n.t = text;
        for (int i = 0; i < items.size(); i++) {
            Item o = items.get(i);
            if (o.t != null && o.t.equals(text)) {
                n.p = o.p;
                items.remove(i);
                break;
            }
        }
        items.add(0, n);
        trim();
        persist();
    }

    static boolean allowed(Context c) {
        if (android.os.Build.VERSION.SDK_INT >= 33) return c.checkSelfPermission("android.permission.READ_MEDIA_IMAGES") == 0 || c.checkSelfPermission("android.permission.READ_MEDIA_VIDEO") == 0;
        return c.checkSelfPermission("android.permission.READ_EXTERNAL_STORAGE") == 0;
    }

    void importRecent(Runnable done) {
        if (!allowed(ctx)) return;
        if (!prefs.getBoolean("shotsOnly", false)) {
            load();
            for (int i = 0; i < items.size(); i++) {
                Item it = items.get(i);
                if (!it.p && it.f != null && it.f.startsWith("ms")) {
                    dropFile(it);
                    items.remove(i--);
                }
            }
            persist();
            prefs.edit().putBoolean("shotsOnly", true).remove("seenMedia").apply();
        }
        android.os.Handler ui = new android.os.Handler(android.os.Looper.getMainLooper());
        new Thread(() -> {
            long since = prefs.getLong("seenMedia", System.currentTimeMillis() / 1000 - 86400);
            ArrayList<String[]> found = new ArrayList<>();
            long newest = since;
            android.net.Uri all = android.provider.MediaStore.Files.getContentUri("external");
            try (android.database.Cursor c = ctx.getContentResolver().query(all, new String[]{"_id", "mime_type", "date_added"},
                    "media_type = 1 AND _data LIKE '%screenshot%' AND date_added > ?", new String[]{String.valueOf(since)}, "date_added DESC")) {
                while (c != null && found.size() < 10 && c.moveToNext()) {
                    String mime = c.getString(1);
                    String ext = android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(mime);
                    newest = Math.max(newest, c.getLong(2));
                    if (ext == null) continue;
                    String name = "ms" + c.getLong(0) + "." + ext;
                    File out = new File(ctx.getFilesDir(), "clip_" + name);
                    try (InputStream in = ctx.getContentResolver().openInputStream(android.content.ContentUris.withAppendedId(all, c.getLong(0)));
                         OutputStream os = new java.io.FileOutputStream(out)) {
                        copy(in, os);
                        found.add(0, new String[]{name, mime});
                    } catch (Exception e) {
                        out.delete();
                    }
                }
            } catch (RuntimeException ignored) {
                return;
            }
            final long mark = newest;
            ui.post(() -> {
                if (prefs.getLong("seenMedia", 0) >= mark) return;
                prefs.edit().putLong("seenMedia", mark).apply();
                for (String[] f : found) addMedia(f[0], f[1]);
                if (!found.isEmpty()) done.run();
            });
        }).start();
    }

    void addMedia(String file, String mime) {
        load();
        Item n = new Item();
        n.f = file;
        n.m = mime;
        items.add(0, n);
        trim();
        persist();
    }

    void toggle(Item it) {
        it.p = !it.p;
        persist();
    }

    void remove(Item it) {
        dropFile(it);
        items.remove(it);
        persist();
    }

    void clearUnpinned() {
        for (int i = 0; i < items.size(); i++) {
            Item it = items.get(i);
            if (!it.p) {
                dropFile(it);
                items.remove(i--);
            }
        }
        persist();
    }

    static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] b = new byte[8192];
        long total = 0;
        for (int n; (n = in.read(b)) > 0; ) {
            if ((total += n) > 50_000_000L) throw new IOException("big");
            out.write(b, 0, n);
        }
    }

    Bitmap thumb(Item it) {
        String path = new File(ctx.getFilesDir(), "clip_" + it.f).getPath();
        try {
            if (it.video()) {
                MediaMetadataRetriever m = new MediaMetadataRetriever();
                m.setDataSource(path);
                Bitmap b = m.getFrameAtTime();
                m.release();
                if (b == null) return null;
                int h = Math.max(1, b.getHeight() * 320 / Math.max(1, b.getWidth()));
                return Bitmap.createScaledBitmap(b, 320, h, true);
            }
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, o);
            o.inSampleSize = Math.max(1, Math.max(o.outWidth, o.outHeight) / 360);
            o.inJustDecodeBounds = false;
            return BitmapFactory.decodeFile(path, o);
        } catch (Exception e) {
            return null;
        }
    }
}
