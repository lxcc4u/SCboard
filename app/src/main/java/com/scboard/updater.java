package com.scboard;

import java.io.OutputStream;
import java.io.InputStream;
import android.provider.Settings;
import android.content.pm.PackageInstaller;
import android.content.res.ColorStateList;
import android.widget.ProgressBar;
import java.io.IOException;
import android.widget.TextView;
import android.widget.LinearLayout;
import android.view.WindowManager;
import android.view.Window;
import android.view.View;
import android.view.Gravity;
import android.graphics.drawable.ColorDrawable;
import android.graphics.Color;
import android.app.PendingIntent;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Dialog;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.SystemClock;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

final class Updater {
    private static final String VERSION_URL = "https://raw.githubusercontent.com/lxcc4u/SCboard/HEAD/update.txt";
    private static final String APK_URL = "https://github.com/lxcc4u/SCboard/releases/latest/download/SCboard.apk";
    private static long checkedAt;

    private static SharedPreferences store(Context c) {
        return c.getSharedPreferences("updater", Context.MODE_PRIVATE);
    }

    static boolean needed(Context c) {
        try {
            String mine = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
            long code = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).getLongVersionCode();
            String latest = store(c).getString("latest", "");
            return newer(latest, mine) || !newer(mine, latest) && store(c).getLong("build", 0) > code;
        } catch (Exception e) {
            return false;
        }
    }

    private static View greeting;

    static boolean greeted(Context c) {
        try {
            return store(c).getLong("greeted", 0) == c.getPackageManager().getPackageInfo(c.getPackageName(), 0).lastUpdateTime;
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            return true;
        }
    }

    static void offer(Activity a, Skin s) {
        if (welcome(a, s) || a.getSharedPreferences("l", Context.MODE_PRIVATE).getBoolean("pending", false) || !needed(a) || a.isFinishing() || store(a).getString("seen", "").equals(tag(a))) return;
        store(a).edit().putString("seen", tag(a)).apply();
        popup(a, s);
    }

    static boolean covering(Activity a) {
        return showing(a) || greeting != null && greeting.getParent() != null && greeting.getContext() == a;
    }

    private static boolean welcome(Activity a, Skin s) {
        if (greeting != null && greeting.getParent() != null && greeting.getContext() == a) return true;
        final long installed;
        try {
            installed = a.getPackageManager().getPackageInfo(a.getPackageName(), 0).lastUpdateTime;
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            return false;
        }
        if (store(a).getLong("greeted", 0) == installed || a.isFinishing()) return false;
        android.view.ViewGroup decor = (android.view.ViewGroup) a.getWindow().getDecorView();
        android.widget.FrameLayout page = new android.widget.FrameLayout(a);
        page.setBackgroundColor(surface(s));
        page.setClickable(true);
        LinearLayout column = new LinearLayout(a);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(Gravity.CENTER_HORIZONTAL);
        column.setPadding(Ui.dp(a, 28), 0, Ui.dp(a, 28), 0);
        android.widget.ImageView logo = new android.widget.ImageView(a);
        logo.setImageBitmap(logo(a));
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(Ui.dp(a, 112), Ui.dp(a, 112));
        size.bottomMargin = Ui.dp(a, 28);
        column.addView(logo, size);
        TextView title = Ui.text(a, s, "Welcome to SCboard.", 24f, s.text);
        title.getPaint().setFakeBoldText(true);
        title.setGravity(Gravity.CENTER);
        column.addView(title, new LinearLayout.LayoutParams(-1, -2));
        TextView body = Ui.text(a, s, "Enjoy a simple and comfortable typing experience.", 15f, s.sub);
        body.setGravity(Gravity.CENTER);
        body.setPadding(0, Ui.dp(a, 12), 0, 0);
        column.addView(body, new LinearLayout.LayoutParams(-1, -2));
        android.widget.FrameLayout.LayoutParams middle = new android.widget.FrameLayout.LayoutParams(-1, -2, Gravity.TOP);
        middle.topMargin = a.getResources().getDisplayMetrics().heightPixels / 5;
        page.addView(column, middle);
        TextView enter = Ui.text(a, s, "Enter", 15f, 0xFF000000);
        enter.getPaint().setFakeBoldText(true);
        enter.setGravity(Gravity.CENTER);
        android.graphics.drawable.Drawable mark = a.getDrawable(R.drawable.entericon).mutate();
        mark.setTint(0xFF000000);
        mark.setBounds(0, 0, Ui.dp(a, 20), Ui.dp(a, 20));
        enter.setCompoundDrawablesRelative(mark, null, null, null);
        enter.setCompoundDrawablePadding(Ui.dp(a, 8));
        enter.setPadding(Ui.dp(a, 22), 0, Ui.dp(a, 24), 0);
        enter.setBackground(Ui.solid(a, 0xFFFFFFFF, 24));
        Ui.press(enter);
        android.widget.FrameLayout.LayoutParams corner = new android.widget.FrameLayout.LayoutParams(-2, Ui.dp(a, 48), Gravity.BOTTOM | Gravity.END);
        corner.setMargins(0, 0, Ui.dp(a, 20), Ui.dp(a, 20));
        page.addView(enter, corner);
        page.setOnApplyWindowInsetsListener((v, i) -> {
            v.setPadding(0, 0, 0, i.getSystemWindowInsetBottom());
            return i;
        });
        enter.setOnClickListener(v -> {
            enter.setEnabled(false);
            store(a).edit().putLong("greeted", installed).apply();
            greeting = null;
            Fade.leave(page, () -> decor.removeView(page));
            Fade.after(a.findViewById(android.R.id.content), () -> {
            });
            if (a instanceof settingsactivity) ((settingsactivity) a).arrive();
        });
        int order = 0;
        for (View part : new View[]{logo, title, body, enter}) {
            part.setAlpha(0f);
            part.setTranslationY(Ui.dp(a, 14));
            part.animate().alpha(1f).translationY(0f).setStartDelay(120 + 110L * order++).setDuration(520)
                .setInterpolator(new android.view.animation.PathInterpolator(0.2f, 0.8f, 0.2f, 1f)).start();
        }
        greeting = page;
        decor.addView(page, new android.view.ViewGroup.LayoutParams(-1, -1));
        page.requestApplyInsets();
        if (android.os.Build.VERSION.SDK_INT >= 33 && a.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) page.postDelayed(() -> {
            if (page.getParent() != null && !a.isFinishing()) a.requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 3);
        }, 700);
        return true;
    }

    private static final String[] NEWS = {"New user interface", "New typing sound", "2 new keyboard themes"};

    static android.graphics.Bitmap logo(Context c) {
        int size = Ui.dp(c, 112), extra = size / 4;
        android.graphics.drawable.AdaptiveIconDrawable icon = (android.graphics.drawable.AdaptiveIconDrawable) c.getDrawable(R.mipmap.appicon);
        android.graphics.Bitmap flat = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas canvas = new android.graphics.Canvas(flat);
        for (android.graphics.drawable.Drawable layer : new android.graphics.drawable.Drawable[]{icon.getBackground(), icon.getForeground()}) {
            layer.setBounds(-extra, -extra, size + extra, size + extra);
            layer.draw(canvas);
        }
        android.graphics.Bitmap round = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        paint.setShader(new android.graphics.BitmapShader(flat, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP));
        new android.graphics.Canvas(round).drawRoundRect(0, 0, size, size, size * 0.28f, size * 0.28f, paint);
        return round;
    }

    private static View source;

    static void from(View v) {
        source = v;
    }

    private static float[] origin(Activity a) {
        if (source != null && source.getContext() == a && source.isAttachedToWindow() && source.getWidth() > 0) {
            int[] at = new int[2];
            source.getLocationInWindow(at);
            return new float[]{at[0] + source.getWidth() / 2f, at[1] + source.getHeight() / 2f};
        }
        return new float[]{a.getWindow().getDecorView().getWidth() - Ui.dp(a, 40), Ui.dp(a, 68)};
    }

    private static boolean newer(String latest, String mine) {
        if (!latest.matches("\\d+(\\.\\d+)*")) return false;
        String[] a = latest.split("\\."), b = mine.split("\\.");
        for (int i = 0; i < Math.max(a.length, b.length); i++) {
            int x = i < a.length ? Integer.parseInt(a[i]) : 0;
            int y = i < b.length ? Integer.parseInt(b[i]) : 0;
            if (x != y) return x > y;
        }
        return false;
    }

    static void check(Context c, Runnable done) {
        long now = SystemClock.elapsedRealtime();
        if (checkedAt != 0 && now - checkedAt < 900000) return;
        checkedAt = now;
        final Context app = c.getApplicationContext();
        new Thread(() -> {
            try {
                HttpURLConnection h = (HttpURLConnection) new URL(VERSION_URL).openConnection();
                h.setConnectTimeout(8000);
                h.setReadTimeout(8000);
                read(app, h);
                done.run();
            } catch (Exception e) {
                checkedAt = 0;
            }
        }).start();
    }

    private static boolean read(Context app, HttpURLConnection h) throws IOException {
        try (BufferedReader in = new BufferedReader(new InputStreamReader(h.getInputStream(), "UTF-8"))) {
            String line = in.readLine();
            if (line == null || !line.trim().matches("\\d+(\\.\\d+)*")) return false;
            StringBuilder notes = new StringBuilder();
            String note;
            long build = 0;
            for (int i = 0; i < 12 && (note = in.readLine()) != null; ) {
                note = note.trim();
                if (note.isEmpty()) continue;
                if (note.matches("build \\d{1,9}")) {
                    build = Long.parseLong(note.substring(6));
                    continue;
                }
                notes.append(note.length() > 120 ? note.substring(0, 120) : note).append('\n');
                i++;
            }
            store(app).edit().putString("latest", line.trim()).putString("notes", notes.toString().trim()).putLong("build", build).apply();
            announce(app);
            return true;
        }
    }

    private static CharSequence bullet(Context c, Skin s, String line) {
        android.text.SpannableString item = new android.text.SpannableString(line);
        item.setSpan(new android.text.style.BulletSpan(Ui.dp(c, 8), s.sub, Ui.dp(c, 3)), 0, item.length(), android.text.Spanned.SPAN_INCLUSIVE_EXCLUSIVE);
        return item;
    }

    private static void changes(Activity a, Skin s, LinearLayout card) {
        String notes = store(a).getString("notes", "");
        if (notes.isEmpty()) return;
        String[] lines = notes.split("\n");
        TextView head = Ui.text(a, s, "What's new", 15f, s.text);
        head.getPaint().setFakeBoldText(true);
        head.setPadding(0, Ui.dp(a, 28), 0, Ui.dp(a, 4));
        card.addView(head, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        TextView[] rows = new TextView[lines.length];
        for (int i = 0; i < lines.length; i++) {
            rows[i] = Ui.text(a, s, "", 13f, s.sub);
            rows[i].setText(bullet(a, s, L.t(a, lines[i])));
            rows[i].setPadding(0, Ui.dp(a, 8), 0, 0);
            list.addView(rows[i]);
        }
        card.addView(list, new LinearLayout.LayoutParams(-1, -2));
        String code = L.code(a), target = code.equals("zh") ? "zh-CN" : code;
        new Thread(() -> {
            for (int i = 0; i < lines.length; i++) {
                if (java.util.Arrays.asList(NEWS).contains(lines[i])) continue;
                try {
                    String done = Translator.translate(lines[i], "auto", target);
                    TextView row = rows[i];
                    row.post(() -> row.setText(bullet(a, s, done)));
                } catch (Exception ignored) {
                }
            }
        }).start();
    }

    private static void fetch(Context c, java.util.function.Consumer<Boolean> done) {
        final Context app = c.getApplicationContext();
        new Thread(() -> {
            boolean ok = false;
            try {
                HttpURLConnection h = (HttpURLConnection) new URL(VERSION_URL).openConnection();
                h.setConnectTimeout(8000);
                h.setReadTimeout(8000);
                h.setUseCaches(false);
                ok = read(app, h);
            } catch (Exception ignored) {
            }
            done.accept(ok);
        }).start();
    }

    private static final String CHANNEL = "update";
    private static final int NOTE = 41;

    private static java.io.File apk(Context c) {
        return new java.io.File(c.getFilesDir(), "update" + tag(c).replaceAll("[^0-9]", "") + ".apk");
    }

    private static void tidy(Context c) {
        java.io.File[] files = c.getFilesDir().listFiles();
        if (files == null) return;
        String keep = needed(c) ? apk(c).getName() : "";
        for (java.io.File f : files) {
            if (f.getName().startsWith("update") && f.getName().endsWith(".apk") && !f.getName().equals(keep)) f.delete();
        }
    }

    private static String tag(Context c) {
        return store(c).getString("latest", "") + "+" + store(c).getLong("build", 0);
    }

    private static void announce(Context c) {
        tidy(c);
        if (!needed(c)) {
            c.getSystemService(NotificationManager.class).cancel(NOTE);
            store(c).edit().remove("told").apply();
            return;
        }
        if (busy || store(c).getString("told", "").equals(tag(c))) return;
        if (note(c, null, -1)) store(c).edit().putString("told", tag(c)).apply();
    }

    private static boolean note(Context c, String text, int percent) {
        NotificationManager manager = c.getSystemService(NotificationManager.class);
        if (!manager.areNotificationsEnabled()) return false;
        manager.createNotificationChannel(new NotificationChannel(CHANNEL, "Update", NotificationManager.IMPORTANCE_DEFAULT));
        PendingIntent open = PendingIntent.getActivity(c, NOTE, new Intent(c, settingsactivity.class).putExtra("update", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = new Notification.Builder(c, CHANNEL)
            .setSmallIcon(R.drawable.updateicon)
            .setContentTitle(L.t(c, "SCboard update") + " " + store(c).getString("latest", ""))
            .setContentText(text)
            .setContentIntent(open)
            .setOnlyAlertOnce(true)
            .setAutoCancel(percent < 0)
            .setOngoing(percent >= 0);
        if (percent >= 0) b.setProgress(100, percent, false);
        manager.notify(NOTE, b.build());
        return true;
    }

    static int surface(Skin s) {
        if (s.black) return 0xFF000000;
        if (s.dark) return Skin.mix(0xFF0E1014, s.p.bottom, s.p.dark ? 0.4f : 0.1f);
        return Skin.mix(s.p.bottom, 0xFF000000, 0.08f);
    }

    static TextView choice(Context a, Skin s, String text, boolean main) {
        TextView v = Ui.chip(a, s, text, main);
        android.graphics.drawable.GradientDrawable back = Ui.solid(a, main ? s.accent : s.text & 0x00FFFFFF | 0x18000000, 18);
        if (main) back.setStroke(Ui.dp(a, 1), s.text & 0x00FFFFFF | 0x55000000);
        v.setBackground(back);
        return v;
    }

    static LinearLayout shell(Context a, Skin s) {
        LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(Ui.dp(a, 22), Ui.dp(a, 24), Ui.dp(a, 22), Ui.dp(a, 18));
        android.graphics.drawable.GradientDrawable back = Ui.solid(a, surface(s), 30);
        back.setStroke(Ui.dp(a, 1), s.black ? 0xFFFFFFFF : s.hair);
        card.setBackground(back);
        return card;
    }

    static void closer(Context a, Skin s, LinearLayout card, Runnable close) {
        View x = Ui.back(a, s.text);
        x.setOnClickListener(v -> close.run());
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(Ui.dp(a, 40), Ui.dp(a, 40));
        p.gravity = Gravity.START;
        p.topMargin = -Ui.dp(a, 14);
        p.leftMargin = -Ui.dp(a, 12);
        card.addView(x, 0, p);
    }

    static void wide(Context a, LinearLayout card, TextView v) {
        v.setTextSize(15f);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(a, 48));
        p.topMargin = Ui.dp(a, 8);
        card.addView(v, p);
    }

    static void show(Dialog d, Activity a, View card) {
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        d.setContentView(card);
        d.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        d.getWindow().setDimAmount(0.65f);
        card.setAlpha(0f);
        card.setScaleX(0.9f);
        card.setScaleY(0.9f);
        d.show();
        d.getWindow().setLayout(Ui.dp(a, 310), WindowManager.LayoutParams.WRAP_CONTENT);
        card.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(240).setInterpolator(new android.view.animation.OvershootInterpolator(1.1f)).start();
    }

    private static View screen;
    private static Object registered;
    private static Runnable leave;

    static boolean back() {
        if (screen == null || leave == null || !screen.isAttachedToWindow()) return false;
        leave.run();
        return true;
    }

    private static final class Page {
        final android.widget.FrameLayout root;
        final LinearLayout body, foot;
        final View arrow;

        Page(Activity a, Skin s) {
            root = new android.widget.FrameLayout(a);
            root.setBackgroundColor(0xFF000000);
            root.setClickable(true);
            LinearLayout column = new LinearLayout(a);
            column.setOrientation(LinearLayout.VERTICAL);
            column.setPadding(Ui.dp(a, 24), Ui.dp(a, 8), Ui.dp(a, 24), Ui.dp(a, 20));
            arrow = Ui.back(a, s.text);
            arrow.setTag("arrow");
            LinearLayout.LayoutParams corner = new LinearLayout.LayoutParams(Ui.dp(a, 48), Ui.dp(a, 48));
            corner.gravity = Gravity.START;
            column.addView(arrow, corner);
            android.widget.ScrollView scroll = new android.widget.ScrollView(a);
            scroll.setVerticalScrollBarEnabled(false);
            scroll.setPadding(0, Ui.dp(a, 16), 0, Ui.dp(a, 16));
            body = new LinearLayout(a);
            body.setOrientation(LinearLayout.VERTICAL);
            body.setGravity(Gravity.CENTER_HORIZONTAL);
            body.setPadding(Ui.dp(a, 20), Ui.dp(a, 32), Ui.dp(a, 20), Ui.dp(a, 28));
            body.setBackground(new LensCard(a, 36));
            android.widget.ImageView logo = new android.widget.ImageView(a);
            logo.setImageBitmap(logo(a));
            LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(Ui.dp(a, 96), Ui.dp(a, 96));
            size.bottomMargin = Ui.dp(a, 24);
            body.addView(logo, size);
            scroll.addView(body);
            column.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
            foot = new LinearLayout(a);
            foot.setOrientation(LinearLayout.VERTICAL);
            column.addView(foot, new LinearLayout.LayoutParams(-1, -2));
            root.addView(column, new android.widget.FrameLayout.LayoutParams(-1, -1));
            root.setOnApplyWindowInsetsListener((v, i) -> {
                v.setPadding(0, i.getSystemWindowInsetTop(), 0, i.getSystemWindowInsetBottom());
                return i;
            });
        }
    }

    private static boolean showing(Activity a) {
        return screen != null && screen.getContext() == a;
    }

    private static void open(Activity a, Skin s, View page) {
        android.view.ViewGroup decor = (android.view.ViewGroup) a.getWindow().getDecorView();
        View old = showing(a) ? screen : null;
        if (old == null) {
            leave = () -> close(a, s, screen);
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                android.window.OnBackInvokedCallback callback = leave::run;
                a.getOnBackInvokedDispatcher().registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback);
                registered = callback;
            }
        }
        screen = page;
        Runnable enter = () -> {
            if (screen != page) return;
            if (old != null) decor.removeView(old);
            decor.addView(page, new android.view.ViewGroup.LayoutParams(-1, -1));
            page.requestApplyInsets();
            if (old == null) Fade.leave(a.findViewById(android.R.id.content), () -> {
            });
            Fade.enter(page, 0);
        };
        if (decor.getWidth() > 0) enter.run();
        else decor.post(enter);
    }

    private static void close(Activity a, Skin s, View page) {
        if (screen != page || page == null) return;
        android.view.ViewGroup decor = (android.view.ViewGroup) a.getWindow().getDecorView();
        screen = null;
        if (android.os.Build.VERSION.SDK_INT >= 33 && registered != null) a.getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback((android.window.OnBackInvokedCallback) registered);
        registered = null;
        leave = null;
        Fade.back(a.findViewById(android.R.id.content));
        Fade.leave(page, () -> decor.removeView(page));
    }

    private static TextView line(Activity a, Skin s, LinearLayout into, String text, float size, int color, int top) {
        TextView v = Ui.text(a, s, text, size, color);
        v.setGravity(Gravity.CENTER);
        v.setPadding(0, Ui.dp(a, top), 0, 0);
        into.addView(v, new LinearLayout.LayoutParams(-1, -2));
        return v;
    }

    static void panel(Activity a, Skin s) {
        if (a.isFinishing() || showing(a)) return;
        String mine = "";
        try {
            mine = a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName;
        } catch (android.content.pm.PackageManager.NameNotFoundException ignored) {
        }
        final String version = mine;
        Page page = new Page(a, s);
        page.arrow.setOnClickListener(v -> close(a, s, page.root));
        TextView title = line(a, s, page.body, "Checking\u2026", 24f, s.text, 0);
        title.getPaint().setFakeBoldText(true);
        TextView detail = line(a, s, page.body, "", 15f, s.sub, 10);
        detail.setText("v" + version);
        Spin wheel = new Spin(a, s);
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(Ui.dp(a, 48), Ui.dp(a, 48));
        size.topMargin = Ui.dp(a, 24);
        page.body.addView(wheel, size);
        TextView action = choice(a, s, "Update now", true);
        action.setVisibility(View.GONE);
        wide(a, page.foot, action);
        open(a, s, page.root);
        fetch(a, ok -> a.runOnUiThread(() -> {
            if (screen != page.root || a.isFinishing()) return;
            wheel.setVisibility(View.GONE);
            if (!ok) {
                title.setText(L.t(a, "Couldn't check"));
                detail.setText(L.t(a, "Check your internet and try again"));
            } else if (needed(a)) {
                title.setText(L.t(a, "Update available"));
                action.setVisibility(View.VISIBLE);
                action.setOnClickListener(v -> popup(a, s));
            } else {
                title.setText(L.t(a, "Your SCboard is up to date"));
                title.setGravity(Gravity.CENTER);
                changes(a, s, page.body);
            }
        }));
    }

    private static TextView info, button, progress;
    private static boolean busy;
    private static volatile boolean stop;
    private static View cancel;
    private static ProgressBar bar;
    private static View update;

    static void popup(Activity a, Skin s) {
        if (!needed(a) || a.isFinishing() || showing(a) && screen == update) return;
        Page page = new Page(a, s);
        update = page.root;
        page.arrow.setOnClickListener(v -> close(a, s, page.root));
        TextView title = line(a, s, page.body, "Update available", 24f, s.text, 0);
        title.getPaint().setFakeBoldText(true);
        info = line(a, s, page.body, "", 15f, s.sub, 10);
        try {
            info.setText("v" + a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName + "  \u2192  v" + store(a).getString("latest", ""));
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            info.setText("v" + store(a).getString("latest", ""));
        }
        weight(a, s, page.body);
        changes(a, s, page.body);
        bar = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(1000);
        bar.setProgressTintList(ColorStateList.valueOf(s.mark));
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setVisibility(View.INVISIBLE);
        row.addView(bar, new LinearLayout.LayoutParams(0, Ui.dp(a, 8), 1f));
        progress = Ui.text(a, s, "", 14f, s.text);
        progress.setGravity(Gravity.END);
        progress.setMinWidth(Ui.dp(a, 56));
        LinearLayout.LayoutParams beside = new LinearLayout.LayoutParams(-2, -2);
        beside.leftMargin = Ui.dp(a, 12);
        row.addView(progress, beside);
        cancel = Ui.cross(a, s.text);
        cancel.setOnClickListener(v -> {
            stop = true;
            v.setVisibility(View.INVISIBLE);
        });
        LinearLayout.LayoutParams end = new LinearLayout.LayoutParams(Ui.dp(a, 40), Ui.dp(a, 40));
        end.leftMargin = Ui.dp(a, 8);
        row.addView(cancel, end);
        button = choice(a, s, "Update now", true);
        button.setTextSize(15f);
        button.setOnClickListener(v -> install(a));
        android.widget.FrameLayout slot = new android.widget.FrameLayout(a);
        slot.addView(row, new android.widget.FrameLayout.LayoutParams(-1, -1));
        slot.addView(button, new android.widget.FrameLayout.LayoutParams(-1, -1));
        LinearLayout.LayoutParams hold = new LinearLayout.LayoutParams(-1, Ui.dp(a, 48));
        hold.topMargin = Ui.dp(a, 8);
        page.foot.addView(slot, hold);
        downloading(busy);
        open(a, s, page.root);
    }

    private static String decimal(double value) {
        return String.format(new java.util.Locale("id", "ID"), "%.1f", value);
    }

    private static void weight(Activity a, Skin s, LinearLayout into) {
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        android.widget.ImageView icon = new android.widget.ImageView(a);
        icon.setImageResource(R.drawable.downloadicon);
        icon.setColorFilter(s.sub);
        row.addView(icon, new LinearLayout.LayoutParams(Ui.dp(a, 18), Ui.dp(a, 18)));
        TextView text = Ui.text(a, s, "", 14f, s.sub);
        LinearLayout.LayoutParams beside = new LinearLayout.LayoutParams(-2, -2);
        beside.leftMargin = Ui.dp(a, 6);
        row.addView(text, beside);
        LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(-2, -2);
        place.topMargin = Ui.dp(a, 10);
        into.addView(row, place);
        final String release = tag(a);
        long known = release.equals(store(a).getString("sizefor", "")) ? store(a).getLong("size", 0) : 0;
        Spin wheel = new Spin(a, s);
        row.addView(wheel, 0, new LinearLayout.LayoutParams(Ui.dp(a, 18), Ui.dp(a, 18)));
        if (known > 0) {
            text.setText(decimal(known / 1048576.0) + " MB");
            wheel.setVisibility(View.GONE);
        } else icon.setVisibility(View.GONE);
        final Context app = a.getApplicationContext();
        new Thread(() -> {
            HttpURLConnection h = null;
            try {
                h = (HttpURLConnection) new URL(APK_URL).openConnection();
                h.setRequestMethod("HEAD");
                h.setConnectTimeout(8000);
                h.setReadTimeout(8000);
                h.setRequestProperty("Accept-Encoding", "identity");
                long total = h.getResponseCode() == 200 ? h.getContentLengthLong() : 0;
                if (total <= 0) {
                    row.post(() -> wheel.setVisibility(View.GONE));
                    return;
                }
                store(app).edit().putLong("size", total).putString("sizefor", release).apply();
                row.post(() -> {
                    text.setText(decimal(total / 1048576.0) + " MB");
                    wheel.setVisibility(View.GONE);
                    icon.setVisibility(View.VISIBLE);
                });
            } catch (Exception ignored) {
                row.post(() -> wheel.setVisibility(View.GONE));
            } finally {
                if (h != null) h.disconnect();
            }
        }).start();
    }

    static void failed(Context c, int status) {
        busy = false;
        boolean stopped = status == PackageInstaller.STATUS_FAILURE_ABORTED;
        if (status == PackageInstaller.STATUS_FAILURE || status == PackageInstaller.STATUS_FAILURE_INVALID) apk(c).delete();
        if (!stopped) note(c.getApplicationContext(), L.t(c, "Update failed"), -1);
        if (info != null) info.post(() -> {
            downloading(false);
            if (!stopped) info.setText(L.t(info.getContext(), "Update failed"));
        });
    }

    private static void downloading(boolean on) {
        button.setText(L.t(button.getContext(), apk(button.getContext()).exists() ? "Install" : "Update now"));
        View track = (View) bar.getParent();
        cancel.setVisibility(on && !stop ? View.VISIBLE : View.INVISIBLE);
        View next = on ? track : button, last = on ? button : track;
        next.animate().cancel();
        last.animate().cancel();
        next.setScaleX(1f);
        next.setScaleY(1f);
        if (next.getVisibility() == View.VISIBLE) {
            next.setAlpha(1f);
            last.setVisibility(View.INVISIBLE);
            return;
        }
        next.setAlpha(0f);
        next.setVisibility(View.VISIBLE);
        next.animate().alpha(1f).setStartDelay(0).setDuration(280).start();
        last.animate().alpha(0f).setStartDelay(0).setDuration(180).withEndAction(() -> last.setVisibility(View.INVISIBLE)).start();
    }

    private static void install(Activity a) {
        if (!a.getPackageManager().canRequestPackageInstalls()) {
            a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + a.getPackageName())));
            return;
        }
        if (busy) return;
        busy = true;
        stop = false;
        downloading(true);
        bar.setProgress(0);
        progress.setText("0,0%");
        bar.setIndeterminate(false);
        note(a.getApplicationContext(), "0%", 0);
        final Context app = a.getApplicationContext();
        new Thread(() -> {
            PackageInstaller installer = app.getPackageManager().getPackageInstaller();
            int id = -1;
            try {
                java.io.File ready = apk(app);
                if (!ready.exists()) download(app, ready);
                note(app, L.t(app, "Installing\u2026"), 100);
                info.post(() -> {
                    cancel.setVisibility(View.INVISIBLE);
                    bar.setIndeterminate(false);
                    bar.setProgress(1000, true);
                    progress.setText(L.t(app, "Installing\u2026"));
                });
                PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
                params.setAppPackageName(app.getPackageName());
                if (android.os.Build.VERSION.SDK_INT >= 31) params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
                id = installer.createSession(params);
                try (PackageInstaller.Session session = installer.openSession(id)) {
                    try (InputStream in = new java.io.FileInputStream(ready); OutputStream out = session.openWrite("apk", 0, ready.length())) {
                        byte[] buffer = new byte[65536];
                        int n;
                        while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
                        session.fsync(out);
                    }
                    PendingIntent result = PendingIntent.getBroadcast(app, id, new Intent(app, updatereceiver.class), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE);
                    session.commit(result.getIntentSender());
                    app.getSystemService(NotificationManager.class).cancel(NOTE);
                }
                busy = false;
                info.post(() -> downloading(false));
            } catch (Exception e) {
                if (id != -1) {
                    try {
                        installer.abandonSession(id);
                    } catch (Exception ignored) {
                    }
                }
                if (!stop) {
                    failed(app, -100);
                    return;
                }
                busy = false;
                new java.io.File(app.getFilesDir(), "update.part").delete();
                app.getSystemService(NotificationManager.class).cancel(NOTE);
                info.post(() -> downloading(false));
            }
        }).start();
    }

    private static void download(Context app, java.io.File ready) throws IOException {
        java.io.File part = new java.io.File(app.getFilesDir(), "update.part");
        HttpURLConnection h = (HttpURLConnection) new URL(APK_URL).openConnection();
        h.setConnectTimeout(10000);
        h.setReadTimeout(20000);
        h.setRequestProperty("Accept-Encoding", "identity");
        if (h.getResponseCode() != 200) throw new IOException();
        long total = h.getContentLengthLong();
        long sum = 0;
        try (InputStream in = h.getInputStream(); OutputStream out = new java.io.FileOutputStream(part)) {
            byte[] buffer = new byte[65536];
            int n, shown = -1, told = -1;
            while (!stop && (n = in.read(buffer)) != -1) {
                out.write(buffer, 0, n);
                sum += n;
                int step = total > 0 ? (int) Math.min(1000, sum * 1000 / total) : (int) (sum / 104857);
                if (step == shown) continue;
                shown = step;
                if (total > 0 && step / 10 != told) {
                    told = step / 10;
                    note(app, told + "%", told);
                }
                final String size = total > 0 ? decimal(step / 10.0) + "%" : decimal(sum / 1048576.0) + " MB";
                info.post(() -> {
                    progress.setText(size);
                    bar.setIndeterminate(total <= 0);
                    if (total > 0) bar.setProgress(step, true);
                });
            }
        }
        if (stop || total > 0 && sum != total || !part.renameTo(ready)) throw new IOException();
    }
}
