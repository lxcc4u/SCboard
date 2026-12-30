package com.scboard;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

final class LookPanel extends LinearLayout {
    interface Listener {
        void ui(String code);

        void theme(int index, View from);


        void glass(String key, int value);

        void snow(boolean on);

        void liquid(boolean on);
    }

    private final Skin s;
    private final Context ctx;
    private final ScrollView sv;
    private final HorizontalScrollView hs;

    private final int themeNow;
    private View themeView;

    LookPanel(Context c, Skin skin, int theme, int bgClear, int keyClear, int blur, boolean blurOk, boolean snow, boolean liquid, Listener l) {
        super(c);
        this.ctx = c;
        this.s = skin;
        themeNow = theme;
        setOrientation(VERTICAL);
        setPadding(Ui.dp(c, 10), Ui.dp(c, 2), Ui.dp(c, 10), Ui.dp(c, 4));

        LinearLayout head = new LinearLayout(c);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(Ui.text(c, s, "Look", 22f, s.text), new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));
        addView(head, new LayoutParams(LayoutParams.MATCH_PARENT, Ui.dp(c, 44)));

        sv = new ScrollView(c);
        sv.setVerticalScrollBarEnabled(false);
        sv.setOverScrollMode(OVER_SCROLL_NEVER);
        LinearLayout body = new LinearLayout(c);
        body.setOrientation(VERTICAL);
        sv.addView(body, new FrameLayout.LayoutParams(-1, -2));
        addView(sv, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));

        slider(body, "Background transparency", "bgclear", bgClear, l);
        slider(body, "Key transparency", "keyclear", keyClear, l);
        slider(body, blurOk ? "Blur" : "Blur (turned off by this phone)", "blur", blur, l);

        LinearLayout snowRow = new LinearLayout(c);
        snowRow.setGravity(Gravity.CENTER_VERTICAL);
        snowRow.setPadding(Ui.dp(c, 4), Ui.dp(c, 4), Ui.dp(c, 4), Ui.dp(c, 4));
        snowRow.addView(Ui.text(c, s, "Snow", 14f, s.text), new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));
        Ui.Toggle sw = new Ui.Toggle(c, s, snow);
        sw.setListener(l::snow);
        snowRow.addView(sw);
        body.addView(snowRow, new LayoutParams(LayoutParams.MATCH_PARENT, Ui.dp(c, 44)));
        slider(body, "Snow speed", "snowspeed", c.getSharedPreferences("l", Context.MODE_PRIVATE).getInt("snowspeed", 40), l);

        LinearLayout glassRow = new LinearLayout(c);
        glassRow.setGravity(Gravity.CENTER_VERTICAL);
        glassRow.setPadding(Ui.dp(c, 4), Ui.dp(c, 4), Ui.dp(c, 4), Ui.dp(c, 4));
        glassRow.addView(Ui.text(c, s, "Liquid glass", 14f, s.text), new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));
        Ui.Toggle glassSwitch = new Ui.Toggle(c, s, liquid);
        glassSwitch.setListener(l::liquid);
        glassRow.addView(glassSwitch);
        body.addView(glassRow, new LayoutParams(LayoutParams.MATCH_PARENT, Ui.dp(c, 44)));

        TextView t1 = Ui.text(c, s, "Theme", 14f, s.sub);
        t1.setPadding(Ui.dp(c, 4), Ui.dp(c, 4), 0, Ui.dp(c, 6));
        body.addView(t1);
        hs = new HorizontalScrollView(c);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setOverScrollMode(OVER_SCROLL_NEVER);
        LinearLayout dots = new LinearLayout(c);
        dots.setPadding(Ui.dp(c, 2), Ui.dp(c, 2), Ui.dp(c, 2), Ui.dp(c, 6));
        for (int i = 0; i < Theme.ALL.length; i++) {
            final int index = i;
            ThemePreview d = new ThemePreview(c, i, i == theme);
            d.setOnClickListener(v -> l.theme(index, v));
            LayoutParams dp = new LayoutParams(Ui.dp(c, 46), Ui.dp(c, 38));
            dp.rightMargin = Ui.dp(c, 6);
            dots.addView(d, dp);
            if (i == theme) themeView = d;
        }
        hs.addView(dots);
        body.addView(hs, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

    }

    void restore(LookPanel old) {
        final int y = old.sv.getScrollY(), x = old.hs.getScrollX();
        getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
            public boolean onPreDraw() {
                getViewTreeObserver().removeOnPreDrawListener(this);
                sv.scrollTo(0, y);
                hs.scrollTo(x, 0);
                if (old.themeNow != themeNow && themeView != null) {
                    hs.smoothScrollTo(themeView.getLeft() + themeView.getWidth() / 2 - hs.getWidth() / 2, 0);
                    sv.smoothScrollTo(0, hs.getTop() + hs.getHeight() / 2 - sv.getHeight() / 2);
                }
                return true;
            }
        });
    }

    private void slider(LinearLayout body, String title, final String key, int value, final Listener l) {
        final TextView label = Ui.text(ctx, s, L.t(ctx, title) + "  " + value + "%", 14f, s.sub);
        label.setPadding(Ui.dp(ctx, 4), Ui.dp(ctx, 4), 0, 0);
        body.addView(label);
        SeekBar bar = new SeekBar(ctx);
        bar.setMax(100);
        bar.setProgress(value);
        bar.setProgressTintList(ColorStateList.valueOf(s.mark));
        bar.setThumbTintList(ColorStateList.valueOf(s.mark));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar b, int progress, boolean fromUser) {
                if (!fromUser) return;
                label.setText(L.t(ctx, title) + "  " + progress + "%");
                l.glass(key, progress);
            }

            public void onStartTrackingTouch(SeekBar b) {
            }

            public void onStopTrackingTouch(SeekBar b) {
            }
        });
        body.addView(bar, new LayoutParams(LayoutParams.MATCH_PARENT, Ui.dp(ctx, 36)));
    }
}
