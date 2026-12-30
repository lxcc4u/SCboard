package com.scboard;

import android.content.Context;
import android.graphics.Color;

final class Skin {
    final Theme.P p;
    final boolean dark, wall;
    boolean black, mono;
    int ink, inkSub;
    int text, sub;
    final int accent, onAccent, mark;
    int keyTop, keyBot, fnTop, fnBot, rimTop, rimMid, rimBot, shadow, bubble, pop, cardTop, cardBot, hair;

    Skin(Context c, int theme, boolean wall) {
        this.p = Theme.palette(theme);
        black = p.name.equals("Dark");
        this.wall = wall;
        this.dark = p.dark || wall && !p.name.equals("Pure White");
        this.accent = p.accent;
        this.mark = p.name.equals("Pure White") ? 0xFF9AA3B2 : p.accent;
        this.onAccent = p.onAccent;
        if (dark) {
            keyTop = mix(p.bottom, 0xFFFFFFFF, 0.24f);
            keyBot = mix(p.bottom, 0xFFFFFFFF, 0.20f);
            fnTop = mix(p.bottom, 0xFFFFFFFF, 0.14f);
            fnBot = mix(p.bottom, 0xFFFFFFFF, 0.11f);
            rimTop = 0x40FFFFFF;
            rimMid = 0x20FFFFFF;
            rimBot = 0x40FFFFFF;
            shadow = 0x38000000;
            text = 0xFFFFFFFF;
            sub = black ? 0xFFFFFFFF : 0xB8FFFFFF;
            bubble = mix(p.bottom, 0xFFFFFFFF, 0.22f) & 0x00FFFFFF | 0xF4000000;
            hair = 0x24FFFFFF;
        } else {
            boolean pure = p.name.equals("Pure White");
            keyTop = pure ? 0xFFF1F2F5 : 0xFFFFFFFF;
            keyBot = pure ? 0xFFEDEFF3 : 0xFFFBFCFF;
            fnTop = pure ? 0xFFE3E5EA : mix(p.bottom, p.c, 0.6f);
            fnBot = pure ? 0xFFDFE2E8 : mix(p.bottom, p.c, 0.8f);
            rimTop = 0xFFFFFFFF;
            rimMid = 0x70FFFFFF;
            rimBot = 0xA0FFFFFF;
            shadow = 0x1C24324F;
            text = p.text;
            sub = (p.text & 0x00FFFFFF) | 0xA0000000;
            bubble = 0xFFFFFFFF;
            hair = 0x2216202E;
        }
        if (black) {
            keyTop = keyBot = 0xFF6B6B6B;
            fnTop = fnBot = 0xFF464646;
            shadow = 0x66000000;
            bubble = 0xFF6B6B6B;
        }
        ink = text;
        inkSub = sub;
        mono = p.name.equals("Mauve") || p.name.equals("Noir Mauve");
        if (mono) {
            boolean night = p.dark;
            keyTop = night ? 0xFFF6E9F2 : 0xFF2B2127;
            keyBot = night ? 0xFFDFC8D8 : 0xFF140F13;
            fnTop = night ? 0xFFD2B5C8 : 0xFF45353F;
            fnBot = night ? 0xFFBC9BB0 : 0xFF2C2128;
            ink = night ? 0xFF171015 : 0xFFF4E3EF;
            inkSub = alpha(ink, 0.65f);
            text = wall ? 0xFFFFFFFF : p.text;
            sub = alpha(text, 0.68f);
            hair = night ? 0x30FFFFFF : 0x26FFFFFF;
            shadow = night ? 0x70000000 : 0x40301828;
            bubble = night || wall ? 0xF4302329 : 0xFFFBF4F9;
        }
        pop = !dark && !p.name.equals("Pure White") ? mix(p.bottom, p.c, 0.35f) : bubble;
        float solid = Math.max(0.25f, 1f - c.getSharedPreferences("l", Context.MODE_PRIVATE).getInt("keyclear", black ? 0 : 56) / 100f);
        cardTop = alpha(black ? 0xFF000000 : mono ? bubble : keyTop, solid);
        cardBot = alpha(black ? 0xFF000000 : mono ? bubble : keyBot, solid);
    }

    static int mix(int a, int b, float t) {
        int r = (int) (Color.red(a) + (Color.red(b) - Color.red(a)) * t);
        int g = (int) (Color.green(a) + (Color.green(b) - Color.green(a)) * t);
        int bl = (int) (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t);
        return Color.argb(255, r, g, bl);
    }

    static int alpha(int color, float a) {
        return (color & 0x00FFFFFF) | (Math.max(0, Math.min(255, (int) (a * 255f))) << 24);
    }
}
