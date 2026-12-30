package com.scboard;

import android.view.View;
import android.content.Context;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.MotionEvent;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

final class TranslateBar extends LinearLayout {
    interface Listener {
        void source();

        void target();

        void swap();

        void changed();

        void focus();
    }

    final EditText box;
    private final TextView source, target;
    private final View swapper;
    private final Spin wheel;
    private int pending;

    TranslateBar(Context c, Skin s, String from, String to, Listener l) {
        super(c);
        setOrientation(VERTICAL);
        setPadding(Ui.dp(c, 16), Ui.dp(c, 10), Ui.dp(c, 16), Ui.dp(c, 2));

        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER);
        source = pill(c, s, from);
        source.setOnClickListener(v -> l.source());
        row.addView(source, new LayoutParams(0, Ui.dp(c, 38), 1f));

        View swap = new SwapIcon(c, s.text);
        swap.setContentDescription(L.t(getContext(), "Swap languages"));
        swapper = swap;
        swap.setBackground(Ui.card(c, s, 17));
        Ui.press(swap);
        swap.setOnClickListener(v -> l.swap());
        LayoutParams sp = new LayoutParams(Ui.dp(c, 34), Ui.dp(c, 34));
        sp.setMargins(Ui.dp(c, 8), 0, Ui.dp(c, 8), 0);
        row.addView(swap, sp);

