package com.scboard;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class ClipPanel extends LinearLayout {
    interface Listener {
        void paste(ClipStore.Item item);
    }

    private static final ExecutorService WORKER = Executors.newFixedThreadPool(2);
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Skin s;
    private final ClipStore store;
    private final Listener listener;
    private final LinearLayout grid;
    private final Context ctx;
    private final IdentityHashMap<ClipStore.Item, View> cards = new IdentityHashMap<>();
    private final boolean motion;

    ClipPanel(Context c, Skin skin, ClipStore store, Listener l) {
        super(c);
        this.ctx = c;
        this.s = skin;
        this.store = store;
        this.listener = l;
        motion = c.getSharedPreferences("l", Context.MODE_PRIVATE).getBoolean("anim", true);
        setOrientation(VERTICAL);
        setPadding(Ui.dp(c, 10), Ui.dp(c, 2), Ui.dp(c, 10), Ui.dp(c, 4));

        LinearLayout head = new LinearLayout(c);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = Ui.text(c, s, "Clipboard", 22f, s.text);
        head.addView(title, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));
        TextView clear = Ui.chip(c, s, "Clear all", false);
        clear.setTextSize(13f);
        clear.setOnClickListener(v -> {
            store.clearUnpinned();
            if (!motion) {
                fill();
                return;
            }
            for (Map.Entry<ClipStore.Item, View> e : cards.entrySet()) if (!e.getKey().p) vanish(e.getValue());
            ui.postDelayed(this::fill, 170);
        });
        head.addView(clear, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
        addView(head, new LayoutParams(LayoutParams.MATCH_PARENT, Ui.dp(c, 44)));

        if (!ClipStore.allowed(c)) {
            TextView ask = Ui.chip(c, s, "Allow photos & videos", true);
            ask.setOnClickListener(v -> c.startActivity(new android.content.Intent(c, permissionactivity.class)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)));
            addView(ask, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
        }

        ScrollView sv = new ScrollView(c);
        sv.setVerticalScrollBarEnabled(false);
        sv.setOverScrollMode(OVER_SCROLL_NEVER);
        sv.setFillViewport(true);
        grid = new LinearLayout(c);
        grid.setOrientation(VERTICAL);
        grid.setClipChildren(false);
        sv.addView(grid, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        addView(sv, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));
        fill();
    }

    private void vanish(View v) {
        v.setEnabled(false);
        v.animate().setStartDelay(0).alpha(0f).scaleX(0.85f).scaleY(0.85f).setDuration(160).start();
    }

    void fill() {
        final IdentityHashMap<View, int[]> before = new IdentityHashMap<>();
        for (View v : cards.values()) {
            if (!v.isLaidOut() || !v.isEnabled()) continue;
            int[] at = new int[2];
            v.getLocationInWindow(at);
            before.put(v, at);
        }
        for (View v : cards.values()) {
            v.animate().cancel();
            v.setAlpha(1f);
            v.setScaleX(1f);
            v.setScaleY(1f);
            v.setTranslationX(0f);
            v.setTranslationY(0f);
            if (v.getParent() != null) ((ViewGroup) v.getParent()).removeView(v);
        }
        grid.removeAllViews();
        ArrayList<ClipStore.Item> all = store.list();
        ArrayList<ClipStore.Item> sorted = new ArrayList<>();
        for (ClipStore.Item it : all) if (it.p) sorted.add(it);
        for (ClipStore.Item it : all) if (!it.p) sorted.add(it);
        cards.keySet().retainAll(sorted);
        if (sorted.isEmpty()) {
            LinearLayout box = new LinearLayout(ctx);
            box.setOrientation(VERTICAL);
            box.setGravity(Gravity.CENTER);
            TextView a = Ui.text(ctx, s, "Nothing copied yet", 20f, s.text);
            a.setGravity(Gravity.CENTER);
            TextView b = Ui.text(ctx, s, "Copied text, photos and videos appear here", 14f, s.sub);
            b.setGravity(Gravity.CENTER);
            box.addView(a);
            box.addView(b);
            grid.addView(box, new LayoutParams(LayoutParams.MATCH_PARENT, Ui.dp(ctx, 140)));
            box.setAlpha(0f);
            box.animate().alpha(1f).setDuration(260).start();
            return;
        }
        LinearLayout row = null;
        for (int i = 0; i < sorted.size(); i++) {
            if (i % 2 == 0) {
                row = new LinearLayout(ctx);
                row.setOrientation(HORIZONTAL);
                row.setClipChildren(false);
                grid.addView(row, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
            }
            ClipStore.Item item = sorted.get(i);
            View card = cards.get(item);
            boolean fresh = card == null;
            if (fresh) {
                card = card(item);
                cards.put(item, card);
            }
            pinLook((Ui.IconButton) card.getTag(), item);
            LayoutParams lp = new LayoutParams(0, Ui.dp(ctx, 96), 1f);
            lp.setMargins(Ui.dp(ctx, 4), Ui.dp(ctx, 4), Ui.dp(ctx, 4), Ui.dp(ctx, 4));
            row.addView(card, lp);
            if (fresh && motion) {
                card.setAlpha(0f);
                card.setTranslationY(Ui.dp(ctx, 14));
                card.animate().alpha(1f).translationY(0f).setStartDelay(before.isEmpty() ? Math.min(i, 6) * 28L : 0L).setDuration(240).start();
            }
        }
        if (sorted.size() % 2 == 1) {
            View pad = new View(ctx);
            LayoutParams lp = new LayoutParams(0, Ui.dp(ctx, 96), 1f);
            lp.setMargins(Ui.dp(ctx, 4), Ui.dp(ctx, 4), Ui.dp(ctx, 4), Ui.dp(ctx, 4));
            row.addView(pad, lp);
        }
        if (motion && !before.isEmpty()) slide(before);
    }

    private void slide(final IdentityHashMap<View, int[]> before) {
        grid.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            public boolean onPreDraw() {
                grid.getViewTreeObserver().removeOnPreDrawListener(this);
                for (Map.Entry<View, int[]> e : before.entrySet()) {
                    View v = e.getKey();
                    if (v.getParent() == null) continue;
                    int[] now = new int[2];
                    v.getLocationInWindow(now);
                    v.setTranslationX(e.getValue()[0] - now[0]);
                    v.setTranslationY(e.getValue()[1] - now[1]);
                    v.animate().translationX(0f).translationY(0f).setStartDelay(0).setDuration(280).setInterpolator(new DecelerateInterpolator(2f)).start();
                }
                return true;
            }
        });
    }

    private void pinLook(Ui.IconButton pin, ClipStore.Item item) {
        boolean media = item.media();
        if (item.p) pin.style(s.mark, 0xFFFFFFFF, true);
        else pin.style(media ? 0x80000000 : Skin.alpha(s.text, 0.1f), media ? 0xFFFFFFFF : s.sub, false);
    }

    private View card(final ClipStore.Item item) {
        FrameLayout f = new FrameLayout(ctx);
        f.setBackground(Ui.card(ctx, s, 16));
        f.setClipToOutline(true);
        boolean media = item.media();
        if (media) {
            final ImageView iv = new ImageView(ctx);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setAlpha(0f);
            f.addView(iv, new FrameLayout.LayoutParams(-1, -1));
            final Spin wheel = new Spin(ctx, s);
            f.addView(wheel, new FrameLayout.LayoutParams(-1, -1));
            WORKER.execute(() -> {
                final Bitmap b = store.thumb(item);
                ui.post(() -> {
                    wheel.setVisibility(View.GONE);
                    if (b == null) return;
                    iv.setImageBitmap(b);
                    iv.animate().alpha(1f).setDuration(220).start();
                });
            });
            View scrim = new View(ctx);
            scrim.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x00000000, 0xAA000000}));
            f.addView(scrim, new FrameLayout.LayoutParams(-1, Ui.dp(ctx, 46), Gravity.BOTTOM));
            if (item.video()) {
                Ui.IconButton play = new Ui.IconButton(ctx, s, Icons.PLAY, 34);
                play.style(0x80000000, 0xFFFFFFFF, true);
                play.setClickable(false);
                play.setOnTouchListener(null);
                f.addView(play, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
            }
        } else {
            TextView tv = Ui.text(ctx, s, item.t == null ? "" : item.t, 14f, s.text);
            tv.setMaxLines(3);
            tv.setEllipsize(TextUtils.TruncateAt.END);
            tv.setLineSpacing(0f, 1.05f);
            tv.setPadding(Ui.dp(ctx, 12), Ui.dp(ctx, 10), Ui.dp(ctx, 12), Ui.dp(ctx, 34));
            f.addView(tv, new FrameLayout.LayoutParams(-1, -1));
        }
        LinearLayout tools = new LinearLayout(ctx);
        tools.setOrientation(HORIZONTAL);
        int bg = media ? 0x80000000 : Skin.alpha(s.text, 0.1f);
        int fg = media ? 0xFFFFFFFF : s.sub;
        Ui.IconButton pin = new Ui.IconButton(ctx, s, Icons.PIN, 28);
        f.setTag(pin);
        pin.setOnClickListener(v -> {
            store.toggle(item);
            fill();
        });
        Ui.IconButton del = new Ui.IconButton(ctx, s, Icons.TRASH, 28);
        del.style(bg, fg, false);
        del.setOnClickListener(v -> {
            if (!f.isEnabled()) return;
            store.remove(item);
            if (!motion) {
                fill();
                return;
            }
            vanish(f);
            ui.postDelayed(this::fill, 170);
        });
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-2, -2);
        bp.rightMargin = Ui.dp(ctx, 6);
        tools.addView(pin, bp);
        tools.addView(del, new LinearLayout.LayoutParams(-2, -2));
        FrameLayout.LayoutParams tp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END);
        tp.setMargins(0, 0, Ui.dp(ctx, 6), Ui.dp(ctx, 6));
        f.addView(tools, tp);
        f.setOnClickListener(v -> listener.paste(item));
        Ui.press(f);
        return f;
    }
}
