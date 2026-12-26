package com.scboard;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.File;

final class Theme {
    static final class P {
        final String name;
        final int top, bottom, a, b, c, text, accent, onAccent;
        final boolean dark;

        P(String name, int top, int bottom, int a, int b, int c, int text, int accent, int onAccent, boolean dark) {
            this.name = name;
            this.top = top;
            this.bottom = bottom;
            this.a = a;
            this.b = b;
            this.c = c;
            this.text = text;
            this.accent = accent;
            this.onAccent = onAccent;
            this.dark = dark;
        }
    }

    static final P[] ALL = {
        new P("White", 0xFFF7F9FD, 0xFFE4E9F3, 0xFFD3DBEE, 0xFFFFFFFF, 0xFFC4CEE4, 0xFF16181D, 0xFF1C1C1E, 0xFFFFFFFF, false),
        new P("Silver", 0xFFECEEF2, 0xFFD6DAE2, 0xFFC3C9D6, 0xFFFFFFFF, 0xFFB5BCCB, 0xFF14161A, 0xFF2A2D34, 0xFFFFFFFF, false),
        new P("Frost", 0xFFEAF2FF, 0xFFD6E3F7, 0xFFBBD3F5, 0xFFFFFFFF, 0xFFC9DAF2, 0xFF16202E, 0xFF3D7BFF, 0xFFFFFFFF, false),
        new P("Midnight", 0xFF0A1440, 0xFF17276A, 0xFF2A3F8F, 0xFF1D2E72, 0xFF3A52A8, 0xFFFFFFFF, 0xFFAFC2FF, 0xFF0A1440, true),
        new P("Obsidian", 0xFF000000, 0xFF000000, 0xFF0E0E0E, 0xFF000000, 0xFF0A0A0A, 0xFFFFFFFF, 0xFFFFFFFF, 0xFF000000, true),
        new P("Blue", 0xFF0A2F8F, 0xFF1560E0, 0xFF3D8BFF, 0xFF1E6BFF, 0xFF7FB6FF, 0xFFFFFFFF, 0xFF2F7BFF, 0xFFFFFFFF, true),
        new P("Pure White", 0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF, 0xFF111111, 0xFFFFFFFF, 0xFF111111, false),
        new P("Red", 0xFF3A0508, 0xFF8F1018, 0xFFC0222B, 0xFFA3131C, 0xFFE0545A, 0xFFFFFFFF, 0xFFFF4D57, 0xFFFFFFFF, true)
    };

    private static final int[] WAVES = {0xFFFFFFFF, 0xFFB4BCCB, 0xFF3D7BFF, 0xFF3A55C4, 0xFF000000, 0xFF2F7BFF, 0xFFFFFFFF, 0xFFFF4D57};

    static int wave(int i) {
        return WAVES[Math.max(0, Math.min(WAVES.length - 1, i))];
    }

    static void tidy(android.content.SharedPreferences prefs) {
        if (prefs.getBoolean("themes8", false)) return;
        int old = prefs.getInt("theme", 0);
        prefs.edit().putInt("theme", old == 7 ? 2 : old == 8 ? 7 : old).putBoolean("themes8", true).apply();
    }

    static P palette(int i) {
        return ALL[Math.max(0, Math.min(ALL.length - 1, i))];
    }

    static Bitmap wallpaper(Context c) {
        File f = new File(c.getFilesDir(), "wall");
        if (!f.exists()) return null;
        try {
            Bitmap src = BitmapFactory.decodeFile(f.getPath());
            if (src == null) return null;
            if (Walls.sharp(c).exists()) return src;
            int w = Math.max(12, src.getWidth() / 16);
            int h = Math.max(12, src.getHeight() / 16);
            Bitmap small = Bitmap.createScaledBitmap(src, w, h, true);
            if (small != src) src.recycle();
            return small;
        } catch (RuntimeException e) {
            return null;
        }
    }

    static long wallStamp(Context c) {
        return new File(c.getFilesDir(), "wall").lastModified();
    }
}
