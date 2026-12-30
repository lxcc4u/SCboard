package com.scboard;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.io.InputStream;

public class settingsactivity extends Activity {
    private SharedPreferences prefs;
    private Skin skin;
    private LinearLayout list, top;
    private GlassDrawable glass;
    private ScrollView scroll;
    private HorizontalScrollView themeRow;
    private View themeView;
    private boolean follow;
    private SnowLayer snowLayer;
    private HorizontalScrollView customRow, appRow;

    @Override
    protected void onCreate(Bundle state) {
        Smooth.force(this);
        super.onCreate(state);
        prefs = getSharedPreferences("l", MODE_PRIVATE);
        if (android.os.Build.VERSION.SDK_INT >= 33) getOnBackInvokedDispatcher().registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::askExit);
        Theme.tidy(prefs);
        scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list, new FrameLayout.LayoutParams(-1, -2));
        top = new LinearLayout(this);
        top.setOrientation(LinearLayout.VERTICAL);
        top.setPadding(0, 0, 0, Ui.dp(this, 8));
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.addView(top, new LinearLayout.LayoutParams(-1, -2));
        FrameLayout body = new FrameLayout(this);
        body.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        page.addView(body, new LinearLayout.LayoutParams(-1, 0, 1f));
        page.setOnApplyWindowInsetsListener((v, i) -> {
            v.setPadding(Ui.dp(this, 18), i.getSystemWindowInsetTop() + Ui.dp(this, 18), Ui.dp(this, 18), 0);
            page.setPadding(0, v.getPaddingTop(), 0, 0);
            top.setPadding(Ui.dp(this, 18), 0, Ui.dp(this, 18), Ui.dp(this, 8));
            list.setPadding(Ui.dp(this, 18), 0, Ui.dp(this, 18), 0);
            list.setClipToPadding(false);
            ((FrameLayout.LayoutParams) nav.getLayoutParams()).bottomMargin = i.getStableInsetBottom() + Ui.dp(this, 18);
            nav.requestLayout();
            return i;
        });
        page.setPadding(Ui.dp(this, 18), Ui.dp(this, 48), Ui.dp(this, 18), 0);
        scroll.setPadding(0, 0, 0, Ui.dp(this, 120));
        scroll.setClipToPadding(false);
        nav = new GlassNav(this);
        FrameLayout.LayoutParams low = new FrameLayout.LayoutParams(-1, Ui.dp(this, 76), Gravity.BOTTOM);
        low.bottomMargin = Ui.dp(this, 18);
        low.leftMargin = low.rightMargin = Ui.dp(this, 18);
        body.addView(nav, low);
        page.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
            android.graphics.Rect seen = new android.graphics.Rect();
            page.getWindowVisibleDisplayFrame(seen);
            boolean typing = page.getRootView().getHeight() - seen.bottom > page.getRootView().getHeight() * 0.15f;
            if (android.os.Build.VERSION.SDK_INT >= 30 && page.getRootWindowInsets() != null) typing |= page.getRootWindowInsets().isVisible(android.view.WindowInsets.Type.ime());
            int want = typing ? View.GONE : View.VISIBLE;
            if (nav.getTag() == null ? want != nav.getVisibility() : (int) nav.getTag() != want) {
                nav.setTag(want);
                nav.animate().cancel();
                if (want != View.VISIBLE) nav.setVisibility(View.GONE);
                else if (!prefs.getBoolean("anim", true)) nav.setVisibility(View.VISIBLE);
                else {
                    nav.setVisibility(View.VISIBLE);
                    nav.setAlpha(0f);
                    nav.setTranslationY(Ui.dp(this, 40));
                    nav.animate().alpha(1f).translationY(0f).setStartDelay(280).setDuration(420).setInterpolator(new android.view.animation.DecelerateInterpolator(2f)).start();
                }
            }
        });
        setContentView(page);
        videoAt = prefs.getInt("videoat", 0);
        introOn = state == null;
        if (introOn) WallThumb.live = false;
        if (introOn) Intro.play(this, this::reveal);
        getContentResolver().registerContentObserver(Settings.Secure.getUriFor(Settings.Secure.DEFAULT_INPUT_METHOD), false, keyboards);
        getWindow().getDecorView().getViewTreeObserver().addOnPreDrawListener(() -> {
            steer();
            return true;
        });
        snowLayer = new SnowLayer(this);
        ((android.view.ViewGroup) findViewById(android.R.id.content)).addView(snowLayer, 0, new FrameLayout.LayoutParams(-1, -1));
        try {
            getWindow().setStatusBarColor(Color.TRANSPARENT);
            getWindow().setNavigationBarColor(Color.TRANSPARENT);
        } catch (RuntimeException ignored) {
        }
        draw();
    }

    @Override
    protected void onResume() {
        Smooth.force(this);
        Updater.check(this, () -> runOnUiThread(() -> {
            draw();
            if (!introOn) Updater.offer(this, skin);
        }));
        super.onResume();
        if (list != null) draw();
        settle();
        if (skin != null && !introOn) Updater.offer(this, skin);
        if (skin != null && getIntent().getBooleanExtra("update", false)) {
            getIntent().removeExtra("update");
            Updater.popup(this, skin);
        }
    }

    @Override
    protected void onNewIntent(android.content.Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
    }

    private Bitmap backdrop;
    private long backdropStamp, movingStamp;
    private android.app.Dialog waiting;

    private Bitmap appWall() {
        File f = Walls.app(this);
        if (!f.exists()) return null;
        if (backdrop == null || backdropStamp != f.lastModified()) {
            backdropStamp = f.lastModified();
            backdrop = android.graphics.BitmapFactory.decodeFile(f.getPath());
        }
        return backdrop;
    }

    private void applySkin() {
        skin = new Skin(this, 3, false);
        Spin.tint(skin);
        getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0xFF000000));
        int flags = skin.dark ? 0 : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        scroll.setSystemUiVisibility(flags);
    }

    private void fill() {
        final int keep = scroll.getScrollY();
        final int keepTheme = themeRow == null ? 0 : themeRow.getScrollX();
        final int keepCustom = customRow == null || popped != null ? 0 : customRow.getScrollX();
        final int keepApp = appRow == null ? 0 : appRow.getScrollX();
        appRow = null;
        applySkin();
        snowLayer.set(prefs.getBoolean("appsnow", false), skin.dark);
        snowLayer.behind(clip);
        for (int i = list.getChildCount() - 1; i >= 0; i--) if (list.getChildAt(i) != clip) list.removeViewAt(i);
        header();
        home();

        if (Updater.needed(this)) {
            TextView update = Ui.chip(this, skin, "Update available", true);
            update.setOnClickListener(v -> Updater.popup(this, skin));
            list.addView(update, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        }

        LinearLayout tongue = section("Language");
        LinearLayout pair = null;
        for (int i = 0; i < L.CODES.length; i++) {
            final String code = L.CODES[i];
            if (i % 2 == 0) {
                pair = new LinearLayout(this);
                tongue.addView(pair, new LinearLayout.LayoutParams(-1, -2));
            }
            TextView choice = Ui.chip(this, skin, L.name(this, code), L.code(this).equals(code));
            choice.setOnClickListener(v -> {
                L.only(this, code);
                draw();
            });
            LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(0, Ui.dp(this, 46), 1f);
            half.setMargins(Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4));
            pair.addView(choice, half);
        }

        LinearLayout setup = section("Get started");
        View first = action("1.  Enable SCboard", false, () -> startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)));
        first.setTag("Step");
        setup.addView(first);
        setup.addView(action("2.  Choose SCboard as keyboard", true, () -> ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).showInputMethodPicker()));
        if (!chosen() || prefs.getBoolean("pending", false)) return;

        LinearLayout look = section("Look");
        look.addView(label("Theme"));
        themeRow = new HorizontalScrollView(this);
        HorizontalScrollView hs = themeRow;
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout dots = new LinearLayout(this);
        int cur = prefs.getInt("theme", 0);
        for (int i = 0; i < Theme.ALL.length; i++) {
            final int idx = i;
            ThemePreview chip = new ThemePreview(this, i, i == cur);
            chip.setContentDescription(Theme.ALL[i].name);
            Ui.press(chip);
            chip.setOnClickListener(v -> {
                if (idx == prefs.getInt("theme", 0)) return;
                prefs.edit().putInt("theme", idx).apply();
                follow = true;
                draw();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 46), Ui.dp(this, 38));
            lp.rightMargin = Ui.dp(this, 6);
            dots.addView(chip, lp);
            if (i == cur) themeView = chip;
        }
        hs.addView(dots);
        look.addView(hs);
        final TextView tall = label("Keyboard height");
        look.addView(tall);
        android.widget.SeekBar bar = new android.widget.SeekBar(this);
        bar.setMax(100);
        bar.setProgress(prefs.getInt("hscale", new int[]{25, 54, 57}[Math.max(0, Math.min(2, prefs.getInt("height", 1)))]));
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(skin.mark));
        bar.setThumbTintList(android.content.res.ColorStateList.valueOf(skin.mark));
        bar.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(android.widget.SeekBar v, int value, boolean user) {
                tall.setText(L.t(settingsactivity.this, "Keyboard height") + "  " + value + "%");
                if (user) prefs.edit().putInt("hscale", value).apply();
            }

            public void onStartTrackingTouch(android.widget.SeekBar v) {
            }

            public void onStopTrackingTouch(android.widget.SeekBar v) {
            }
        });
        tall.setText(L.t(this, "Keyboard height") + "  " + bar.getProgress() + "%");
        look.addView(bar, new LinearLayout.LayoutParams(-1, Ui.dp(this, 40)));
        look.addView(toggle("Keyboard snow", "snow", false));
        seek(look, "Snow speed", "snowspeed", 40);

        wallSection();

        fading = null;

        LinearLayout kb = section("Keyboard");
        kb.addView(toggle("Number row", "numrow", false));
        kb.addView(toggle("Menu bar", "menubar", true));
        kb.addView(toggle("Close arrow", "closearrow", true));
        kb.addView(choice("One handed mode", "hand", 0, new int[]{0, 1, 2}, new String[]{"Off", "Right", "Left"}));
        kb.addView(toggle("Auto capitalize", "autocap", false));
        kb.addView(toggle("Word suggestions", "predict", true));
        kb.addView(toggle("Double space for period", "dotspace", true));
        kb.addView(toggle("Key preview", "preview", true));
        kb.addView(toggle("Animation", "anim", true));
        seek(kb, "Animation speed", "animspeed", 85);
        kb.addView(toggle("Liquid glass", "glass", true));
        kb.addView(toggle("Show page behind keyboard on search", "behind", false));
        kb.addView(action("Check phone blur", false, this::checkBlur));
        LinearLayout sounds = new LinearLayout(this);
        sounds.setOrientation(LinearLayout.VERTICAL);
        sounds.addView(volume());
        sounds.addView(choice("Sound tone", "sndtone", 1, new int[]{0, 1, 2}, new String[]{"Low", "Normal", "High"}));
        sounds.setVisibility(prefs.getBoolean("sound", true) ? View.VISIBLE : View.GONE);
        LinearLayout sound = (LinearLayout) toggle("Key sound", "sound", true);
        ((Ui.Toggle) sound.getChildAt(1)).setListener(on -> {
            prefs.edit().putBoolean("sound", on).apply();
            android.transition.TransitionManager.beginDelayedTransition(list, new android.transition.AutoTransition().setDuration(220));
            sounds.setVisibility(on ? View.VISIBLE : View.GONE);
        });
        kb.addView(sound);
        kb.addView(sounds);
        kb.addView(toggle("Vibrate on keypress", "vibrate", true));

        LinearLayout sg = section("Suggestions & response");
        sg.addView(choice("Auto correct", "autofix", 1, new int[]{0, 1, 2}, new String[]{"Off", "Light", "Strong"}));
        sg.addView(choice("Vibration strength", "vibms", 14, new int[]{8, 14, 22}, new String[]{"Soft", "Medium", "Hard"}));
        sg.addView(cycle("Suggestion columns", "sugn", 4, new int[]{3, 4, 5}, ""));
        sg.addView(cycle("Suggestion text size", "sugsize", 115, new int[]{100, 115, 130}, "%"));
        sg.addView(cycle("Long press delay", "hold", 360, new int[]{250, 360, 500}, " ms"));
        moreApps();


        developer();

        LinearLayout app = section("App");
        app.addView(toggle("App snow", "appsnow", false));

        LinearLayout test = section("Try typing");
        EditText et = new EditText(this);
        et.setTypeface(Fonts.get(this));
        et.setHint(L.t(this, "Type here"));
        et.setHintTextColor(skin.sub);
        et.setTextColor(skin.text);
        et.setTextSize(18f);
        et.setMinHeight(Ui.dp(this, 56));
        et.setPadding(Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 10));
        et.setBackground(Ui.card(this, skin, 16));
        test.addView(et, new LinearLayout.LayoutParams(-1, -2));

        scroll.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
            public boolean onPreDraw() {
                scroll.getViewTreeObserver().removeOnPreDrawListener(this);
                scroll.scrollTo(0, keep);
                themeRow.scrollTo(keepTheme, 0);
                if (follow) {
                    follow = false;
                    themeRow.smoothScrollTo(themeView.getLeft() + themeView.getWidth() / 2 - themeRow.getWidth() / 2, 0);
                }
                customRow.scrollTo(keepCustom, 0);
                if (appRow != null) appRow.scrollTo(keepApp, 0);
                if (focus != null) {
                    final View target = focus;
                    focus = null;
                    scroll.post(() -> {
                        android.graphics.Rect area = new android.graphics.Rect();
                        target.getDrawingRect(area);
                        scroll.offsetDescendantRectToMyCoords(target, area);
                        scroll.smoothScrollTo(0, area.centerY() - scroll.getHeight() / 2);
                        target.setScaleX(0.9f);
                        target.setScaleY(0.9f);
                        target.animate().scaleX(1f).scaleY(1f).setDuration(380)
                            .setInterpolator(new android.view.animation.OvershootInterpolator(2f)).start();
                    });
                }
                enter();
                return true;
            }
        });
    }

    private boolean entered;
    private View focus;
    private String popped;

    private int wallTab = -1;
    private boolean appOpen;

    private void wallSection() {
        LinearLayout box = section("Wallpaper");
        boolean has = Walls.still(this).exists();
        String now = has ? prefs.getString("wallname", "") : null;
        if (has && now.isEmpty() && prefs.getString("wallpast", "").isEmpty()) prefs.edit().putString("wallpast", Walls.remember(this, false)).apply();

        if (wallTab < 0) wallTab = "".equals(now) ? 1 : 0;
        LinearLayout ready0 = new LinearLayout(this);
        ready0.setOrientation(LinearLayout.VERTICAL);
        LinearLayout own = new LinearLayout(this);
        own.setOrientation(LinearLayout.VERTICAL);
        box.addView(new Tabs(this, skin, L.t(this, "Default"), L.t(this, "Custom"), wallTab, at -> {
            wallTab = at;
            android.transition.TransitionManager.beginDelayedTransition(list, new android.transition.AutoTransition().setDuration(260));
            View show = at == 0 ? ready0 : own;
            (at == 0 ? own : ready0).setVisibility(View.GONE);
            show.setVisibility(View.VISIBLE);
            show.setTranslationX(Ui.dp(this, at == 0 ? -40 : 40));
            show.animate().translationX(0f).setDuration(260).start();
        }), new LinearLayout.LayoutParams(-1, Ui.dp(this, 46)));
        box.addView(ready0, new LinearLayout.LayoutParams(-1, -2));
        box.addView(own, new LinearLayout.LayoutParams(-1, -2));
        (wallTab == 0 ? own : ready0).setVisibility(View.GONE);

        View add = addTile(this::pickWall);
        customRow = past(own, add, false, "".equals(now) ? prefs.getString("wallpast", "") : null);

        String[] ready = Walls.bundled(this);
        LinearLayout row = null;
        for (int i = 0; i < ready.length; i++) {
            if (i % 3 == 0) {
                row = new LinearLayout(this);
                ready0.addView(row, new LinearLayout.LayoutParams(-1, -2));
            }
            final String name = ready[i];
            WallThumb tile = new WallThumb(this, skin, name, name.equalsIgnoreCase(now), name.equals(popped));
            if (name.equals(popped)) focus = tile;
            tile.setOnClickListener(v -> prepare(() -> getAssets().open(Walls.FOLDER + "/" + name), name, false));
            row.addView(tile, cell());
        }
        for (int i = ready.length % 3; i > 0 && i < 3; i++) row.addView(new View(this), cell());
        popped = null;

        if (has) {
            View remove = action("Remove wallpaper", false, () -> {
                Walls.clear(this);
                draw();
            });
            ((LinearLayout.LayoutParams) remove.getLayoutParams()).setMargins(Ui.dp(this, 4), Ui.dp(this, 10), Ui.dp(this, 4), 0);
            box.addView(remove);
        }
        box.addView(toggle("Wallpaper fade", Motion.FADE, true));
    }

    private View addTile(Runnable pick) {
        TextView add = Ui.text(this, skin, "Choose wallpaper", 13f, skin.text);
        add.setGravity(Gravity.CENTER);
        add.setText("+\n" + L.t(this, "Choose wallpaper"));
        android.graphics.drawable.GradientDrawable dashed = Ui.solid(this, skin.text & 0x00FFFFFF | 0x0A000000, 14);
        dashed.setStroke(Ui.dp(this, 1), skin.sub, Ui.dp(this, 6), Ui.dp(this, 4));
        add.setBackground(dashed);
        Ui.press(add);
        add.setOnClickListener(v -> pick.run());
        return add;
    }


    private HorizontalScrollView past(LinearLayout box, View first, boolean app, String current) {
        HorizontalScrollView side = new HorizontalScrollView(this);
        side.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        if (first != null) row.addView(first, tileSize());
        for (File entry : Walls.history(this, app)) {
            boolean selected = entry.getName().equals(current);
            boolean fresh = selected && ((app ? "app" : "own").equals(fading) || !app && "".equals(popped));
            WallThumb tile = new WallThumb(this, skin, entry, selected, fresh);
            if (fresh && "".equals(popped)) focus = tile;
            tile.setOnClickListener(v -> reuse(entry, app));
            tile.setOnLongClickListener(v -> {
                ask(tile, entry, app, selected);
                return true;
            });
            row.addView(tile, tileSize());
        }
        side.addView(row);
        box.addView(side, new LinearLayout.LayoutParams(-1, -2));
        return side;
    }

    private android.app.Dialog asking;

    private void ask(View tile, File entry, boolean app, boolean selected) {
        if (loadingWall || isFinishing() || (asking != null && asking.isShowing())) return;
        final LinearLayout card = Updater.shell(this, skin);
        TextView title = Ui.text(this, skin, "Delete?", 20f, skin.text);
        title.getPaint().setFakeBoldText(true);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, 0, 0, Ui.dp(this, 10));
        card.addView(title);
        final android.app.Dialog dialog = new android.app.Dialog(this) {
            private boolean closing;

            @Override
            public void cancel() {
                if (closing) return;
                closing = true;
                fade(this, card, null);
            }
        };
        TextView yes = Updater.choice(this, skin, "Delete", true);
        yes.setOnClickListener(v -> {
            yes.setEnabled(false);
            fade(dialog, card, () -> vanish(tile, entry, app, selected));
        });
        Updater.wide(this, card, yes);
        Updater.closer(this, skin, card, dialog::cancel);
        asking = dialog;
        Updater.show(dialog, this, card);
    }

    private void fade(android.app.Dialog dialog, View card, Runnable after) {
        card.animate().cancel();
        card.animate().alpha(0f).scaleX(0.9f).scaleY(0.9f).setDuration(160)
            .setInterpolator(new android.view.animation.AccelerateInterpolator()).withEndAction(() -> {
                if (isDestroyed()) return;
                dialog.dismiss();
                if (after != null) after.run();
            }).start();
    }

    private void vanish(View tile, File entry, boolean app, boolean selected) {
        tile.setEnabled(false);
        tile.animate().cancel();
        tile.animate().alpha(0f).scaleX(0.6f).scaleY(0.6f).setDuration(220)
            .setInterpolator(new android.view.animation.AccelerateInterpolator()).withEndAction(() -> {
                final LinearLayout.LayoutParams p = (LinearLayout.LayoutParams) tile.getLayoutParams();
                final int wide = tile.getWidth(), left = p.leftMargin, right = p.rightMargin;
                android.animation.ValueAnimator close = android.animation.ValueAnimator.ofFloat(1f, 0f);
                close.setDuration(240);
                close.setInterpolator(new android.view.animation.DecelerateInterpolator(1.5f));
                close.addUpdateListener(a -> {
                    float f = (float) a.getAnimatedValue();
                    p.width = Math.round(wide * f);
                    p.leftMargin = Math.round(left * f);
                    p.rightMargin = Math.round(right * f);
                    tile.setLayoutParams(p);
                });
                close.addListener(new android.animation.AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(android.animation.Animator a) {
                        erase(tile, entry, app, selected);
                    }
                });
                close.start();
            }).start();
    }

    private void erase(View tile, File entry, boolean app, boolean selected) {
        Walls.drop(entry);
        WallThumb.forget(entry);
        if (tile.getParent() != null) ((ViewGroup) tile.getParent()).removeView(tile);
        if (!selected) return;
        if (app) {
            Walls.clearApp(this);
            prefs.edit().remove("apppast").apply();
            backdrop = null;
        } else Walls.clear(this);
        if (!isDestroyed()) draw();
    }

    private LinearLayout.LayoutParams tileSize() {
        int wide = (getResources().getDisplayMetrics().widthPixels - Ui.dp(this, 64)) / 3 - Ui.dp(this, 8);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(wide, Ui.dp(this, 100));
        p.setMargins(Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4));
        return p;
    }

    private void reuse(File entry, boolean app) {
        if (loadingWall) return;
        busy(true);
        final Context context = getApplicationContext();
        new Thread(() -> {
            final boolean done = Walls.restore(context, app, entry) == Walls.OK;
            if (done) prefs.edit().putString(app ? "apppast" : "wallpast", entry.getName()).putString("wallname", app ? prefs.getString("wallname", "") : "").apply();
            runOnUiThread(() -> {
                busy(false);
                if (app) backdrop = null;
                if (done) fading = app ? "app" : "own";
                if (!done) Notice.show(this, skin, "File rejected", false);
                if (!isDestroyed()) draw();
            });
        }).start();
    }

    private LinearLayout.LayoutParams cell() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, Ui.dp(this, 100), 1f);
        p.setMargins(Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4));
        return p;
    }

    private void enter() {
        if (entered || introOn) return;
        entered = true;
        int order = 0;
        for (int i = 0; i < list.getChildCount(); i++) {
            View v = list.getChildAt(i);
            if (v.getVisibility() != View.VISIBLE) continue;
            v.setAlpha(0f);
            v.animate().alpha(1f).setStartDelay(Math.min(order++, 8) * 40L).setDuration(280)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(2f)).start();
        }
    }

    private int tab;
    private View clip;
    private final int[] kept = new int[3];

    private boolean chosen() {
        String current = Settings.Secure.getString(getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
        return current != null && current.startsWith(getPackageName() + "/");
    }

    @Override
    public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        steer();
        if (!focused || list == null || skin == null) return;
        if (prefs.getBoolean("anim", true) && !prefs.getBoolean("pending", false)) android.transition.TransitionManager.beginDelayedTransition(list, new android.transition.AutoTransition().setDuration(300));
        arrange();
    }
    private GlassNav nav;

    private void draw() {
        fill();
        arrange();
    }

    private boolean enterShown, setupShown;

    private void arrange() {
        boolean chosen = chosen();
        if (!chosen) {
            prefs.edit().putBoolean("pending", true).apply();
            enterShown = false;
        }
        boolean pending = prefs.getBoolean("pending", false);
        boolean fresh = pending;
        top.setVisibility(fresh ? View.GONE : View.VISIBLE);
        View setup = null;
        for (int i = 0; i < list.getChildCount(); i++) {
            View v = list.getChildAt(i);
            Object tag = v.getTag();
            String name = tag == null ? "Home" : tag.toString();
            if (name.equals("Get started")) {
                setup = v;
                continue;
            }
            if (fresh) tab = 0;
            int at = name.equals("Home") || name.equals("Look") || name.equals("Developer") ? 0
                : java.util.Arrays.asList("Language", "More apps", "Contact", "App", "Try typing").contains(name) ? 2 : 1;
            v.setVisibility((!fresh || v == hello) && at == tab ? View.VISIBLE : View.GONE);
        }
        if (setup != null) {
            if (hello.getParent() == list && list.indexOfChild(setup) != list.indexOfChild(hello) + 1) {
                list.removeView(setup);
                list.addView(setup, list.indexOfChild(hello) + 1);
            }
            setup.setVisibility(pending && (fresh || tab == 0) ? View.VISIBLE : View.GONE);
            boolean shown = setup.getVisibility() == View.VISIBLE;
            if (shown && !setupShown) {
                Fade.enter(setup, 0);
            }
            setupShown = shown;
            enter(setup, pending && chosen);
        }
        nav.pick = this::open;
        nav.setAlpha(fresh ? 0f : 1f);
        nav.setEnabled(!fresh);
        nav.show(skin, tab, prefs.getBoolean("anim", true));
    }

    private void enter(View setup, boolean show) {
        View old = setup.findViewWithTag("Join");
        if (!show) {
            if (old != null) ((android.view.ViewGroup) old.getParent()).removeView(old);
            return;
        }
        if (old != null) return;
        View step = setup.findViewWithTag("Step");
        if (step == null) return;
        Skin picked = new Skin(this, prefs.getInt("theme", 0), false);
        TextView join = Ui.chip(this, skin, "Enter", true);
        android.graphics.drawable.GradientDrawable back = new android.graphics.drawable.GradientDrawable();
        back.setColor(picked.accent);
        back.setCornerRadius(Ui.dp(this, 18));
        join.setBackground(back);
        join.setTextColor(picked.onAccent);
        join.setTag("Join");
        join.setOnClickListener(v -> join(setup));
        LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(-1, Ui.dp(this, 54));
        at.topMargin = Ui.dp(this, 8);
        ((LinearLayout) step.getParent()).addView(join, at);
        if (!enterShown) {
            join.setAlpha(0f);
            join.animate().alpha(1f).setDuration(600).start();
        }
        enterShown = true;
    }

    private void open(int to) {
        if (to == tab || prefs.getBoolean("pending", false)) return;
        kept[tab] = scroll.getScrollY();
        Runnable change = () -> {
            tab = to;
            arrange();
            scroll.post(() -> scroll.scrollTo(0, kept[to]));
        };
        if (prefs.getBoolean("anim", true)) Fade.cross(scroll, change);
        else change.run();
    }

    private void join(View setup) {
        if (!chosen()) {
            arrange();
            return;
        }
        Runnable change = () -> {
            enterShown = false;
            prefs.edit().putBoolean("joined", true).putBoolean("pending", false).apply();
            tab = 0;
            entered = false;
            draw();
            scroll.scrollTo(0, 0);
        };
        if (!prefs.getBoolean("anim", true)) {
            change.run();
            settle();
            return;
        }
        if (joining) return;
        joining = true;
        View page = (View) top.getParent();
        Fade.leave(page, () -> page.post(() -> {
            if (android.os.Build.VERSION.SDK_INT >= 31) page.setRenderEffect(null);
            joining = false;
            change.run();
            Fade.after(page, this::settle);
        }));
    }

    private boolean joining;

    private boolean introOn, live;

    void settle() {
        getWindow().getDecorView().post(() -> {
            if (live || introOn || joining || isFinishing() || !Updater.greeted(this) || prefs.getBoolean("pending", false)) return;
            live = true;
            WallThumb.live = true;
        });
    }
    private android.media.MediaPlayer banner;

    private final android.database.ContentObserver keyboards = new android.database.ContentObserver(new android.os.Handler(android.os.Looper.getMainLooper())) {
        @Override
        public void onChange(boolean self) {
            if (list != null && skin != null) arrange();
        }
    };

    private void steer() {
        if (banner == null) return;
        boolean run = !introOn && tab == 0 && clip != null && clip.isShown() && hasWindowFocus()
            && !prefs.getBoolean("pending", false) && !Updater.covering(this);
        try {
            if (run && !banner.isPlaying()) banner.start();
            else if (!run && banner.isPlaying()) {
                banner.pause();
                keep(banner);
            }
        } catch (IllegalStateException ignored) {
        }
    }

    private void keep(android.media.MediaPlayer from) {
        videoAt = from.getCurrentPosition();
        prefs.edit().putInt("videoat", videoAt).apply();
    }

    private void reveal() {
        introOn = false;
        if (list != null) list.invalidate();
        if (skin != null && !isFinishing()) Updater.offer(this, skin);
        if (!Updater.covering(this)) arrive();
    }

    void arrive() {
        if (hello == null) return;
        settle();
        if (!prefs.getBoolean("pending", false)) {
            entered = false;
            enter();
            return;
        }
        Fade.enter(hello, 0);
        View setup = list.findViewWithTag("Get started");
        if (setup != null) Fade.enter(setup, 120);
    }

    private void seek(LinearLayout into, String title, final String key, int def) {
        final TextView name = label(title);
        final String base = name.getText().toString();
        name.setText(base + "  " + prefs.getInt(key, def) + "%");
        into.addView(name);
        android.widget.SeekBar bar = new android.widget.SeekBar(this);
        bar.setMax(100);
        bar.setProgress(prefs.getInt(key, def));
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(skin.mark));
        bar.setThumbTintList(android.content.res.ColorStateList.valueOf(skin.mark));
        bar.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(android.widget.SeekBar v, int value, boolean user) {
                name.setText(base + "  " + value + "%");
                if (user) prefs.edit().putInt(key, value).apply();
            }

            public void onStartTrackingTouch(android.widget.SeekBar v) {
            }

            public void onStopTrackingTouch(android.widget.SeekBar v) {
            }
        });
        into.addView(bar, new LinearLayout.LayoutParams(-1, Ui.dp(this, 40)));
    }
    private LinearLayout plate() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12));
        box.setBackground(new LensCard(this, 34));
        return box;
    }
    private int videoAt;
    private TextView hello;

    private View video() {
        android.widget.FrameLayout frame = new android.widget.FrameLayout(this) {
            @Override
            protected void onMeasure(int across, int down) {
                int tall = Math.round(View.MeasureSpec.getSize(across) * 560f / 1280f);
                super.onMeasure(across, View.MeasureSpec.makeMeasureSpec(tall, View.MeasureSpec.EXACTLY));
            }
        };
        android.view.TextureView screen = new android.view.TextureView(this);
        Spin wheel = new Spin(this, skin);
        screen.setSurfaceTextureListener(new android.view.TextureView.SurfaceTextureListener() {
            private android.media.MediaPlayer player;

            public void onSurfaceTextureAvailable(android.graphics.SurfaceTexture t, int w, int h) {
                    try (android.content.res.AssetFileDescriptor file = getAssets().openFd("banner.mp4")) {
                        player = new android.media.MediaPlayer();
                        player.setDataSource(file.getFileDescriptor(), file.getStartOffset(), file.getLength());
                        player.setSurface(new android.view.Surface(t));
                        player.setVolume(0f, 0f);
                        player.setLooping(true);
                        player.setOnErrorListener((source, what, extra) -> {
                            wheel.setVisibility(View.GONE);
                            return true;
                        });
                        player.setOnPreparedListener(ready -> {
                            ready.seekTo(videoAt, android.media.MediaPlayer.SEEK_CLOSEST);
                            banner = ready;
                            steer();
                        });
                        player.prepareAsync();
                    } catch (java.io.IOException ignored) {
                        wheel.setVisibility(View.GONE);
                    }
            }

            public void onSurfaceTextureSizeChanged(android.graphics.SurfaceTexture t, int w, int h) {
            }

            public boolean onSurfaceTextureDestroyed(android.graphics.SurfaceTexture t) {
                wheel.setVisibility(View.VISIBLE);
                if (player != null) {
                    if (banner == player) {
                        keep(player);
                        banner = null;
                    }
                    player.release();
                }
                player = null;
                return true;
            }

            public void onSurfaceTextureUpdated(android.graphics.SurfaceTexture t) {
                wheel.setVisibility(View.GONE);
            }
        });
        screen.setOpaque(false);
        android.graphics.Paint blend = new android.graphics.Paint();
        blend.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SCREEN));
        screen.setLayerPaint(blend);
        frame.addView(screen, new android.widget.FrameLayout.LayoutParams(-1, -1));
        frame.addView(wheel, new android.widget.FrameLayout.LayoutParams(-1, -1));
        final float round = Ui.dp(this, 30);
        frame.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override
            public void getOutline(View v, android.graphics.Outline outline) {
                outline.setRoundRect(0, 0, v.getWidth(), v.getHeight(), round);
            }
        });
        frame.setClipToOutline(true);
        return frame;
    }

    private void home() {
        if (hello == null) {
            hello = Ui.text(this, skin, "", 28f, skin.text);
            hello.setTag("Home");
            hello.getPaint().setFakeBoldText(true);
            hello.setPadding(Ui.dp(this, 10), Ui.dp(this, 6), 0, 0);
            hello.setIncludeFontPadding(false);
        }
        if (clip == null && chosen() && !prefs.getBoolean("pending", false)) {
            clip = video();
            snowLayer.behind(clip);
            LinearLayout.LayoutParams wide = new LinearLayout.LayoutParams(-1, -2);
            wide.topMargin = wide.bottomMargin = Ui.dp(this, 10);
            list.addView(clip, wide);
        }
        if (hello.getParent() == null) list.addView(hello, list.indexOfChild(clip) + 1, new LinearLayout.LayoutParams(-1, -2));
        int hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        hello.setText(L.t(this, hour >= 4 && hour < 11 ? "Good morning" : hour >= 11 && hour < 18 ? "Good afternoon" : "Good evening"));
    }

    private void header() {
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.TOP);
        LinearLayout names = new LinearLayout(this);
        names.setOrientation(LinearLayout.VERTICAL);
        TextView title = Ui.text(this, skin, "SCboard", 30f, skin.text);
        android.graphics.drawable.Drawable logo = getApplicationInfo().loadIcon(getPackageManager());
        logo.setBounds(0, 0, Ui.dp(this, 38), Ui.dp(this, 38));
        title.setCompoundDrawables(logo, null, null, null);
        title.setCompoundDrawablePadding(Ui.dp(this, 10));
        title.setGravity(android.view.Gravity.CENTER_VERTICAL);
        title.setIncludeFontPadding(false);
        title.setMinHeight(Ui.dp(this, 46));
        title.getPaint().setFakeBoldText(true);
        names.addView(title);
        try {
            TextView version = Ui.text(this, skin, "v" + getPackageManager().getPackageInfo(getPackageName(), 0).versionName, 12f, skin.sub);
            version.setPadding(Ui.dp(this, 48), 0, 0, 0);
            names.addView(version);
        } catch (android.content.pm.PackageManager.NameNotFoundException ignored) {
        }
        head.addView(names, new LinearLayout.LayoutParams(0, -2, 1f));
        FrameLayout button = new FrameLayout(this);
        button.setContentDescription(L.t(this, "Check for updates"));
        android.widget.ImageView icon = new android.widget.ImageView(this);
        icon.setImageResource(R.drawable.updateicon);
        icon.setColorFilter(skin.text);
        button.addView(icon, new FrameLayout.LayoutParams(Ui.dp(this, 28), Ui.dp(this, 28), Gravity.CENTER));
        if (Updater.needed(this)) {
            View dot = new View(this);
            dot.setBackground(Ui.solid(this, 0xFFFF4D5E, 5));
            FrameLayout.LayoutParams at = new FrameLayout.LayoutParams(Ui.dp(this, 10), Ui.dp(this, 10), Gravity.TOP | Gravity.END);
            at.setMargins(0, Ui.dp(this, 6), Ui.dp(this, 6), 0);
            button.addView(dot, at);
        }
        Ui.press(button);
        Updater.from(button);
        button.setOnClickListener(v -> Updater.panel(this, skin));
        head.addView(button, new LinearLayout.LayoutParams(Ui.dp(this, 46), Ui.dp(this, 46)));
        TextView help = Ui.text(this, skin, "?", 18f, skin.text);
        help.setGravity(Gravity.CENTER);
        help.setContentDescription(L.t(this, "Help"));
        android.graphics.drawable.GradientDrawable ring = Ui.solid(this, 0x14FFFFFF, 15);
        ring.setStroke(Ui.dp(this, 2), skin.text);
        help.setBackground(ring);
        Ui.press(help);
        help.setOnClickListener(v -> HelpPage.show(this, skin, () -> mail("Contact")));
        LinearLayout.LayoutParams side = new LinearLayout.LayoutParams(Ui.dp(this, 30), Ui.dp(this, 30));
        side.leftMargin = Ui.dp(this, 4);
        side.topMargin = Ui.dp(this, 8);
        head.addView(help, side);
        top.removeAllViews();
        top.addView(head, new LinearLayout.LayoutParams(-1, -2));
    }

    private static final String WHATSAPP = "https://whatsapp.com/channel/0029VbEWA9tH5JM6lJBcQn0d";
    private static final String TIKTOK = "https://www.tiktok.com/@cappy2_";
    private static final String TELEGRAM = "https://t.me/scesty";

    private void developer() {
        LinearLayout box = section("Developer");
        TextView name = Ui.text(this, skin, "Lxcc", 22f, skin.text);
        name.getPaint().setFakeBoldText(true);
        name.setPadding(Ui.dp(this, 4), 0, 0, Ui.dp(this, 8));
        box.addView(name);
        LinearLayout links = new LinearLayout(this);
        social(links, "WhatsApp", WHATSAPP);
        social(links, "TikTok", TIKTOK);
        social(links, "Telegram", TELEGRAM);
        box.addView(links, new LinearLayout.LayoutParams(-1, -2));
    }

    private void social(LinearLayout box, String label, String url) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER);
        row.setPadding(0, Ui.dp(this, 18), 0, Ui.dp(this, 18));
        row.setBackground(Ui.card(this, skin, 30));
        row.addView(Ui.text(this, skin, label, 15f, skin.text), new LinearLayout.LayoutParams(-2, -2));
        Ui.press(row);
        row.setOnClickListener(v -> {
            if (url.isEmpty()) {
                Notice.show(this, skin, "Link not set yet", false);
                return;
            }
            try {
                startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse(url)));
            } catch (android.content.ActivityNotFoundException ignored) {
            }
        });
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.bottomMargin = Ui.dp(this, 6);
        LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(0, -2, 1f);
        cell.setMargins(Ui.dp(this, 4), 0, Ui.dp(this, 4), 0);
        box.addView(row, cell);
    }

    private static final String EMAIL = "ror43376@gmail.com";

    private void moreApps() {
        LinearLayout box = section("More apps");
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14));
        row.setBackground(Ui.card(this, skin, 18));
        android.widget.ImageView icon = new android.widget.ImageView(this);
        icon.setImageResource(R.drawable.moreapps);
        icon.setColorFilter(skin.text);
        row.addView(icon, new LinearLayout.LayoutParams(Ui.dp(this, 24), Ui.dp(this, 24)));
        TextView name = Ui.text(this, skin, "scesty.me", 15f, skin.text);
        name.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 8), 0);
        row.addView(name, new LinearLayout.LayoutParams(0, -2, 1f));
        row.addView(Ui.text(this, skin, "\u203a", 24f, skin.mark));
        Ui.press(row);
        row.setOnClickListener(v -> {
            try {
                startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://scesty.me")));
            } catch (android.content.ActivityNotFoundException ignored) {
            }
        });
        box.addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    private void contact() {
        LinearLayout box = section("Contact");
        box.addView(mailRow("Report a bug", "Something broken or acting weird", "Bug"));
        box.addView(mailRow("Request a feature", "Share the idea you want next", "Request"));
        box.addView(mailRow("Other message", "Questions and feedback", "Message"));
        TextView address = Ui.text(this, skin, EMAIL, 13f, skin.sub);
        address.setGravity(Gravity.CENTER);
        address.setPadding(0, Ui.dp(this, 6), 0, 0);
        address.setTextIsSelectable(true);
        box.addView(address, new LinearLayout.LayoutParams(-1, -2));
    }

    private View mailRow(String title, String detail, String tag) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));
        row.setBackground(Ui.card(this, skin, 18));
        LinearLayout words = new LinearLayout(this);
        words.setOrientation(LinearLayout.VERTICAL);
        words.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 8), 0);
        words.addView(Ui.text(this, skin, title, 15f, skin.text));
        words.addView(Ui.text(this, skin, detail, 13f, skin.sub));
        row.addView(words, new LinearLayout.LayoutParams(0, -2, 1f));
        row.addView(Ui.text(this, skin, "›", 24f, skin.mark));
        Ui.press(row);
        row.setOnClickListener(v -> mail(tag));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = Ui.dp(this, 8);
        row.setLayoutParams(lp);
        return row;
    }

    private void mail(String tag) {
        String version = "";
        try {
            version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (android.content.pm.PackageManager.NameNotFoundException ignored) {
        }
        android.util.DisplayMetrics m = getResources().getDisplayMetrics();
        String subject = "[SCboard] " + tag;
        String info = L.t(this, "Hi developer,") + "\n\n\n\n" + L.t(this, "Device info") + ":"
            + "\nApp        : SCboard v" + version
            + "\nBrand      : " + android.os.Build.MANUFACTURER
            + "\nModel      : " + android.os.Build.MODEL
            + "\nAndroid    : " + android.os.Build.VERSION.RELEASE + " (SDK " + android.os.Build.VERSION.SDK_INT + ")"
            + "\nScreen     : " + m.widthPixels + " x " + m.heightPixels + " (" + m.densityDpi + " dpi)"
            + "\nLanguage   : " + java.util.Locale.getDefault().toLanguageTag();
        Intent send = new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + EMAIL + "?subject=" + Uri.encode(subject) + "&body=" + Uri.encode(info)));
        send.putExtra(Intent.EXTRA_EMAIL, new String[]{EMAIL});
        send.putExtra(Intent.EXTRA_SUBJECT, subject);
        send.putExtra(Intent.EXTRA_TEXT, info);
        try {
            startActivity(send);
        } catch (android.content.ActivityNotFoundException e) {
            ((android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(android.content.ClipData.newPlainText("email", EMAIL));
            Notice.show(this, skin, "No email app found. Address copied.", true);
        }
    }

    private LinearLayout section(String name) {
        LinearLayout card = plate();
        card.setGravity(Gravity.NO_GRAVITY);
        card.setTag(name);
        TextView t = Ui.text(this, skin, name, 16f, skin.text);
        t.getPaint().setFakeBoldText(true);
        t.setPadding(Ui.dp(this, 8), Ui.dp(this, 4), 0, Ui.dp(this, 10));
        card.addView(t, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        card.addView(box, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(-1, -2);
        at.setMargins(0, Ui.dp(this, 12), 0, 0);
        list.addView(card, at);
        return box;
    }

    private TextView label(String s) {
        TextView t = Ui.text(this, skin, s, 14f, skin.sub);
        t.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 8));
        return t;
    }

    private View action(String text, boolean primary, final Runnable run) {
        TextView t = Ui.chip(this, skin, text, primary);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setTextSize(16f);
        t.setOnClickListener(v -> run.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 50));
        lp.bottomMargin = Ui.dp(this, 8);
        t.setLayoutParams(lp);
        return t;
    }

    private View cycle(String text, String key, int def, int[] vals, String unit) {
        return picker(text, key, def, vals, v -> v + unit);
    }

    private View choice(String text, String key, int def, int[] vals, String[] names) {
        return picker(text, key, def, vals, v -> {
            for (int i = 0; i < vals.length; i++) if (vals[i] == v) return L.t(this, names[i]);
            return "";
        });
    }

    private View picker(String text, String key, int def, int[] vals, java.util.function.IntFunction<String> show) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(this, 2), Ui.dp(this, 6), Ui.dp(this, 2), Ui.dp(this, 6));
        row.setMinimumHeight(Ui.dp(this, 52));
        row.addView(Ui.text(this, skin, text, 15f, skin.text), new LinearLayout.LayoutParams(0, -2, 1f));
        TextView value = Ui.text(this, skin, "", 13f, skin.text);
        value.setText(show.apply(prefs.getInt(key, def)));
        value.setPadding(Ui.dp(this, 12), Ui.dp(this, 7), Ui.dp(this, 12), Ui.dp(this, 7));
        value.setBackground(Ui.card(this, skin, 14));
        row.addView(value);
        Ui.press(row);
        row.setOnClickListener(v -> {
            int cur = prefs.getInt(key, def), next = vals[0];
            for (int i = 0; i < vals.length; i++) if (vals[i] == cur) next = vals[(i + 1) % vals.length];
            prefs.edit().putInt(key, next).apply();
            value.setText(show.apply(next));
            if (key.equals("sndtone")) preview();
            value.setAlpha(0f);
            value.setTranslationY(Ui.dp(this, 6));
            value.animate().alpha(1f).translationY(0f).setDuration(200).start();
        });
        return row;
    }

    private android.media.SoundPool sample;
    private int sampleId;
    private boolean sampleReady;

    private void preview() {
        if (sample == null) {
            sample = new android.media.SoundPool.Builder().setMaxStreams(2)
                .setAudioAttributes(new android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build();
            sample.setOnLoadCompleteListener((pool, id, status) -> {
                sampleReady = status == 0;
                preview();
            });
            sampleId = sample.load(this, R.raw.keyclick, 1);
            return;
        }
        if (!sampleReady) return;
        float loud = prefs.getInt("sndvol", 100) / 100f;
        float rate = new float[]{0.8f, 1f, 1.25f}[Math.max(0, Math.min(2, prefs.getInt("sndtone", 1)))];
        sample.play(sampleId, loud, loud, 1, 0, rate);
    }

    private View volume() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(this, 2), Ui.dp(this, 8), Ui.dp(this, 2), Ui.dp(this, 4));
        int now = prefs.getInt("sndvol", 100);
        TextView name = Ui.text(this, skin, "", 15f, skin.text);
        name.setText(L.t(this, "Sound volume") + "  " + now + "%");
        box.addView(name);
        android.widget.SeekBar bar = new android.widget.SeekBar(this);
        bar.setMax(100);
        bar.setProgress(now);
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(skin.mark));
        bar.setThumbTintList(android.content.res.ColorStateList.valueOf(skin.mark));
        bar.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(android.widget.SeekBar b, int value, boolean fromUser) {
                if (!fromUser) return;
                prefs.edit().putInt("sndvol", value).apply();
                name.setText(L.t(settingsactivity.this, "Sound volume") + "  " + value + "%");
            }

            public void onStartTrackingTouch(android.widget.SeekBar b) {
            }

            public void onStopTrackingTouch(android.widget.SeekBar b) {
                preview();
            }
        });
        box.addView(bar, new LinearLayout.LayoutParams(-1, Ui.dp(this, 36)));
        return box;
    }

    private void checkBlur() {
        boolean old = android.os.Build.VERSION.SDK_INT < 31;
        boolean on = !old && getWindowManager().isCrossWindowBlurEnabled();
        android.app.AlertDialog.Builder d = new android.app.AlertDialog.Builder(this).setTitle(L.t(this, "Phone blur"))
            .setMessage(L.t(this, old ? "Blur needs Android 12 or newer."
                : on ? "Blur is on."
                : "Blur is off. Turn off battery saver or enable window blur in Developer options."))
            .setPositiveButton("OK", null);
        if (!old && !on) {
            d.setNeutralButton(L.t(this, "Battery saver"), (x, w) -> open(android.provider.Settings.ACTION_BATTERY_SAVER_SETTINGS));
            d.setNegativeButton(L.t(this, "Developer options"), (x, w) -> open(android.provider.Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
        }
        d.show();
    }

    private void open(String screen) {
        try {
            startActivity(new android.content.Intent(screen));
        } catch (android.content.ActivityNotFoundException e) {
            Notice.show(this, skin, "Not available on this phone", false);
        }
    }

    private View toggle(String text, final String key, boolean def) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(this, 2), Ui.dp(this, 6), Ui.dp(this, 2), Ui.dp(this, 6));
        row.setMinimumHeight(Ui.dp(this, 52));
        TextView t = Ui.text(this, skin, text, 15f, skin.text);
        row.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        Ui.Toggle sw = new Ui.Toggle(this, skin, prefs.getBoolean(key, def));
        sw.setListener(on -> {
            prefs.edit().putBoolean(key, on).apply();
            if (key.equals("appsnow")) snowLayer.set(on, skin.dark);
        });
        row.addView(sw);
        Ui.press(row);
        row.setOnClickListener(v -> sw.performClick());
        return row;
    }

    private boolean loadingWall;
    private String fading;

    private boolean full(boolean app) {
        if (Walls.history(this, app).length < Walls.MAX) return false;
        Notice.show(this, skin, "Maximum 15 custom wallpapers", false);
        return true;
    }

    private Intent picker() {
        if (android.os.Build.VERSION.SDK_INT >= 33) return new Intent(android.provider.MediaStore.ACTION_PICK_IMAGES);
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        return pick.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"image/*", "video/*"});
    }

    @Override
    public void onBackPressed() {
        if (!Updater.back()) askExit();
    }

    private android.app.Dialog leaving;

    private void askExit() {
        if (isFinishing() || leaving != null && leaving.isShowing()) return;
        android.app.Dialog dialog = new android.app.Dialog(this);
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(Ui.dp(this, 18), Ui.dp(this, 22), Ui.dp(this, 18), Ui.dp(this, 18));
        android.graphics.drawable.GradientDrawable panel = Ui.solid(this, 0xFF000000, 24);
        panel.setStroke(Ui.dp(this, 1), 0xFF2A2A2E);
        card.setBackground(panel);
        TextView title = Ui.text(this, skin, "Exit SCboard?", 20f, 0xFFFFFFFF);
        title.getPaint().setFakeBoldText(true);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, 0, 0, Ui.dp(this, 20));
        card.addView(title, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout row = new LinearLayout(this);
        row.addView(answer("No", false, dialog::dismiss), new LinearLayout.LayoutParams(0, Ui.dp(this, 50), 1f));
        LinearLayout.LayoutParams right = new LinearLayout.LayoutParams(0, Ui.dp(this, 50), 1f);
        right.leftMargin = Ui.dp(this, 12);
        row.addView(answer("Yes", true, () -> {
            dialog.dismiss();
            finish();
        }), right);
        card.addView(row, new LinearLayout.LayoutParams(-1, -2));
        dialog.setContentView(card);
        android.view.Window window = dialog.getWindow();
        window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        window.setDimAmount(0.7f);
        leaving = dialog;
        dialog.show();
        if (prefs.getBoolean("anim", true)) Fade.enter(card, 0);
        window.setLayout(Math.min(getResources().getDisplayMetrics().widthPixels - Ui.dp(this, 72), Ui.dp(this, 360)), -2);
    }

    private TextView answer(String text, boolean white, Runnable action) {
        TextView button = Ui.text(this, skin, text, 15f, white ? 0xFF000000 : 0xFFFFFFFF);
        button.getPaint().setFakeBoldText(true);
        button.setGravity(Gravity.CENTER);
        android.graphics.drawable.GradientDrawable back = Ui.solid(this, white ? 0xFFFFFFFF : 0xFF000000, 14);
        if (!white) back.setStroke(Ui.dp(this, 1), 0xFF3A3A40);
        button.setBackground(back);
        Ui.press(button);
        button.setOnClickListener(v -> action.run());
        return button;
    }

    private void pickWall() {
        if (full(false)) return;
        startActivityForResult(picker(), 1);
    }

    private void pickApp() {
        if (full(true)) return;
        startActivityForResult(picker(), 2);
    }

    private void refresh(View view) {
        if (view instanceof WallThumb) view.invalidate();
        if (!(view instanceof ViewGroup)) return;
        ViewGroup group = (ViewGroup) view;
        for (int i = 0; i < group.getChildCount(); i++) refresh(group.getChildAt(i));
    }

    private void busy(boolean on) {
        loadingWall = on;
        WallThumb.hold = on;
        refresh(list);
        if (!on) {
            if (waiting != null && waiting.isShowing() && !isDestroyed()) waiting.dismiss();
            waiting = null;
            return;
        }
        waiting = new android.app.Dialog(this);
        waiting.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        waiting.setCancelable(false);
        Spin wheel = new Spin(this, skin);
        waiting.setContentView(wheel, new ViewGroup.LayoutParams(Ui.dp(this, 72), Ui.dp(this, 72)));
        android.view.Window w = waiting.getWindow();
        w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        w.setDimAmount(0.6f);
        waiting.show();
        w.setLayout(Ui.dp(this, 72), Ui.dp(this, 72));
    }

    @Override
    protected void onStop() {
        if (banner != null) keep(banner);
        if (glass != null) glass.stop();
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        if (leaving != null && leaving.isShowing()) leaving.dismiss();
        leaving = null;
        getContentResolver().unregisterContentObserver(keyboards);
        if (waiting != null && waiting.isShowing()) waiting.dismiss();
        waiting = null;
        if (asking != null && asking.isShowing()) asking.dismiss();
        asking = null;
        if (sample != null) sample.release();
        sample = null;
        WallThumb.hold = false;
        super.onDestroy();
    }

    private void prepare(java.util.concurrent.Callable<InputStream> source, String name, boolean app) {
        if (loadingWall) return;
        busy(true);
        final Context context = getApplicationContext();
        new Thread(() -> {
            int result;
            try (InputStream in = source.call()) {
                result = Walls.load(context, in);
            } catch (Exception e) {
                result = Walls.BAD;
            }
            final int state = result;
            final File file = Walls.picked(context);
            final int ms = state == Walls.OK ? Walls.length(file) : 0;
            runOnUiThread(() -> {
                busy(false);
                if (isDestroyed() || isFinishing()) {
                    file.delete();
                } else if (state != Walls.OK) {
                    Notice.show(this, skin, state == Walls.BIG ? "File is too large" : "File rejected", false);
                } else if (ms > 0 || file.length() < 60 * 1024 * 1024) {
                    android.util.DisplayMetrics screen = getResources().getDisplayMetrics();
                    float aspect = app ? screen.widthPixels / (float) screen.heightPixels : 0f;
                    TrimDialog.show(this, skin, file, ms, name == null, aspect, (start, span, crop) -> useWall(name, app, start, span, crop), file::delete);
                } else {
                    useWall(name, app, 0, 10000, null);
                }
            });
        }).start();
    }

    private void useWall(String name, boolean app, int start, int span, android.graphics.RectF crop) {
        if (loadingWall) return;
        busy(true);
        final Context context = getApplicationContext();
        new Thread(() -> {
            final File file = Walls.picked(context);
            int result;
            try (InputStream in = new java.io.FileInputStream(file)) {
                result = Walls.apply(context, in, name != null, start, span, crop, app);
            } catch (Exception e) {
                result = Walls.BAD;
            }
            file.delete();
            final String note = result == Walls.OK ? "Wallpaper set" : result == Walls.BIG ? "File is too large" : "File rejected";
            final boolean done = result == Walls.OK;
            if (done && !app) prefs.edit().putString("wallname", name == null ? "" : name).apply();
            if (done && app) prefs.edit().putString("apppast", Walls.remember(context, true)).apply();
            if (done && !app && name == null) prefs.edit().putString("wallpast", Walls.remember(context, false)).apply();
            runOnUiThread(() -> {
                busy(false);
                if (done && !app) popped = name == null ? "" : name;
                if (done && !app) wallTab = name == null ? 1 : 0;
                if (done && app) backdrop = null;
                if (done && app) fading = "app";
                Notice.show(this, skin, note, false);
                if (done && !isDestroyed()) draw();
            });
        }).start();
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (!"content".equals(uri.getScheme())) return;
        prepare(() -> getContentResolver().openInputStream(uri), null, request == 2);
    }
}
