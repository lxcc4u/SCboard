package com.scboard;
import android.content.Context;
import android.graphics.Typeface;
final class Fonts {
    private static Typeface face;
    static Typeface get(Context c) {
        if (face == null) face = Typeface.createFromAsset(c.getAssets(), "keyfont.ttf");
        return face;
    }
}
