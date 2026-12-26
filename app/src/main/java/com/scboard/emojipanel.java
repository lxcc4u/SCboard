package com.scboard;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;

final class EmojiPanel extends LinearLayout {
    interface Listener {
        void emoji(String value);

        void delete();
    }

    private static final String[] NAMES = {"Recent", "Smileys", "People", "Animals & nature", "Food & drink", "Activities", "Travel & places", "Objects", "Symbols", "Flags"};
    private static final int FLAGS = 9;
    private static final String[] TONES = {"", "\uD83C\uDFFB", "\uD83C\uDFFC", "\uD83C\uDFFD", "\uD83C\uDFFE", "\uD83C\uDFFF"};
    private static final String[][] CACHE = new String[NAMES.length][];

    private final Context ctx;
    private final Skin s;
    private final Listener listener;
    private final SharedPreferences prefs;
    private final ArrayList<View> tabs = new ArrayList<>();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Paint glyphs = new Paint();
    private final Pager pager;
    private final TextView title;
    private final LinearLayout tones;
    private final FrameLayout shade;
    private final HashMap<String, String[]> variants = new HashMap<>();
    private int current;
    private boolean held;

    EmojiPanel(Context c, Skin skin, Listener l) {
        super(c);
        ctx = c;
        s = skin;
        listener = l;
        prefs = c.getSharedPreferences("l", Context.MODE_PRIVATE);
        setOrientation(VERTICAL);
        setPadding(Ui.dp(c, 6), 0, Ui.dp(c, 6), Ui.dp(c, 4));

        LinearLayout row = new LinearLayout(c);
        row.setBackground(Ui.card(c, skin, 18));
        row.setPadding(Ui.dp(c, 3), Ui.dp(c, 3), Ui.dp(c, 3), Ui.dp(c, 3));
        for (int i = 0; i < NAMES.length; i++) {
            final int index = i;
            TabIcon tab = new TabIcon(c, index, skin);
            tab.setContentDescription(L.t(c, NAMES[i]));
            Ui.press(tab);
            tab.setOnClickListener(v -> go(index));
            tabs.add(tab);
            row.addView(tab, new LayoutParams(0, Ui.dp(c, 30), 1f));
        }
        LinearLayout top = new LinearLayout(c);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(row, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));
        View delete = new DeleteIcon(c, skin);
        delete.setContentDescription("⌫");
        delete.setBackground(Ui.card(c, skin, 18));
        final int[] reps = {0};
        final Runnable repeat = new Runnable() {
            public void run() {
                listener.delete();
                ui.postDelayed(this, Math.max(55, 95 - ++reps[0] * 4));
            }
        };
        delete.setOnTouchListener((v, e) -> {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) {
                Ui.shade(v, true);
                v.animate().scaleX(0.9f).scaleY(0.9f).setDuration(140).start();
                reps[0] = 0;
                listener.delete();
                ui.postDelayed(repeat, 320);
            } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                Ui.shade(v, false);
                v.animate().scaleX(1f).scaleY(1f).setDuration(260).setInterpolator(new android.view.animation.DecelerateInterpolator(2f)).start();
                ui.removeCallbacks(repeat);
            }
            return true;
        });
        LayoutParams dp = new LayoutParams(Ui.dp(c, 46), Ui.dp(c, 36));
        dp.leftMargin = Ui.dp(c, 6);
        top.addView(delete, dp);
        addView(top, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        title = Ui.text(c, s, NAMES[0], 12f, s.sub);
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.setPadding(Ui.dp(c, 8), 0, 0, 0);
        addView(title, new LayoutParams(LayoutParams.MATCH_PARENT, Ui.dp(c, 28)));

        FrameLayout stage = new FrameLayout(c);
        pager = new Pager(c);
        stage.addView(pager, new FrameLayout.LayoutParams(-1, -1));
        shade = new FrameLayout(c);
        shade.setVisibility(GONE);
        shade.setOnClickListener(v -> hideTones());
        tones = new LinearLayout(c);
        tones.setBackground(Ui.solid(c, s.black ? 0xFF000000 : Skin.mix(s.bubble, s.accent, 0.08f), 25));
        tones.setElevation(Ui.dp(c, 8));
        tones.setPadding(Ui.dp(c, 10), 0, Ui.dp(c, 10), 0);
        shade.addView(tones, new FrameLayout.LayoutParams(Ui.dp(c, 260), Ui.dp(c, 50)));
        stage.addView(shade, new FrameLayout.LayoutParams(-1, -1));
        addView(stage, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));

        current = recent().isEmpty() ? 1 : 0;
        mark(current);
        pager.place(current, current, 0f);
        preload(1);
    }

    @Override
    protected void onDetachedFromWindow() {
        ui.removeCallbacksAndMessages(null);
        super.onDetachedFromWindow();
    }

    private String recent() {
        return prefs.getString("emoji_recent", "");
    }

    private String[] variants(String value) {
        if (variants.containsKey(value)) return variants.get(value);
        String plain = value;
        for (int i = 1; i < TONES.length; i++) plain = plain.replace(TONES[i], "");
        int first = Character.charCount(plain.codePointAt(0));
        String rest = plain.substring(first);
        if (rest.startsWith("\uFE0F")) rest = rest.substring(1);
        String[] out = new String[TONES.length];
        out[0] = plain;
        for (int i = 1; i < TONES.length && out != null; i++) {
            out[i] = plain.substring(0, first) + TONES[i] + rest;
            if (!glyphs.hasGlyph(out[i])) out = null;
        }
        variants.put(value, out);
        return out;
    }

    private boolean showTones(View cell, String value) {
        String[] all = variants(value);
        if (all == null) return false;
        tones.removeAllViews();
        for (final String v : all) {
            TextView t = new TextView(ctx);
            t.setText(v);
            t.setTextSize(26f);
            t.setGravity(Gravity.CENTER);
            t.setIncludeFontPadding(false);
            t.setTextColor(s.text);
            Ui.press(t);
            t.setOnClickListener(x -> {
                hideTones();
                pick(v);
            });
            tones.addView(t, new LayoutParams(0, LayoutParams.MATCH_PARENT, 1f));
        }
        FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) tones.getLayoutParams();
        int x = cell.getLeft() + cell.getWidth() / 2 - p.width / 2;
        int y = cell.getTop() - p.height;
        tones.setTranslationX(Math.max(0, Math.min(pager.getWidth() - p.width, x)));
        tones.setTranslationY(y < 0 ? Math.max(0, cell.getBottom()) : y);
        float top = y < 0 ? Math.max(0, cell.getBottom()) : y;
        shade.animate().cancel();
        tones.animate().cancel();
        tones.setTranslationY(top);
        tones.setAlpha(1f);
        shade.setAlpha(0f);
        shade.setVisibility(VISIBLE);
        shade.animate().alpha(1f).setDuration(220).start();
        held = true;
        return true;
    }

    private void hideTones() {
        if (shade.getVisibility() != VISIBLE) return;
        tones.animate().cancel();
        shade.animate().alpha(0f).setDuration(180).withEndAction(() -> shade.setVisibility(GONE)).start();
    }

    private String[] category(int index) {
        if (CACHE[index] != null) return CACHE[index];
        ArrayList<String> out = new ArrayList<>();
        for (String x : index == FLAGS ? flags() : line(index - 1)) if (!x.isEmpty() && glyphs.hasGlyph(x)) out.add(x);
        CACHE[index] = out.toArray(new String[0]);
        return CACHE[index];
    }

    private String[] line(int n) {
        try (BufferedReader in = new BufferedReader(new InputStreamReader(EmojiSource.open(ctx), StandardCharsets.UTF_8))) {
            String text = null;
            for (int i = 0; i <= n; i++) text = in.readLine();
            return text == null ? new String[0] : text.split(" ");
        } catch (IOException e) {
            return new String[0];
        }
    }

    private static String[] flags() {
        ArrayList<String> out = new ArrayList<>(Arrays.asList("🏁 🚩 🎌 🏴 🏳️ 🏳️‍🌈 🏳️‍⚧️ 🏴‍☠️".split(" ")));
        ArrayList<String> codes = new ArrayList<>(Arrays.asList(java.util.Locale.getISOCountries()));
        for (String extra : new String[]{"AC", "CP", "CQ", "DG", "EA", "EU", "IC", "TA", "UN", "XK"}) if (!codes.contains(extra)) codes.add(extra);
        java.util.Collections.sort(codes);
        for (String code : codes) {
            out.add(new StringBuilder().appendCodePoint(0x1F1E6 + code.charAt(0) - 'A').appendCodePoint(0x1F1E6 + code.charAt(1) - 'A').toString());
        }
        for (String region : new String[]{"gbeng", "gbsct", "gbwls"}) {
            StringBuilder b = new StringBuilder().appendCodePoint(0x1F3F4);
            for (char ch : region.toCharArray()) b.appendCodePoint(0xE0000 + ch);
            out.add(b.appendCodePoint(0xE007F).toString());
        }
        return out.toArray(new String[0]);
    }

    private void preload(final int index) {
        if (index >= NAMES.length) return;
        ui.postDelayed(() -> {
            category(index);
            preload(index + 1);
        }, 40);
    }

    private void go(int next) {
        pager.finish();
        if (next == current) return;
        int from = current;
        mark(next);
        pager.run(from, next, 0f, 1f, 340);
    }

    private void mark(int index) {
        hideTones();
        title.setText(L.t(ctx, NAMES[index]));
        for (int i = 0; i < tabs.size(); i++) {
            View tab = tabs.get(i);
            tab.setSelected(i == index);
            tab.setBackground(i == index ? Ui.picked(ctx, s, 14) : null);
            tab.setAlpha(i == index ? 1f : 0.55f);
            tab.invalidate();
        }
    }

    private View page(int index) {
        final ArrayList<String> items = new ArrayList<>();
        if (index > 0) items.addAll(Arrays.asList(category(index)));
        else if (!recent().isEmpty()) items.addAll(Arrays.asList(recent().split(" ")));
        FrameLayout page = new FrameLayout(ctx);
        GridView grid = new GridView(ctx);
        grid.setNumColumns(8);
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setVerticalScrollBarEnabled(false);
        android.graphics.drawable.StateListDrawable touch = new android.graphics.drawable.StateListDrawable();
        android.graphics.drawable.GradientDrawable hit = Ui.solid(ctx, 0xB0808080, 14);
        touch.addState(new int[]{android.R.attr.state_pressed}, hit);
        touch.addState(new int[]{}, new ColorDrawable(0));
        grid.setSelector(touch);
        grid.setDrawSelectorOnTop(false);
        grid.setCacheColorHint(0);
        grid.setAdapter(new BaseAdapter() {
            public int getCount() {
                return items.size();
            }

            public Object getItem(int position) {
                return items.get(position);
            }

            public long getItemId(int position) {
                return position;
            }

            public View getView(int position, View old, ViewGroup parent) {
                TextView t = (TextView) old;
                if (t == null) {
                    t = new TextView(ctx);
                    t.setTextSize(26f);
                    t.setGravity(Gravity.CENTER);
                    t.setIncludeFontPadding(false);
                    t.setTextColor(s.text);
                    t.setLayoutParams(new GridView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(ctx, 44)));
                }
                t.setText(items.get(position));
                return t;
            }
        });
        grid.setOnItemClickListener((parent, view, position, id) -> {
            hideTones();
            pick(items.get(position));
        });
        grid.setOnItemLongClickListener((parent, view, position, id) -> showTones(view, items.get(position)));
        page.addView(grid, new FrameLayout.LayoutParams(-1, -1));
        if (items.isEmpty()) {
            TextView empty = Ui.text(ctx, s, "Emoji you use show up here", 14f, s.sub);
            empty.setGravity(Gravity.CENTER);
            page.addView(empty, new FrameLayout.LayoutParams(-1, -1));
        }
        return page;
    }

    private final class Pager extends FrameLayout {
        private final View[] pages = new View[NAMES.length];
        private ValueAnimator anim;
        private VelocityTracker speed;
        private float x0, y0, t;
        private boolean drag, stale;
        private int target;
        private final Runnable warm = new Runnable() {
            public void run() {
                if (getWidth() <= 0 || drag || anim != null) return;
                if (stale && current != 0 && pages[0] != null) {
                    removeView(pages[0]);
                    pages[0] = null;
                    stale = false;
                }
                for (int i = current - 1; i <= current + 1; i += 2) {
                    if (i >= 0 && i < NAMES.length && pages[i] == null) get(i).setVisibility(INVISIBLE);
                }
            }
        };

        Pager(Context c) {
            super(c);
        }

        @Override
        protected void onSizeChanged(int w, int h, int ow, int oh) {
            setClipBounds(new Rect(0, 0, w, h));
            postDelayed(warm, 200);
        }

        private View get(int i) {
            if (pages[i] == null) {
                pages[i] = page(i);
                addView(pages[i], new LayoutParams(-1, -1));
            }
            return pages[i];
        }

        void place(int from, int to, float f) {
            float w = getWidth();
            int dir = to >= from ? 1 : -1;
            View a = get(from), b = get(to);
            for (View v : pages) if (v != null && v != a && v != b) v.setVisibility(INVISIBLE);
            a.setVisibility(VISIBLE);
            b.setVisibility(VISIBLE);
            a.setTranslationX(from == to ? 0f : -dir * f * w);
            if (from != to) b.setTranslationX(dir * (1f - f) * w);
        }

        private void settle(int index) {
            current = index;
            place(index, index, 0f);
            for (int i = 0; i < pages.length; i++) {
                if (pages[i] != null) pages[i].setLayerType(LAYER_TYPE_NONE, null);
            }
            removeCallbacks(warm);
            post(warm);
        }

        private void layer(int index) {
            if (index < 0 || index >= NAMES.length) return;
            View v = get(index);
            if (v.getLayerType() != LAYER_TYPE_HARDWARE) v.setLayerType(LAYER_TYPE_HARDWARE, null);
        }

        void finish() {
            if (anim != null) anim.end();
        }

        void run(final int from, final int to, float start, final float end, long ms) {
            if (to == 0 && from != 0 && pages[0] != null) {
                removeView(pages[0]);
                pages[0] = null;
            }
            place(from, to, start);
            layer(from);
            layer(to);
            anim = ValueAnimator.ofFloat(start, end);
            anim.setDuration(ms);
            anim.setInterpolator(new PathInterpolator(0.22f, 1f, 0.36f, 1f));
            anim.addUpdateListener(a -> place(from, to, (float) a.getAnimatedValue()));
            anim.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator a) {
                    anim = null;
                    settle(end > 0.5f ? to : from);
                }
            });
            anim.start();
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent e) {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) {
                finish();
                held = false;
                x0 = e.getRawX();
                y0 = e.getRawY();
                drag = false;
                if (speed != null) speed.recycle();
                speed = VelocityTracker.obtain();
                track(e);
            } else if (a == MotionEvent.ACTION_MOVE) {
                track(e);
                float dx = e.getRawX() - x0;
                if (!held && Math.abs(dx) > ViewConfiguration.get(getContext()).getScaledTouchSlop() && Math.abs(dx) > Math.abs(e.getRawY() - y0) * 1.2f) {
                    drag = true;
                    x0 = e.getRawX();
                    target = current;
                    layer(current);
                    layer(current - 1);
                    layer(current + 1);
                    t = 0f;
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
            }
            return drag;
        }

        private void track(MotionEvent e) {
            if (speed == null) return;
            MotionEvent m = MotionEvent.obtain(e);
            m.setLocation(e.getRawX(), e.getRawY());
            speed.addMovement(m);
            m.recycle();
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) return true;
            if (!drag) {
                if (a == MotionEvent.ACTION_MOVE) onInterceptTouchEvent(e);
                return true;
            }
            track(e);
            float dx = e.getRawX() - x0;
            int next = current + (dx < 0 ? 1 : -1);
            boolean valid = next >= 0 && next < NAMES.length;
            if (a == MotionEvent.ACTION_MOVE) {
                if (valid) {
                    target = next;
                    t = Math.min(1f, Math.abs(dx) / getWidth());
                    place(current, target, t);
                } else {
                    target = current;
                    place(current, current, 0f);
                    get(current).setTranslationX(dx * 0.2f);
                }
            } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                drag = false;
                speed.computeCurrentVelocity(1000);
                float v = speed.getXVelocity() * (target > current ? -1f : 1f);
                float quick = getResources().getDisplayMetrics().density * 400f;
                if (target == current) {
                    get(current).animate().translationX(0f).setDuration(220).withEndAction(() -> settle(current)).start();
                    return true;
                }
                boolean go = a == MotionEvent.ACTION_UP && (v > quick || t > 0.35f && v > -quick);
                if (go) mark(target);
                run(current, target, t, go ? 1f : 0f, 180 + (long) (180 * (go ? 1f - t : t)));
            }
            return true;
        }
    }

    private void pick(String value) {
        StringBuilder next = new StringBuilder(value);
        int count = 1;
        for (String old : recent().split(" ")) {
            if (old.isEmpty() || old.equals(value) || count >= 32) continue;
            next.append(' ').append(old);
            count++;
        }
        prefs.edit().putString("emoji_recent", next.toString()).apply();
        pager.stale = true;
        listener.emoji(value);
    }

    private static final class DeleteIcon extends View {
        private final Skin skin;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        DeleteIcon(Context c, Skin skin) {
            super(c);
            this.skin = skin;
        }

        @Override
        protected void onDraw(Canvas c) {
            float u = getResources().getDisplayMetrics().density;
            float x = getWidth() / 2f, y = getHeight() / 2f;
            paint.setColor(skin.text);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.7f * 0.83f * u);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            path.reset();
            path.moveTo(x - 10f * u, y);
            path.lineTo(x - 5f * u, y - 7f * u);
            path.lineTo(x + 9f * u, y - 7f * u);
            path.lineTo(x + 9f * u, y + 7f * u);
            path.lineTo(x - 5f * u, y + 7f * u);
            path.close();
            c.drawPath(path, paint);
            float mid = x + 1.5f * u, arm = 3f * u;
            c.drawLine(mid - arm, y - arm, mid + arm, y + arm, paint);
            c.drawLine(mid + arm, y - arm, mid - arm, y + arm, paint);
        }
    }

    private static final class TabIcon extends View {
        private final int type;
        private final Skin skin;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        TabIcon(Context c, int type, Skin skin) {
            super(c);
            this.type = type;
            this.skin = skin;
        }

        @Override
        protected void onDraw(Canvas c) {
            float u = getResources().getDisplayMetrics().density;
            c.translate(getWidth() / 2f - 10f * u, getHeight() / 2f - 10f * u);
            c.scale(u * 0.83f, u * 0.83f);
            paint.setColor(isSelected() ? skin.onAccent : skin.text);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.7f);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            path.reset();
            switch (type) {
                case 0:
                    c.drawCircle(12, 12, 9, paint);
                    lines(12, 7, 12, 12, 16, 14);
                    break;
                case 1:
                    c.drawCircle(12, 12, 9, paint);
                    c.drawPoint(9, 10, paint);
                    c.drawPoint(15, 10, paint);
                    path.moveTo(8, 14);
                    path.quadTo(12, 19, 16, 14);
                    break;
                case 2:
                    lines(7, 13, 7, 7);
                    lines(10.5f, 11, 10.5f, 4);
                    lines(14, 11, 14, 4.5f);
                    lines(17.5f, 12, 17.5f, 7);
                    path.moveTo(17.5f, 12);
                    path.cubicTo(18, 23, 8, 23, 4, 13);
                    path.lineTo(7, 13);
                    break;
                case 3:
                    c.drawCircle(6, 10, 2, paint);
                    c.drawCircle(10, 6, 2, paint);
                    c.drawCircle(14, 6, 2, paint);
                    c.drawCircle(18, 10, 2, paint);
                    c.drawOval(7.5f, 12, 16.5f, 20, paint);
                    break;
                case 4:
                    lines(5, 8, 7, 20, 15, 20, 17, 8, 5, 8);
                    lines(11, 8, 13, 3, 17, 3);
                    break;
                case 5:
                    c.drawCircle(12, 12, 9, paint);
                    lines(12, 8, 16, 11, 14.5f, 15.5f, 9.5f, 15.5f, 8, 11, 12, 8, 12, 3);
                    break;
                case 6:
                    lines(3, 17, 3, 12, 6, 6, 18, 6, 21, 12, 21, 17, 3, 17);
                    lines(3, 12, 21, 12);
                    lines(6, 17, 6, 20);
                    lines(18, 17, 18, 20);
                    break;
                case 7:
                    c.drawCircle(12, 9, 6, paint);
                    lines(9.5f, 17, 14.5f, 17);
                    lines(10.5f, 20.5f, 13.5f, 20.5f);
                    break;
                case 8:
                    path.moveTo(12, 20);
                    path.cubicTo(-3, 11, 6, -1, 12, 8);
                    path.cubicTo(18, -1, 27, 11, 12, 20);
                    break;
                default:
                    lines(6, 21, 6, 4, 18, 4, 15, 9, 18, 14, 6, 14);
            }
            c.drawPath(path, paint);
        }

        private void lines(float... p) {
            path.moveTo(p[0], p[1]);
            for (int i = 2; i < p.length; i += 2) path.lineTo(p[i], p[i + 1]);
        }
    }
}
