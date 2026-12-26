package com.scboard;

import android.app.Activity;
import android.content.Context;
import android.inputmethodservice.InputMethodService;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.TextView;

final class Notice {
    private static View shown;
    private static Runnable remove;

    static void show(Activity a, Skin s, String text, boolean longer) {
        clear();
        ViewGroup decor = (ViewGroup) a.getWindow().getDecorView();
        View view = build(a, s, text);
        FrameLayout.LayoutParams at = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        android.view.WindowInsets insets = decor.getRootWindowInsets();
        int bar = insets == null ? 0 : insets.getSystemWindowInsetBottom();
        at.setMargins(Ui.dp(a, 24), 0, Ui.dp(a, 24), bar + Ui.dp(a, 20));
        decor.addView(view, at);
        run(view, () -> decor.removeView(view), longer);
    }

    static void show(InputMethodService ime, Skin s, String text) {
        clear();
        if (ime.getWindow().getWindow() == null) return;
        View decor = ime.getWindow().getWindow().getDecorView();
        if (decor.getWindowToken() == null) return;
        View view = build(ime, s, text);
        PopupWindow popup = new PopupWindow(view, -2, -2);
        popup.setTouchable(false);
        popup.showAtLocation(decor, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL, 0, Ui.dp(ime, 48));
        run(view, popup::dismiss, false);
    }

    private static View build(Context c, Skin s, String text) {
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(c, 12), Ui.dp(c, 10), Ui.dp(c, 18), Ui.dp(c, 10));
        android.graphics.drawable.GradientDrawable back = Ui.solid(c, Updater.surface(s), 24);
        back.setStroke(Ui.dp(c, 1), s.hair);
        row.setBackground(back);
        ImageView logo = new ImageView(c);
        logo.setImageBitmap(Updater.logo(c));
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(Ui.dp(c, 28), Ui.dp(c, 28));
        size.setMarginEnd(Ui.dp(c, 10));
        row.addView(logo, size);
        TextView label = Ui.text(c, s, text, 14f, s.text);
        label.setMaxWidth(c.getResources().getDisplayMetrics().widthPixels - Ui.dp(c, 120));
        row.addView(label);
        return row;
    }

    private static void run(View view, Runnable gone, boolean longer) {
        shown = view;
        remove = gone;
        view.setAlpha(0f);
        view.animate().alpha(1f).setDuration(180).start();
        view.postDelayed(() -> {
            if (shown != view) return;
            view.animate().alpha(0f).setDuration(220).withEndAction(() -> {
                if (shown == view) clear();
            }).start();
        }, longer ? 3500 : 2000);
    }

    private static void clear() {
        Runnable gone = remove;
        remove = null;
        shown = null;
        if (gone == null) return;
        try {
            gone.run();
        } catch (IllegalArgumentException ignored) {
        }
    }
}