        target = pill(c, s, to);
        target.setOnClickListener(v -> l.target());
        row.addView(target, new LayoutParams(0, Ui.dp(c, 38), 1f));
        addView(row, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        box = new EditText(c);
        box.setTypeface(Fonts.get(c));
        box.setHint(L.t(box.getContext(), "Type here to translate"));
        box.setHintTextColor(s.sub);
        box.setTextColor(s.text);
        box.setTextSize(16f);
        box.setGravity(Gravity.CENTER);
        box.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        box.setMaxLines(3);
        box.setShowSoftInputOnFocus(false);
        box.setBackground(Ui.card(c, s, 22));
        box.setPadding(Ui.dp(c, 16), Ui.dp(c, 10), Ui.dp(c, 16), Ui.dp(c, 10));
        box.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_UP) l.focus();
            return false;
        });
        box.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence t, int start, int count, int after) {
            }

            public void onTextChanged(CharSequence t, int start, int before, int count) {
            }

            public void afterTextChanged(Editable e) {
                l.changed();
            }
        });
        LayoutParams bp = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        bp.topMargin = Ui.dp(c, 8);
        addView(box, bp);

        LinearLayout note = new LinearLayout(c);
        note.setGravity(Gravity.CENTER);
        TextView mark = Ui.text(c, s, "i", 9f, s.sub);
        mark.setGravity(Gravity.CENTER);
        mark.setIncludeFontPadding(false);
        mark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        android.graphics.drawable.GradientDrawable ring = new android.graphics.drawable.GradientDrawable();
        ring.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        ring.setStroke(Ui.dp(c, 1), s.sub);
        mark.setBackground(ring);
        note.addView(mark, new LayoutParams(Ui.dp(c, 13), Ui.dp(c, 13)));
        TextView warn = Ui.text(c, s, L.t(c, "Translation may be wrong, please check again"), 11f, s.sub);
        LayoutParams wp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        wp.leftMargin = Ui.dp(c, 5);
        note.addView(warn, wp);
        wheel = new Spin(c, s);
        wheel.setVisibility(View.INVISIBLE);
        LayoutParams lp = new LayoutParams(Ui.dp(c, 16), Ui.dp(c, 16));
        lp.leftMargin = Ui.dp(c, 8);
        note.addView(wheel, lp);
        LayoutParams np = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        np.topMargin = Ui.dp(c, 4);
        addView(note, np);
        box.requestFocus();
    }

    void working(boolean on) {
        pending = Math.max(0, pending + (on ? 1 : -1));
        wheel.setVisibility(pending > 0 ? View.VISIBLE : View.INVISIBLE);
    }

    void from(String name) {
        final String label = name + "  \u25be";
        source.animate().cancel();
        if (label.contentEquals(source.getText())) {
            source.setAlpha(1f);
            return;
        }
        source.animate().alpha(0f).setDuration(140).withEndAction(() -> {
            source.setText(label);
            source.animate().alpha(1f).setDuration(220).start();
        }).start();
    }

    void active(boolean on) {
        box.setCursorVisible(on);
        box.setAlpha(on ? 1f : 0.6f);
    }

    void swapped(final String from, final String to) {
        final float shift = Ui.dp(getContext(), 28);
        source.animate().cancel();
        target.animate().cancel();
        swapper.animate().cancel();
        turns++;
        swapper.animate().rotation(turns * 180f).setDuration(420).setInterpolator(new android.view.animation.PathInterpolator(0.2f, 0f, 0f, 1f)).start();
        slideOut(source, shift);
        slideOut(target, -shift).withEndAction(() -> {
            source.setText(from + "  \u25be");
            target.setText(to + "  \u25be");
            slideIn(source);
            slideIn(target);
        });
    }

    private android.view.ViewPropertyAnimator slideOut(View v, float x) {
        android.view.ViewPropertyAnimator a = v.animate().translationX(x).alpha(0f).setDuration(140).setInterpolator(new android.view.animation.AccelerateInterpolator(1.4f));
        return a;
    }

    private void slideIn(View v) {
        v.animate().withEndAction(null).translationX(0f).alpha(1f).setDuration(260).setInterpolator(new android.view.animation.DecelerateInterpolator(2f)).start();
    }

    void names(String from, String to) {
        source.animate().cancel();
        target.animate().cancel();
        source.setAlpha(1f);
        target.setAlpha(1f);
        source.setTranslationX(0f);
        target.setTranslationX(0f);
        source.setText(from + "  \u25be");
        target.setText(to + "  \u25be");
    }

    private int turns;

    private static final class SwapIcon extends View {
        private final android.graphics.Paint ink = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Path arrows = new android.graphics.Path();

        SwapIcon(Context c, int color) {
            super(c);
            ink.setColor(color);
            ink.setStyle(android.graphics.Paint.Style.STROKE);
            ink.setStrokeCap(android.graphics.Paint.Cap.ROUND);
            ink.setStrokeJoin(android.graphics.Paint.Join.ROUND);
        }

        @Override
        protected void onDraw(android.graphics.Canvas c) {
            float u = Math.min(getWidth(), getHeight()) / 34f;
            float x = getWidth() / 2f, y = getHeight() / 2f;
            ink.setStrokeWidth(u * 1.6f);
            arrows.rewind();
            arrows.moveTo(x - 6f * u, y - 3f * u);
            arrows.lineTo(x + 6f * u, y - 3f * u);
            arrows.moveTo(x + 3f * u, y - 6f * u);
            arrows.lineTo(x + 6f * u, y - 3f * u);
            arrows.lineTo(x + 3f * u, y);
            arrows.moveTo(x + 6f * u, y + 3f * u);
            arrows.lineTo(x - 6f * u, y + 3f * u);
            arrows.moveTo(x - 3f * u, y);
            arrows.lineTo(x - 6f * u, y + 3f * u);
            arrows.lineTo(x - 3f * u, y + 6f * u);
            c.drawPath(arrows, ink);
        }
    }

    private TextView pill(Context c, Skin s, String name) {
        TextView v = Ui.text(c, s, name + "  \u25be", 14f, s.text);
        v.setGravity(Gravity.CENTER);
        v.setSingleLine(true);
        v.setPadding(Ui.dp(c, 10), 0, Ui.dp(c, 10), 0);
        v.setBackground(Ui.card(c, s, 19));
        Ui.press(v);
        return v;
    }
}
