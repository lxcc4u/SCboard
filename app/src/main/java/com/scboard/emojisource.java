package com.scboard;

import android.content.Context;
import android.graphics.Paint;
import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.FileOutputStream;
import java.io.FileInputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

final class EmojiSource {
    private static final String ADDRESS = "https://www.unicode.org/Public/emoji/latest/emoji-test.txt";
    private static final long FRESH = 30L * 24 * 60 * 60 * 1000;
    private static final List<String> GROUPS = Arrays.asList("Smileys & Emotion", "People & Body", "Animals & Nature",
        "Food & Drink", "Activities", "Travel & Places", "Objects", "Symbols");
    private static boolean asked;

    static InputStream open(Context c) throws IOException {
        File saved = new File(c.getFilesDir(), "emoji.cache");
        refresh(c.getApplicationContext(), saved);
        return saved.exists() ? new FileInputStream(saved) : c.getAssets().open("emoji.txt");
    }

    private static synchronized void refresh(Context c, File saved) {
        if (asked || System.currentTimeMillis() - saved.lastModified() < FRESH) return;
        asked = true;
        new Thread(() -> {
            File part = new File(c.getFilesDir(), "emoji.part");
            try {
                HttpURLConnection h = (HttpURLConnection) new URL(ADDRESS).openConnection();
                h.setConnectTimeout(8000);
                h.setReadTimeout(15000);
                if (h.getResponseCode() != 200) return;
                StringBuilder[] lines = new StringBuilder[GROUPS.size()];
                for (int i = 0; i < lines.length; i++) lines[i] = new StringBuilder();
                Paint paint = new Paint();
                try (BufferedReader in = new BufferedReader(new InputStreamReader(h.getInputStream(), StandardCharsets.UTF_8))) {
                    String row;
                    int group = -1, total = 0;
                    while ((row = in.readLine()) != null && (total += row.length()) < 3_000_000) {
                        if (row.startsWith("# group:")) group = GROUPS.indexOf(row.substring(8).trim());
                        int split = row.indexOf(';');
                        if (group < 0 || split < 0 || row.startsWith("#") || !row.substring(split).startsWith("; fully-qualified")) continue;
                        StringBuilder emoji = new StringBuilder();
                        boolean toned = false;
                        for (String hex : row.substring(0, split).trim().split(" ")) {
                            int point = Integer.parseInt(hex, 16);
                            toned |= point >= 0x1F3FB && point <= 0x1F3FF;
                            emoji.appendCodePoint(point);
                        }
                        if (!toned && paint.hasGlyph(emoji.toString())) lines[group].append(emoji).append(' ');
                    }
                }
                for (StringBuilder line : lines) if (line.length() == 0) return;
                try (OutputStream out = new FileOutputStream(part)) {
                    for (StringBuilder line : lines) out.write((line.toString().trim() + "\n").getBytes(StandardCharsets.UTF_8));
                }
                part.renameTo(saved);
            } catch (IOException | RuntimeException ignored) {
            } finally {
                part.delete();
            }
        }).start();
    }
}
