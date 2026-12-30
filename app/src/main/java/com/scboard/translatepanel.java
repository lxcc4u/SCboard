package com.scboard;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.ColorDrawable;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.MotionEvent;
import android.widget.EditText;
import java.util.Locale;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import java.util.ArrayList;

final class TranslatePanel extends LinearLayout {
    interface Listener {
        void pick(boolean source, String code);

        void search(EditText field);

        void found();
    }

    private final Context ctx;
    private final Skin s;
    private String from, to, current;
    private boolean source;
    private final TextView pill;
    private final BaseAdapter adapter;
    private final Listener listener;
    private final ArrayList<Translator.Lang> items = new ArrayList<>();

    TranslatePanel(Context c, Skin skin, String from, String to, String[] recent, boolean source, Listener l) {
        super(c);
        this.ctx = c;
        this.s = skin;
        this.from = from;
        this.to = to;
        this.source = source;
        this.listener = l;
        setOrientation(VERTICAL);
        setPadding(Ui.dp(c, 12), Ui.dp(c, 4), Ui.dp(c, 6), Ui.dp(c, 4));

        LinearLayout head = new LinearLayout(c);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(Ui.text(c, s, source ? "From" : "To", 21f, s.text), new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));
        pill = Ui.text(c, s, "", 13f, s.text);
        pill.setSingleLine(true);
        pill.setPadding(Ui.dp(c, 12), Ui.dp(c, 7), Ui.dp(c, 12), Ui.dp(c, 7));
        if (source) {
            Ui.press(pill);
            pill.setOnClickListener(v -> choose("auto"));
        }
        LayoutParams pp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        pp.rightMargin = Ui.dp(c, 6);
        head.addView(pill, pp);
        addView(head, new LayoutParams(LayoutParams.MATCH_PARENT, Ui.dp(c, 42)));

        final EditText field = new EditText(c);
        field.setTypeface(Fonts.get(c));
        setOnClickListener(v -> {
            field.setText("");
            listener.found();
        });
        field.setHint(L.t(c, "Search language"));
        field.setSingleLine(true);
        Drawable glass = new Drawable() {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

            public void draw(Canvas canvas) {
                paint.setColor(s.sub);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(Ui.dp(ctx, 2));
                Icons.draw(canvas, Icons.SEARCH, getBounds().exactCenterX(), getBounds().exactCenterY(), getBounds().width() * 0.45f, paint, false);
            }

            public void setAlpha(int alpha) {
                paint.setAlpha(alpha);
            }

            public void setColorFilter(ColorFilter filter) {
                paint.setColorFilter(filter);
            }

            public int getOpacity() {
                return PixelFormat.TRANSLUCENT;
            }
        };
        glass.setBounds(0, 0, Ui.dp(c, 18), Ui.dp(c, 18));
        field.setCompoundDrawablesRelative(glass, null, null, null);
        field.setCompoundDrawablePadding(Ui.dp(c, 10));
        field.setTextSize(15f);
        field.setTextColor(s.text);
        field.setHintTextColor(s.sub);
        field.setShowSoftInputOnFocus(false);
        field.setPadding(Ui.dp(c, 14), 0, Ui.dp(c, 14), 0);
        field.setBackground(Ui.card(c, s, 18));
        field.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_UP) listener.search(field);
            return false;
        });
        LayoutParams fp = new LayoutParams(LayoutParams.MATCH_PARENT, Ui.dp(c, 40));
        fp.rightMargin = Ui.dp(c, 6);
        fp.bottomMargin = Ui.dp(c, 6);
        addView(field, fp);

        ArrayList<Translator.Lang> all = Translator.languages();
        for (String code : recent) for (Translator.Lang lang : all) if (lang.code.equals(code) && !items.contains(lang)) items.add(lang);
        for (Translator.Lang lang : all) if (!items.contains(lang)) items.add(lang);

        final ListView list = new ListView(c);
        list.setDivider(new ColorDrawable(Color.TRANSPARENT));
        list.setSelector(new ColorDrawable(Color.TRANSPARENT));
        list.setCacheColorHint(Color.TRANSPARENT);
        list.setDividerHeight(Ui.dp(c, 4));
        list.setVerticalScrollBarEnabled(false);
        list.setOverScrollMode(OVER_SCROLL_NEVER);
        adapter = new BaseAdapter() {
            public int getCount() {
                return items.size();
            }

            public Object getItem(int i) {
                return items.get(i);
            }

            public long getItemId(int i) {
                return i;
            }

            public View getView(int i, View old, ViewGroup parent) {
                Row row = old instanceof Row ? (Row) old : new Row(ctx);
                row.bind(items.get(i));
                return row;
            }
        };
        list.setAdapter(adapter);
        final ArrayList<Translator.Lang> ordered = new ArrayList<>(items);
        field.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence t, int a, int b, int n) {
            }

            public void onTextChanged(CharSequence t, int a, int b, int n) {
            }

            public void afterTextChanged(Editable t) {
                String q = t.toString().trim().toLowerCase(Locale.ROOT);
                items.clear();
                for (Translator.Lang lang : ordered)
                    if (lang.name.toLowerCase(Locale.ROOT).contains(q)) items.add(lang);
                adapter.notifyDataSetChanged();
                list.setSelection(0);
            }
        });
        list.setOnItemClickListener((a, v, i, id) -> {
            String code = items.get(i).code;
            choose(code);
            field.setText("");
            listener.found();
            center(list, code, 300);
        });

        addView(list, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));
        refresh();
        center(list, current, 180);
    }

    private void center(final ListView list, final String code, int delay) {
        list.postDelayed(() -> {
            for (int i = 0; i < items.size(); i++) {
                if (!items.get(i).code.equals(code)) continue;
                list.smoothScrollToPositionFromTop(i, Math.max(0, (list.getHeight() - Ui.dp(ctx, 46)) / 2), 420);
                return;
            }
        }, delay);
    }

    private void choose(String code) {
        if (source) from = code;
        else to = code;
        listener.pick(source, code);
        refresh();
    }

    private void refresh() {
        current = source ? from : to;
        pill.setText(source ? Translator.nameOf("auto") : Translator.nameOf(current));
        boolean auto = source && current.equals("auto");
        pill.setTextColor(auto ? s.onAccent : s.text);
        pill.setBackground(auto ? Ui.picked(ctx, s, 18) : Ui.solid(ctx, Skin.alpha(s.mark, 0.18f), 18));
        adapter.notifyDataSetChanged();
    }

    private final class Row extends LinearLayout {
        private final TextView name;

        Row(Context c) {
            super(c);
            setGravity(Gravity.CENTER_VERTICAL);
            setPadding(Ui.dp(c, 10), 0, Ui.dp(c, 10), 0);
            setLayoutParams(new AbsListView.LayoutParams(AbsListView.LayoutParams.MATCH_PARENT, Ui.dp(c, 46)));
            name = Ui.text(c, s, "", 16f, s.text);
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            addView(name, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));
        }

        void bind(Translator.Lang lang) {
            boolean on = lang.code.equals(current);
            name.setText(lang.name);
            name.setTextColor(on ? s.onAccent : s.text);
            setBackground(on ? Ui.picked(ctx, s, 12) : Ui.card(ctx, s, 12));
        }
    }
}
