package com.scboard;
import android.content.Context;
final class Smooth {
    static void force(Context c) {
        if (!c.getSharedPreferences("l", Context.MODE_PRIVATE).getBoolean("anim", true)) return;
        try {
            android.animation.ValueAnimator.class.getMethod("setDurationScale", float.class).invoke(null, 1f);
        } catch (Exception ignored) {
        }
    }
}
