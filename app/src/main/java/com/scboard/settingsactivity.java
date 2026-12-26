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
        super.onCreate(state);
        prefs = getSharedPreferences("l", MODE_PRIVATE);
        if (state == null && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 3);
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
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        page.setOnApplyWindowInsetsListener((v, i) -> {
            v.setPadding(Ui.dp(this, 18), i.getSystemWindowInsetTop() + Ui.dp(this, 18), Ui.dp(this, 18), 0);
            scroll.setPadding(0, 0, 0, Ui.dp(this, 24) + i.getSystemWindowInsetBottom());
            return i;
        });
        page.setPadding(Ui.dp(this, 18), Ui.dp(this, 48), Ui.dp(this, 18), 0);
        scroll.setPadding(0, 0, 0, Ui.dp(this, 24));
        scroll.setClipToPadding(false);
        setContentView(page);
        snowLayer = new SnowLayer(this);
        addContentView(snowLayer, new FrameLayout.LayoutParams(-1, -1));
        try {
            getWindow().setStatusBarColor(Color.TRANSPARENT);
            getWindow().setNavigationBarColor(Color.TRANSPARENT);
        } catch (RuntimeException ignored) {
        }
        draw();
    }

    @Override
    protected void onResume() {
        Updater.check(this, () -> runOnUiThread(() -> {
            draw();
            Updater.offer(this, skin);
        }));
        super.onResume();
        if (list != null) draw();
        if (skin != null) Updater.offer(this, skin);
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
        boolean wall = Walls.app(this).exists();
        skin = new Skin(this, prefs.getInt("theme", 0), wall);
        Bitmap w = wall ? appWall() : null;
        if (wall && w == null) skin = new Skin(this, prefs.getInt("theme", 0), false);
        Spin.tint(skin);
        if (glass == null) {
            glass = new GlassDrawable(skin, w, 0f, getResources().getDisplayMetrics().density);
            getWindow().setBackgroundDrawable(glass);
        } else glass.set(skin, w);
        glass.spinner = true;
        File moving = wall ? Walls.appMotion(this) : null;
        long stamp = moving == null ? 0 : moving.lastModified();
        if (stamp != movingStamp) {
            movingStamp = stamp;
            glass.motion(this, moving);
        }
        int flags = skin.dark ? 0 : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        scroll.setSystemUiVisibility(flags);
    }

    private void draw() {
        final int keep = scroll.getScrollY();
        final int keepTheme = themeRow == null ? 0 : themeRow.getScrollX();
        final int keepCustom = customRow == null || popped != null ? 0 : customRow.getScrollX();
        final int keepApp = appRow == null ? 0 : appRow.getScrollX();
        appRow = null;
        applySkin();
        snowLayer.set(prefs.getBoolean("appsnow", false), skin.dark);
        list.removeAllViews();
        header();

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
        setup.addView(action("1.  Enable SCboard", false, () -> startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))));
        setup.addView(action("2.  Choose SCboard as keyboard", true, () -> ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).showInputMethodPicker()));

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
                Bitmap before = GenieFrame.capture(getWindow().getDecorView());
                int[] at = new int[2];
                v.getLocationInWindow(at);
                float x = at[0] + v.getWidth() / 2f, y = at[1] + v.getHeight() / 2f;
                prefs.edit().putInt("theme", idx).apply();
                follow = true;
                draw();
                ThemeWave.play(this, before, x, y, Theme.wave(idx));
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 46), Ui.dp(this, 38));
            lp.rightMargin = Ui.dp(this, 6);
            dots.addView(chip, lp);
            if (i == cur) themeView = chip;
        }
        hs.addView(dots);
        look.addView(hs);
        look.addView(label("Keyboard height"));
        LinearLayout hrow = new LinearLayout(this);
        String[] hn = {"Short", "Normal", "Tall"};
        int hcur = prefs.getInt("height", 1);
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            TextView chip = Ui.chip(this, skin, hn[i], i == hcur);
            chip.setOnClickListener(v -> {
                prefs.edit().putInt("height", idx).apply();
                draw();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.rightMargin = Ui.dp(this, 8);
            hrow.addView(chip, lp);
        }
        look.addView(hrow);
        look.addView(toggle("Keyboard snow", "snow", false));

        wallSection();

        appSection();
        fading = null;

        LinearLayout kb = section("Keyboard");
        kb.addView(toggle("Number row", "numrow", false));
        kb.addView(choice("One-handed mode", "hand", 0, new int[]{0, 1, 2}, new String[]{"Off", "Right", "Left"}));
        kb.addView(toggle("Auto capitalize", "autocap", false));
        kb.addView(toggle("Word suggestions", "predict", true));
        kb.addView(toggle("Double space for period", "dotspace", true));
        kb.addView(toggle("Key preview", "preview", true));
        kb.addView(toggle("Animation", "anim", true));
        kb.addView(toggle("Liquid glass", "glass", true));
        kb.addView(toggle("Show page behind keyboard on search", "behind", true));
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

        contact();

        developer();

        LinearLayout test = section("Try typing");
        EditText et = new EditText(this);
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

    private void appSection() {
        LinearLayout box = section("App wallpaper");
        boolean custom = Walls.app(this).exists();
        if (custom && prefs.getString("apppast", "").isEmpty()) prefs.edit().putString("apppast", Walls.remember(this, true)).apply();
        final boolean open = custom || appOpen;
        final boolean[] locked = {!open};
        android.widget.FrameLayout gate = new android.widget.FrameLayout(this) {
            @Override
            public boolean onInterceptTouchEvent(android.view.MotionEvent e) {
                return locked[0];
            }
        };
        box.addView(new Tabs(this, skin, L.t(this, "Default"), L.t(this, "Custom"), open ? 1 : 0, at -> {
            appOpen = at == 1;
            locked[0] = !appOpen;
            gate.animate().alpha(appOpen ? 1f : 0.35f).setDuration(260).start();
            if (!appOpen && Walls.app(this).exists()) {
                Walls.clearApp(this);
                prefs.edit().remove("apppast").apply();
                backdrop = null;
                list.postDelayed(() -> {
                    if (!isDestroyed()) draw();
                }, 280);
            }
        }), new LinearLayout.LayoutParams(-1, Ui.dp(this, 46)));
        LinearLayout inside = new LinearLayout(this);
        inside.setOrientation(LinearLayout.VERTICAL);
        inside.setPadding(0, Ui.dp(this, 8), 0, 0);
        appRow = past(inside, addTile(this::pickApp), true, custom ? prefs.getString("apppast", "") : null);
        gate.addView(inside);
        gate.setAlpha(open ? 1f : 0.35f);
        box.addView(gate, new LinearLayout.LayoutParams(-1, -2));
        box.addView(toggle("App snow", "appsnow", false));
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
        if (entered) return;
        entered = true;
        for (int i = 0; i < list.getChildCount(); i++) {
            View v = list.getChildAt(i);
            v.setAlpha(0f);
            v.setTranslationY(Ui.dp(this, 16));
            v.animate().alpha(1f).translationY(0f).setStartDelay(Math.min(i, 8) * 40L).setDuration(280)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(2f)).start();
        }
    }

    private void header() {
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout names = new LinearLayout(this);
        names.setOrientation(LinearLayout.VERTICAL);
        TextView title = Ui.text(this, skin, "SCboard", 30f, skin.text);
        title.getPaint().setFakeBoldText(true);
        names.addView(title);
        try {
            names.addView(Ui.text(this, skin, "v" + getPackageManager().getPackageInfo(getPackageName(), 0).versionName, 12f, skin.sub));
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
        social(box, "WhatsApp channel", WHATSAPP);
        social(box, "TikTok", TIKTOK);
        social(box, "Telegram", TELEGRAM);
    }

    private void social(LinearLayout box, String label, String url) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14));
        row.setBackground(Ui.card(this, skin, 18));
        row.addView(Ui.text(this, skin, label, 15f, skin.text), new LinearLayout.LayoutParams(0, -2, 1f));
        row.addView(Ui.text(this, skin, "\u203a", 24f, skin.mark));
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
        box.addView(row, p);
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
        String info = "\n\n\nSCboard | " + android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL + " | Android " + android.os.Build.VERSION.RELEASE;
        Uri uri = Uri.parse("mailto:" + EMAIL + "?subject=" + Uri.encode("[SCboard] " + tag) + "&body=" + Uri.encode(info));
        try {
            startActivity(new Intent(Intent.ACTION_SENDTO, uri));
        } catch (android.content.ActivityNotFoundException e) {
            ((android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(android.content.ClipData.newPlainText("email", EMAIL));
            Notice.show(this, skin, "No email app found. Address copied.", true);
        }
    }

    private LinearLayout section(String name) {
        TextView t = Ui.text(this, skin, name, 13f, skin.sub);
        t.getPaint().setFakeBoldText(true);
        t.setPadding(0, Ui.dp(this, 26), 0, Ui.dp(this, 10));
        list.addView(t);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 10));
        android.graphics.drawable.GradientDrawable panel = Ui.solid(this, skin.text & 0x00FFFFFF | 0x0A000000, 22);
        panel.setStroke(Ui.dp(this, 1), skin.hair);
        box.setBackground(panel);
        list.addView(box, new LinearLayout.LayoutParams(-1, -2));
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
        if (!Updater.back()) super.onBackPressed();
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
        int pick = prefs.getInt("theme", 0);
        Spin wheel = new Spin(this, skin.black ? Color.WHITE : Theme.wave(pick));
        waiting.setContentView(wheel, new ViewGroup.LayoutParams(Ui.dp(this, 72), Ui.dp(this, 72)));
        android.view.Window w = waiting.getWindow();
        w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        w.setDimAmount(0.6f);
        waiting.show();
        w.setLayout(Ui.dp(this, 72), Ui.dp(this, 72));
    }

    @Override
    protected void onStop() {
        if (glass != null) glass.stop();
        super.onStop();
    }

    @Override
    protected void onDestroy() {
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
