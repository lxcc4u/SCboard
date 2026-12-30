package com.scboard;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

public class boardview extends View {
    static final int K_CHAR = 0, K_SHIFT = 1, K_DEL = 2, K_SPACE = 3, K_ENTER = 4, K_PAGE = 5, K_LANG = 6;
    static final int T_TRANSLATE = 0, T_LANG = 1, T_CLIP = 2, T_LOOK = 3, T_SETTINGS = 4, T_EMOJI = 5, T_HAND = 6, T_FLOAT = 7;
    private static final int[] TOOLS = {T_EMOJI, T_HAND, T_FLOAT, T_TRANSLATE, T_LANG, T_CLIP, T_LOOK, T_SETTINGS};

    interface Host {
        void type(String s);

        void space();

        void backspace();

        boolean canDelete();

        void enter();

        void cursor(int dir);

        void pick(String word);

        void tool(int id);

        void tick(int kind);

        void hide();

        void closeMenu();
    }

    private static final HashMap<String, String> ALTS = new HashMap<>();

    static {
        String[] ja = {"かが","きぎ","くぐ","けげ","こご","さざ","しじ","すず","せぜ","そぞ","ただ","ちぢ","つづっ","てで","とど","はばぱ","ひびぴ","ふぶぷ","へべぺ","ほぼぽ","やゃ","ゆゅ","よょ","あぁ","いぃ","うぅゔ","えぇ","おぉ","ー、。","е ё","ь ъ"};
        for (String s : ja) alt(s.substring(0, 1), s.substring(1).trim());
        alt("a", "àáâäæãåā");
        alt("e", "èéêëēėę");
        alt("i", "îïíīįì");
        alt("o", "ôöòóœøōõ");
        alt("u", "ûüùúū");
        alt("c", "çćč");
        alt("n", "ñń");
        alt("s", "śšß");
        alt("z", "žźż");
        alt("y", "ÿý");
        alt("l", "ł");
        alt("d", "ð");
        alt("g", "ğ");
        alt(".", "?!:;-_…");
        alt(",", ";:'\"-،؛");
        alt("?", "¿؟");
        alt("!", "¡");
        alt("-", "–—_");
        alt("$", "€£¥¢");
        alt("'", "‘’‚");
        alt("\"", "“”„");
        alt("0", "°");
        alt("=", "≠≈");
        alt("%", "‰");
        alt("+", "±");
        alt("/", "\\");
        alt("ا", "أإآ");
        alt("ي", "ئى");
        alt("و", "ؤ");
        alt("ه", "ة");
        alt("ك", "گ");
        alt("ب", "پ");
        alt("ج", "چ");
        alt("ف", "ڤ");
    }

    private static void alt(String k, String v) {
        ALTS.put(k, v);
    }

    private static String[] split(String s) {
        String[] out = new String[s.length()];
        for (int i = 0; i < s.length(); i++) out[i] = String.valueOf(s.charAt(i));
        return out;
    }

    private static final class Key {
        String low, up, hint;
        String[] alts;
        int kind, target;
        float w;
        boolean fn, num;
        final RectF r = new RectF(), cell = new RectF();
        float press, pressT, tx, ty;
    }

    private static final class Row {
        final Key[] keys;
        final float padL, padR;

        Row(ArrayList<Key> list, float padL, float padR) {
            this.keys = list.toArray(new Key[0]);
            this.padL = padL;
            this.padR = padR;
        }
    }

    private static final class Pop {
        boolean live;
        Key key;
        float pos, vel, tgt;
        final Path path = new Path();
        final RectF b = new RectF();
        String text = "";
    }

    private final class Ptr {
        int id = -1;
        boolean down;
        Key key;
        Pop pop;
        int mode, barIdx, reps;
        float sx, sy, curX;
        final Runnable longPress = new Runnable() {
            public void run() {
                onLong(Ptr.this);
            }
        };
        final Runnable repeat = new Runnable() {
            public void run() {
                onRepeat(Ptr.this);
            }
        };
    }

    private final Host host;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final float d;
    private final ArrayList<Row> rows = new ArrayList<>();
    private final Ptr[] ptrs = new Ptr[10];
    private final Pop[] pops = new Pop[4];
    private final String[] sug = new String[5];
    private final String[] sugShown = new String[5];
    private final float[] barPress = new float[24];
    private final float[] barPressT = new float[24];

    private Skin skin;
    private final android.graphics.Picture oldKeys = new android.graphics.Picture();
    private long slideAt;
    private int slideDir;
    private GlassDrawable glass;
    private int page, shift, heightPref = 1;
    private long lastShift;
    private boolean numRow, animOn = true, previewOn = true;
    private String langCode = "EN";
    private int enterIcon = Icons.ENTER;

    private float barH, leftW, rightW, padTop, padBot, rowH, gx, gy, rad;
    private float letterSize, fnSize, sugSize, toolSize, numSize, hintSize;
    private float sugScale = 1.15f;
    private float offLow, offUp, offFn, offSug, offTool, offNum;

    private boolean toolOpen, panelMode, cursorMode, busy;
    private float toolT, toolTT, keysA = 1f, keysAT = 1f, cursorFade, cursorT, enterP = 1f, sugFade = 1f;
    private float statusA, statusT;
    private String statusMsg, statusAct;
    private Runnable statusRun;
    private long statusUntil;

    private final Paint keyP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fnP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hintP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sugP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint toolP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint popP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint numP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iconP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shadowP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rimP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint overP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint specP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint flat = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint popFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint popRim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint divP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix specM = new Matrix();
    private final Rect tb = new Rect();
    private final Path neck = new Path();
    private final Path tmpPath = new Path();
    private final RectF tmpR = new RectF();
    private RadialGradient specSh;
    private LinearGradient[] keySh = new LinearGradient[0], fnSh = new LinearGradient[0], accSh = new LinearGradient[0], rimSh = new LinearGradient[0], glossSh = new LinearGradient[0];
    private LinearGradient capSh, capRimSh;
    private long lastFrame;

    private boolean altLive;
    private float altA, altT;
    private Key altKey;
    private String[] altChars = new String[0];
    private int altSel;
    private final RectF altR = new RectF();
    private final Path altPath = new Path();
    private float altCw;

    public boardview(Context c, Host host) {
        super(c);
        this.host = host;
        this.d = c.getResources().getDisplayMetrics().density;
        for (int i = 0; i < ptrs.length; i++) ptrs[i] = new Ptr();
        for (int i = 0; i < pops.length; i++) pops[i] = new Pop();
        fillP.setStyle(Paint.Style.FILL);
        shadowP.setStyle(Paint.Style.FILL);
        rimP.setStyle(Paint.Style.STROKE);
        rimP.setStrokeWidth(Math.max(1f, d * 1.3f));
        popRim.setStyle(Paint.Style.STROKE);
        popRim.setStrokeWidth(Math.max(1f, d));
        iconP.setStyle(Paint.Style.STROKE);
        iconP.setStrokeCap(Paint.Cap.ROUND);
        iconP.setStrokeJoin(Paint.Join.ROUND);
        iconP.setStrokeWidth(d * 1.8f);
        divP.setStrokeWidth(Math.max(1f, d * 0.8f));
        specSh = new RadialGradient(0f, 0f, 1f, 0x00FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP);
        setWillNotDraw(false);
        setLayerType(LAYER_TYPE_NONE, null);
        toolOpen = menuSaved();
        toolT = toolTT = toolOpen ? 1f : 0f;
    }

    void setGlass(GlassDrawable g) {
        glass = g;
    }

    void setSkin(Skin s) {
        skin = s;
        specSh = new RadialGradient(0f, 0f, 1f, 0x00FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP);
        for (Paint p : new Paint[]{keyP, fnP, hintP, sugP, toolP, popP, numP}) {
            p.setTypeface(Fonts.get(getContext()));
            p.setFakeBoldText(p != hintP);
            p.setTextAlign(Paint.Align.CENTER);
        }
        hintP.setTextAlign(Paint.Align.RIGHT);
        if (rows.isEmpty()) rebuild();
        layoutKeys();
        setSnow(snow);
        invalidate();
    }

    void setNumRow(boolean on) {
        if (numRow == on) return;
        numRow = on;
        rebuild();
        requestLayout();
        layoutKeys();
        invalidate();
    }

    private boolean compact;

    private float scale() {
        float wanted = compact ? 0.84f : 1f;
        float room = getResources().getDisplayMetrics().heightPixels * 0.62f - d * 73f;
        return Math.min(wanted, room / Math.max(1f, baseRows() * rowPx()));
    }

    void setCompact(boolean on) {
        compact = on;
        requestLayout();
        layoutKeys();
    }

    void setHeightPref(int h) {
        heightPref = Math.max(0, Math.min(2, h));
        requestLayout();
        layoutKeys();
        invalidate();
    }

    void setAnim(boolean on) {
        animOn = on;
        if (!on) enterP = 1f;
    }

    private boolean liquid = true, popGlass = true;
    private SnowLayer snowLayer;
    private boolean snow;

    void setSnowLayer(SnowLayer layer) {
        snowLayer = layer;
        layer.remember();
    }

    void holdSnow(boolean on) {
        if (snowLayer != null) snowLayer.hold(on);
    }

    private android.content.SharedPreferences snowStore() {
        return getContext().getSharedPreferences("l", Context.MODE_PRIVATE);
    }

    void setSnow(boolean on) {
        snow = on;
        if (snowLayer != null) snowLayer.set(on, skin == null || skin.dark);
    }

    void setPopGlass(boolean on) {
        popGlass = on;
        invalidate();
    }

    void setLiquid(boolean on) {
        liquid = on;
        invalidate();
    }

    void setPreview(boolean on) {
        previewOn = on;
    }

    void setLang(String code) {
        langCode = code.toUpperCase();
        invalidate();
    }

    void setEnterIcon(int icon) {
        enterIcon = icon;
        invalidate();
    }

    int getShift() {
        return shift;
    }

    void setShift(int s) {
        if (shift == s) return;
        shift = s;
        invalidate();
    }

    void setPage(int p) {
        if (page == p && !rows.isEmpty()) return;
        releaseAll();
        startSlide(p > page ? 1 : -1);
        page = p;
        rebuild();
        layoutKeys();
        wake();
    }

    static final int PAGE_PAD = 3;
    private int pad;

    void setPad(int kind) {
        if (pad == kind) return;
        pad = kind;
        rows.clear();
        rebuild();
        if (getWidth() > 0) layoutKeys();
        invalidate();
    }

    private Key side(String s) {
        Key k = ch(s, 0.8f);
        k.fn = true;
        return k;
    }

    private Row padRow(String digits, Key last) {
        ArrayList<Key> l = new ArrayList<>();
        chars(l, digits, false);
        l.add(last);
        return new Row(l, 0, 0);
    }

    private void buildPad() {
        boolean phone = pad == 2, date = pad == 3;
        if (numRow) rows.add(padRow("+*#", side("/")));
        rows.add(padRow("123", side(date ? "/" : "-")));
        rows.add(padRow("456", side(phone ? "+" : date ? ":" : ",")));
        rows.add(padRow("789", fn("", K_DEL, 0.8f)));
        ArrayList<Key> l = new ArrayList<>();
        Key abc = fn("ABC", K_PAGE, 1f);
        abc.target = 0;
        l.add(abc);
        l.add(ch("0", 1f));
        l.add(ch(phone ? "#" : ".", 1f));
        l.add(fn("", K_ENTER, 0.8f));
        rows.add(new Row(l, 0, 0));
    }

    void jumpPage(int p) {
        slideDir = 0;
        if (page == p && !rows.isEmpty()) return;
        releaseAll();
        page = p;
        rebuild();
        layoutKeys();
        wake();
    }

    private void startSlide(int dir) {
        slideDir = 0;
        if (!animOn || skin == null || rows.isEmpty() || rowH <= 0f || getWidth() <= 0 || getHeight() <= 0) return;
        float entering = enterP, visible = keysA;
        enterP = 1f;
        keysA = 1f;
        drawKeys(oldKeys.beginRecording(getWidth(), getHeight()));
        oldKeys.endRecording();
        enterP = entering;
        keysA = visible;
        slideDir = dir;
        slideAt = SystemClock.uptimeMillis();
    }

    int getPage() {
        return page;
    }

    private int sugN = 4, hold = 360;
    private String kb = "en";
    private String[] kbs = {"en", "id", "fr", "es", "ja", "ru", "zh", "ar"};

    private boolean menuBar = true, closeArrow = true;

    void loadPrefs() {
        android.content.SharedPreferences p = getContext().getSharedPreferences("l", Context.MODE_PRIVATE);
        menuBar = p.getBoolean("menubar", true);
        closeArrow = p.getBoolean("closearrow", true);
        sugN = p.getInt("sugn", 4);
        hold = p.getInt("hold", 360);
        sugScale = p.getInt("sugsize", 115) / 100f;
        StringBuilder on = new StringBuilder();
        for (String c : new String[]{"en", "id", "fr", "es", "ja", "ru", "zh", "ar"}) if (p.getBoolean("kb_" + c, true)) on.append(c).append(' ');
        kbs = on.length() == 0 ? new String[]{"en"} : on.toString().trim().split(" ");
        kb = p.getString("kb_now", "en");
        if (!java.util.Arrays.asList(kbs).contains(kb)) kb = kbs[0];
        rebuild();
        if (getWidth() > 0) layoutKeys();
        requestLayout();
        invalidate();
    }

    String[] keyboards() {
        return kbs.clone();
    }

    String keyboard() {
        return kb;
    }

    void setKeyboard(String code) {
        if (code.equals(kb)) return;
        java.util.List<String> order = java.util.Arrays.asList(kbs);
        int dir = order.indexOf(code) > order.indexOf(kb) ? 1 : -1;
        releaseAll();
        startSlide(dir);
        kb = code;
        getContext().getSharedPreferences("l", Context.MODE_PRIVATE).edit().putString("kb_now", kb).apply();
        shift = 0;
        rebuild();
        layoutKeys();
        requestLayout();
        invalidate();
    }

    private String clip;

    private float solid = 1f;
    private float toolScroll, toolStartX, toolStartScroll;
    private float toolLastX, toolSpeed;
    private long toolLastTime;
    private boolean toolDrag;
    private final android.widget.OverScroller toolFling = new android.widget.OverScroller(getContext());

    private float toolMax() {
        return Math.max(0f, toolWidth() * TOOLS.length - (getWidth() - rightW - leftW));
    }

    @Override
    public void computeScroll() {
        if (toolFling.computeScrollOffset()) {
            toolScroll = toolFling.getCurrX();
            postInvalidateOnAnimation();
        }
    }

    private float toolWidth() {
        return (getWidth() - rightW - leftW) / 5.2f;
    }

    private boolean sticky;

    void setSticky(boolean on) {
        sticky = on;
        toolOpen = !on && menuSaved();
        toolTT = toolOpen ? 1f : 0f;
        wake();
    }

    void settle() {
        enterP = 1f;
        sugFade = 1f;
        toolT = toolTT;
        keysA = keysAT;
        slideDir = 0;
        invalidate();
    }

    boolean repeating() {
        for (Ptr p : ptrs) if (p != null && p.down && p.reps > 0) return true;
        return false;
    }

    void finishEnter() {
        enterP = 1f;
        invalidate();
    }

    void setSolid(float value) {
        solid = value;
        wake();
    }

    private android.graphics.Bitmap clipThumb;
    private final android.graphics.Rect thumbSrc = new android.graphics.Rect();
    private final android.graphics.Path thumbClip = new android.graphics.Path();

    void setClip(String value, android.graphics.Bitmap thumb) {
        if (thumb == clipThumb && (value == null ? clip == null : value.equals(clip))) return;
        clip = value;
        clipThumb = thumb;
        wake();
    }

    private void drawClip(Canvas c, float left, float right, float top, float bottom, float a) {
        float press = 0f;
        for (int i = 1; i <= 5; i++) press = Math.max(press, barPress[i]);
        sugP.setTextSize(sugSize * 0.9f);
        float icon = clipThumb != null ? d * 40f : d * 22f;
        float room = right - left - icon - d * 40f;
        String text = clip;
        if (sugP.measureText(text) > room) {
            int n = sugP.breakText(text, true, room - sugP.measureText("…"), null);
            text = text.substring(0, Math.max(1, n)) + "…";
        }
        float total = icon + sugP.measureText(text);
        float mid = (left + right) / 2f, cy = (top + bottom) / 2f;
        if (press > 0.01f) {
            flat.setColor(skin.dark ? 0xFFFFFFFF : skin.text);
            flat.setAlpha((int) (40 * press * a));
            c.drawRect(mid - total / 2f - d * 8f, top + d * 3f, mid + total / 2f + d * 8f, bottom - d * 3f, flat);
        }
        if (clipThumb != null) {
            float x = mid - total / 2f, half = (bottom - top) / 2f - d * 2f;
            tmpR.set(x, cy - half, x + d * 32f, cy + half);
            int bw = clipThumb.getWidth(), bh = clipThumb.getHeight();
            float scale = Math.max(tmpR.width() / bw, tmpR.height() / bh);
            int sw = (int) (tmpR.width() / scale), sh = (int) (tmpR.height() / scale);
            thumbSrc.set((bw - sw) / 2, (bh - sh) / 2, (bw + sw) / 2, (bh + sh) / 2);
            thumbClip.reset();
            thumbClip.addRoundRect(tmpR, d * 6f, d * 6f, android.graphics.Path.Direction.CW);
            c.save();
            c.clipPath(thumbClip);
            iconP.setAlpha((int) (255 * a));
            c.drawBitmap(clipThumb, thumbSrc, tmpR, iconP);
            c.restore();
        } else {
            iconP.setColor(skin.text);
            iconP.setAlpha((int) (255 * a));
            Icons.draw(c, Icons.CLIP, mid - total / 2f + d * 7f, cy, d * 6.5f, iconP, false);
        }
        iconP.setAlpha(255);
        sugP.setColor(skin.text);
        sugP.setAlpha((int) (255 * a));
        c.drawText(text, mid + icon / 2f, cy + offSug, sugP);
    }

    void setSuggestions(List<String> list) {
        String[] n = new String[5];
        int[] slot = sugN == 5 ? new int[]{2, 1, 3, 0, 4} : new int[]{1, 0, 2, 3};
        if (list != null) for (int i = 0; i < Math.min(sugN, list.size()); i++) n[slot[i]] = list.get(i);
        boolean changed = false, had = false;
        for (int i = 0; i < 5; i++) {
            String a = n[i], b = sug[i];
            if (b != null) had = true;
            if (a == null ? b != null : !a.equals(b)) changed = true;
            sug[i] = a;
        }
        if (!changed) return;
        fitSug();
        if (animOn && !had) sugFade = 0.35f;
        wake();
    }

    void showStatus(String msg, String action, Runnable run, long ms, boolean busyDots) {
        statusMsg = msg;
        statusAct = action;
        statusRun = run;
        busy = busyDots;
        statusUntil = ms > 0 ? SystemClock.uptimeMillis() + ms : 0;
        statusT = 1f;
        wake();
    }

    void clearStatus() {
        statusT = 0f;
        busy = false;
        statusRun = null;
        wake();
    }

    void setPanelMode(boolean on) {
        panelMode = on;
        keysAT = on ? 0f : 1f;
        if (on) {
            releaseAll();
            for (Pop q : pops) {
                q.live = false;
                q.pos = 0f;
            }
            altLive = false;
            altA = altT = 0f;
        }
        wake();
    }

    void force(boolean on) {
        boolean want = !on && !sticky && menuSaved();
        if (toolOpen == want) return;
        toolOpen = want;
        toolTT = want ? 1f : 0f;
        wake();
    }

    void closeTools() {
        toolOpen = !sticky && menuSaved();
        toolT = toolTT = toolOpen ? 1f : 0f;
        wake();
    }

    private boolean menuSaved() {
        return getContext().getSharedPreferences("l", Context.MODE_PRIVATE).getBoolean("menu", false);
    }

    void playEnter() {
        if (animOn) enterP = 0f;
        wake();
    }

    int leftPx() {
        return (int) leftW;
    }

    int rightPx() {
        return (int) rightW;
    }

    int barPx() {
        return menuBar ? (int) (d * 52f) : 0;
    }

    float sizeScale() {
        return Math.max(0.85f, Math.min(1.4f, rowPx() * scale() / (d * 58f)));
    }

    private float topGap() {
        return d * (menuBar ? 7f : 12f);
    }

    private float bottomGap() {
        return d * (menuBar ? 14f : 2f);
    }

    private float footH() {
        return menuBar ? 0f : d * 48f * Math.max(1f, Math.min(1.25f, sizeScale()));
    }

    private int baseRows() {
        return numRow ? 5 : 4;
    }

    int totalPx() {
        return (int) (barPx() + topGap() + baseRows() * rowPx() * scale() + bottomGap() + footH());
    }

    private static float tall(int v) {
        return v <= 50 ? 0.75f + v / 200f : 1f + (v - 50) / 62.5f;
    }

    private float rowPx() {
        float base = d * 55f * tall(snowStore().getInt("hscale", new int[]{25, 54, 57}[heightPref]));
        int sh = getResources().getDisplayMetrics().heightPixels;
        float max = (sh * 0.56f - d * 73f) / baseRows();
        return Math.max(d * 30f, Math.min(base, max));
    }

    void releaseAll() {
        for (Ptr p : ptrs) {
            if (p.down) finish(p, true);
        }
        cursorMode = false;
        cursorT = 0f;
        altT = 0f;
        for (Pop q : pops) q.tgt = 0f;
        for (float[] a : new float[][]{barPressT}) for (int i = 0; i < a.length; i++) a[i] = 0f;
        for (Row r : rows) for (Key k : r.keys) k.pressT = 0f;
    }

    private void wake() {
        invalidate();
    }

    private Key ch(String s, float w) {
        Key k = new Key();
        k.low = s;
        k.up = s.toUpperCase();
        k.kind = K_CHAR;
        k.w = w;
        String a = ALTS.get(s);
        if (a != null) k.alts = split(a);
        return k;
    }

    private Key fn(String label, int kind, float w) {
        Key k = new Key();
        k.low = label;
        k.up = label;
        k.kind = kind;
        k.w = w;
        k.fn = true;
        return k;
    }

    private void chars(ArrayList<Key> list, String s, boolean num) {
        for (int i = 0; i < s.length(); i++) {
            Key k = ch(String.valueOf(s.charAt(i)), 1f);
            k.num = num;
            list.add(k);
        }
    }

    private Row charRow(String s, boolean num, float padL, float padR) {
        ArrayList<Key> l = new ArrayList<>();
        chars(l, s, num);
        return new Row(l, padL, padR);
    }

    private void rebuild() {
        rows.clear();
        if (page == PAGE_PAD) {
            buildPad();
            return;
        }
        if (page == 0 && kb.equals("ja")) {
            for (String s : new String[]{"あいうえおかきくけこ", "さしすせそたちつてと", "なにぬねのはひふへほ", "まみむめもやゆよわを"}) rows.add(charRow(s, false, 0, 0));
            ArrayList<Key> l = new ArrayList<>();
            l.add(fn("", K_SHIFT, 1.5f));
            chars(l, "らりるれろんー", false);
            l.add(fn("", K_DEL, 1.5f));
            rows.add(new Row(l, 0, 0));
            for (Row row : rows) for (Key k : row.keys) if (k.kind == K_CHAR) {
                char c = k.low.charAt(0);
                if (c != 'ー') k.up = String.valueOf((char) (c + 0x60));
            }
        } else if (page == 0 && kb.equals("zh")) {
            for (String s : new String[]{"ㄅㄆㄇㄈㄉㄊㄋㄌㄍㄎ", "ㄏㄐㄑㄒㄓㄔㄕㄖㄗㄘ", "ㄙㄧㄨㄩㄚㄛㄜㄝㄞㄟ"}) rows.add(charRow(s, false, 0, 0));
            ArrayList<Key> l = new ArrayList<>();
            l.add(fn("", K_SHIFT, 1.5f));
            chars(l, "ㄠㄡㄢㄣㄤㄥㄦ", false);
            l.add(fn("", K_DEL, 1.5f));
            rows.add(new Row(l, 0, 0));
        } else if (page == 0 && kb.equals("ar")) {
            if (numRow) rows.add(charRow("1234567890", true, 0, 0));
            Row first = charRow("ضصثقفغعهخحجد", false, 0, 0);
            if (!numRow) {
                for (int i = 0; i < 10; i++) {
                    Key k = first.keys[i];
                    String dg = String.valueOf((i + 1) % 10);
                    k.hint = dg;
                    String rest = ALTS.get(k.low);
                    k.alts = split(dg + (rest == null ? "" : rest));
                }
            }
            rows.add(first);
            rows.add(charRow("شسيبلاتنمكط", false, 0, 0));
            ArrayList<Key> l = new ArrayList<>();
            l.add(fn("", K_SHIFT, 1.5f));
            chars(l, "ذئءؤرىةوزظ", false);
            l.add(fn("", K_DEL, 1.5f));
            rows.add(new Row(l, 0, 0));
        } else if (page == 0) {
            boolean ru = kb.equals("ru"), fr = kb.equals("fr");
            String r1 = ru ? "йцукенгшщзхъ" : fr ? "azertyuiop" : "qwertyuiop";
            String r2 = ru ? "фывапролджэ" : fr ? "qsdfghjklm" : kb.equals("es") ? "asdfghjklñ" : "asdfghjkl";
            String r3 = ru ? "ячсмитьбюё" : fr ? "wxcvbn'" : "zxcvbnm";
            if (numRow) rows.add(charRow("1234567890", true, 0, 0));
            if (fr) rows.add(charRow("éèêàâçîôùû", false, 0, 0));
            if (kb.equals("es")) rows.add(charRow("áéíóúü¿¡", false, 1f, 1f));
            Row top = charRow(r1, false, 0, 0);
            if (!numRow) {
                for (int i = 0; i < Math.min(10, top.keys.length); i++) {
                    Key k = top.keys[i];
                    String dg = String.valueOf((i + 1) % 10);
                    k.hint = dg;
                    String rest = ALTS.get(k.low);
                    k.alts = split(dg + (rest == null ? "" : rest));
                }
            }
            rows.add(top);
            rows.add(charRow(r2, false, r2.length() < 10 ? 0.5f : 0, r2.length() < 10 ? 0.5f : 0));
            ArrayList<Key> l = new ArrayList<>();
            l.add(fn("", K_SHIFT, 1.5f));
            chars(l, r3, false);
            l.add(fn("", K_DEL, 1.5f));
            rows.add(new Row(l, 0, 0));
        } else if (page == 1) {
            rows.add(charRow("1234567890", true, 0, 0));
            rows.add(charRow("@#$_&-+()/", false, 0, 0));
            if (numRow) rows.add(charRow("%^~|{}[]<>", false, 0, 0));
            ArrayList<Key> l = new ArrayList<>();
            Key sw = fn("=\\<", K_PAGE, 1.5f);
            sw.target = 2;
            l.add(sw);
            chars(l, "*\"':;!?", false);
            l.add(fn("", K_DEL, 1.5f));
            rows.add(new Row(l, 0, 0));
        } else {
            rows.add(charRow("~`|•√π÷×¶∆", false, 0, 0));
            rows.add(charRow("£¢€¥^°={}\\", false, 0, 0));
            if (numRow) rows.add(charRow("©®™§¬·±≈≠∞", false, 0, 0));
            ArrayList<Key> l = new ArrayList<>();
            Key sw = fn("?123", K_PAGE, 1.5f);
            sw.target = 1;
            l.add(sw);
            chars(l, "<>[]¿¡%", false);
            l.add(fn("", K_DEL, 1.5f));
            rows.add(new Row(l, 0, 0));
        }
        ArrayList<Key> b = new ArrayList<>();
        Key pg = fn(page == 0 ? "?123" : "ABC", K_PAGE, 1.5f);
        pg.target = page == 0 ? (pad > 0 ? PAGE_PAD : 1) : 0;
        b.add(pg);
        Key comma = ch(",", 1f);
        comma.fn = true;
        b.add(comma);
        String space = L.name(getContext(), kb);
        b.add(fn(space, K_SPACE, 5f));
        Key dot = ch(".", 1f);
        dot.fn = true;
        b.add(dot);
        b.add(fn("", K_ENTER, 1.5f));
        rows.add(new Row(b, 0, 0));
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        setMeasuredDimension(MeasureSpec.getSize(wSpec), totalPx());
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        if (w > 0 && h > 0) getContext().getSharedPreferences("l", Context.MODE_PRIVATE).edit().putFloat("aspect", w / (float) h).apply();
        layoutKeys();
    }

    private float centerOff(Paint p, float size, String ref) {
        p.setTextSize(size);
        p.getTextBounds(ref, 0, ref.length(), tb);
        return -(tb.top + tb.bottom) / 2f;
    }

    private void layoutKeys() {
        int w = getWidth();
        if (w <= 0 || skin == null || rows.isEmpty()) return;
        barH = menuBar ? d * 52f : 0f;
        leftW = d * 46f;
        rightW = d * (closeArrow ? 46f : 6f);
        padTop = topGap();
        padBot = bottomGap();
        rowH = baseRows() * rowPx() * scale() / rows.size();
        gx = d * 1.5f;
        gy = d * 3.5f;
        rad = skin.black ? Math.min(d * 6f, rowH * 0.13f) : Math.min(d * 9f, rowH * 0.19f);
        float side = d * 1.5f;
        keyP.setTextScaleX(1.12f);
        float y = barH + padTop;
        int n = rows.size();
        keySh = new LinearGradient[n];
        fnSh = new LinearGradient[n];
        accSh = new LinearGradient[n];
        rimSh = new LinearGradient[n];
        glossSh = new LinearGradient[n];
        for (int r = 0; r < n; r++) {
            Row row = rows.get(r);
            float sum = row.padL + row.padR;
            for (Key k : row.keys) sum += k.w;
            float unit = (w - side * 2f) / sum;
            float x = side + row.padL * unit;
            for (Key k : row.keys) {
                float kw = k.w * unit;
                k.cell.set(x, y, x + kw, y + rowH);
                k.r.set(x + gx, y + gy, x + kw - gx, y + rowH - gy);
                x += kw;
            }
            float t = y + gy, b = y + rowH - gy;
            keySh[r] = new LinearGradient(0, t, 0, b, skin.keyTop, skin.keyBot, Shader.TileMode.CLAMP);
            fnSh[r] = new LinearGradient(0, t, 0, b, skin.fnTop, skin.fnBot, Shader.TileMode.CLAMP);
            accSh[r] = new LinearGradient(0, t, 0, b, Skin.mix(skin.accent, 0xFFFFFFFF, 0.18f), skin.accent, Shader.TileMode.CLAMP);
            glossSh[r] = new LinearGradient(0, t, 0, t + (b - t) * 0.55f, 0x00FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP);
            rimSh[r] = new LinearGradient(0, t, 0, b, new int[]{0x8CFFFFFF, 0x24FFFFFF, 0x10FFFFFF, 0x28FFFFFF, 0x96FFFFFF}, new float[]{0f, 0.14f, 0.5f, 0.86f, 1f}, Shader.TileMode.CLAMP);
            y += rowH;
        }
        float capT = d * 5f, capB = barH - d * 5f;
        capSh = new LinearGradient(0, capT, 0, capB, skin.fnTop, skin.fnBot, Shader.TileMode.CLAMP);
        capRimSh = new LinearGradient(0, capT, 0, capB, new int[]{skin.rimTop, skin.rimMid, skin.rimBot}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP);
        letterSize = Math.min(rowH * 0.62f, rowH * 0.4f);
        fnSize = Math.min(rowH * 0.34f, rowH * 0.27f);
        numSize = letterSize * 0.8f;
        hintSize = Math.max(d * 9f, rowH * 0.2f);
        sugSize = d * 17f * sugScale;
        toolSize = d * 9f;
        offLow = centerOff(keyP, letterSize, "x");
        offUp = centerOff(keyP, letterSize, "H");
        offNum = centerOff(numP, numSize, "H");
        offFn = centerOff(fnP, fnSize, "H");
        offSug = centerOff(sugP, sugSize, "x");
        offTool = centerOff(toolP, toolSize, "H");
        hintP.setTextSize(hintSize);
        keyP.setTextSize(letterSize);
        numP.setTextSize(numSize);
        fnP.setTextSize(fnSize);
        toolP.setTextSize(toolSize);
        fitSug();
    }

    private void fitSug() {
        if (skin == null || getWidth() <= 0) return;
        float cw = (getWidth() - leftW - rightW) / sugN - d * 8f;
        for (int i = 0; i < 5; i++) {
            String s = sug[i];
            if (s == null) {
                sugShown[i] = null;
                continue;
            }
            sugP.setTextSize(sugSize * (sugN > 3 ? 0.84f : 0.94f));
            int n = sugP.breakText(s, true, cw, null);
            sugShown[i] = n >= s.length() ? s : s.substring(0, Math.max(1, n - 1)) + "…";
        }
    }

    private Key hit(float x, float y) {
        if (rows.isEmpty()) return null;
        float top = barH + padTop;
        int r = (int) ((y - top) / rowH);
        if (r < 0) r = 0;
        if (r >= rows.size()) r = rows.size() - 1;
        Row row = rows.get(r);
        Key best = null;
        float bd = 1e9f;
        for (Key k : row.keys) {
            float dx = x < k.cell.left ? k.cell.left - x : x > k.cell.right ? x - k.cell.right : 0f;
            if (dx < bd) {
                bd = dx;
                best = k;
                if (dx == 0f) break;
            }
        }
        return best;
    }

    private int barHit(float x) {
        float w = getWidth();
        if (closeArrow && x > w - rightW) return 21;
        if (statusA > 0.5f && statusAct != null && x > leftW) return 20;
        if (x < leftW) return 0;
        float capR = w - rightW;
        if (toolT < 0.5f) {
            float cw = (capR - leftW) / sugN;
            int i = (int) ((x - leftW) / cw);
            return 1 + Math.max(0, Math.min(sugN - 1, i));
        }
        float tw = toolWidth();
        int i = (int) ((x - leftW + toolScroll) / tw);
        return 10 + Math.max(0, Math.min(TOOLS.length - 1, i));
    }

    private Ptr find(int id, boolean create) {
        for (Ptr p : ptrs) if (p.down && p.id == id) return p;
        if (!create) return null;
        for (Ptr p : ptrs) if (!p.down) return p;
        return null;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int end = e.getActionMasked();
        if (toolDrag && (end == MotionEvent.ACTION_UP || end == MotionEvent.ACTION_CANCEL || end == MotionEvent.ACTION_POINTER_UP)) {
            toolDrag = false;
            if (android.os.SystemClock.uptimeMillis() - toolLastTime > 80) toolSpeed = 0f;
            toolFling.fling(Math.round(toolScroll), 0, Math.round(toolSpeed), 0, 0, Math.round(toolMax()), 0, 0, Math.round(d * 28f), 0);
            postInvalidateOnAnimation();
        }
        int a = e.getActionMasked();
        switch (a) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN: {
                int i = e.getActionIndex();
                down(e.getPointerId(i), e.getX(i), e.getY(i));
                break;
            }
            case MotionEvent.ACTION_MOVE:
                for (int i = 0; i < e.getPointerCount(); i++) move(e.getPointerId(i), e.getX(i), e.getY(i));
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP: {
                int i = e.getActionIndex();
                Ptr p = find(e.getPointerId(i), false);
                if (p != null) {
                    p.sx = e.getX(i);
                    p.sy = e.getY(i);
                    finish(p, false);
                }
                break;
            }
            case MotionEvent.ACTION_CANCEL:
                releaseAll();
                break;
            default:
                break;
        }
        wake();
        return true;
    }

    private void down(int id, float x, float y) {
        Ptr p = find(id, true);
        if (p == null) return;
        p.id = id;
        p.down = true;
        p.key = null;
        p.pop = null;
        p.mode = 0;
        p.reps = 0;
        p.sx = x;
        p.sy = y;
        p.curX = x;
        p.barIdx = -1;
        boolean foot = !menuBar && y > getHeight() - footH();
        if (foot && x > d * 72f) {
            p.down = false;
            return;
        }
        if (foot || y < barH) {
            p.mode = 3;
            int idx = foot ? 0 : barHit(x);
            p.barIdx = idx;
            barPressT[idx] = 1f;
            toolStartX = x;
            toolFling.forceFinished(true);
            toolStartScroll = toolScroll;
            toolLastX = x;
            toolSpeed = 0f;
            toolLastTime = android.os.SystemClock.uptimeMillis();
            host.tick(4);
            return;
        }
        if (panelMode) {
            p.down = false;
            return;
        }
        Key k = hit(x, y - d * 3f);
        if (k == null) {
            p.down = false;
            return;
        }
        for (Ptr o : ptrs) if (o != p && o.down && o.mode == 0 && o.key != null && (o.key.kind == K_CHAR || o.key.kind == K_SPACE)) finish(o, false);
        p.key = k;
        k.pressT = 1f;
        k.tx = x;
        k.ty = y;
        if (k.kind == K_CHAR) p.pop = showPop(k);
        switch (k.kind) {
            case K_SHIFT:
                tapShift();
                host.tick(0);
                break;
            case K_DEL:
                if (host.canDelete()) host.tick(1);
                host.backspace();
                handler.postDelayed(p.repeat, 380);
                break;
            case K_SPACE:
                host.tick(2);
                break;
            case K_ENTER:
                host.tick(3);
                break;
            case K_PAGE:
                host.tick(0);
                break;
            default:
                host.tick(0);
                if (k.alts != null) handler.postDelayed(p.longPress, hold);
                break;
        }
    }

    private void move(int id, float x, float y) {
        Ptr p = find(id, false);
        if (p == null) return;
        if (p.mode == 3 && p.barIdx >= 10 && p.barIdx < 10 + TOOLS.length && Math.abs(x - toolStartX) > d * 8f) {
            barPressT[p.barIdx] = 0f;
            p.barIdx = -1;
            p.mode = 4;
        }
        if (p.mode == 4) {
            long now = android.os.SystemClock.uptimeMillis();
            if (now > toolLastTime) {
                toolSpeed = toolSpeed * 0.3f + (toolLastX - x) * 1000f / (now - toolLastTime) * 0.7f;
                toolLastX = x;
                toolLastTime = now;
            }
            float max = toolMax();
            float want = toolStartScroll - (x - toolStartX);
            toolScroll = want < 0f ? want * 0.35f : want > max ? max + (want - max) * 0.35f : want;
            toolDrag = true;
            postInvalidateOnAnimation();
            return;
        }
        if (p.mode == 3) {
            boolean away = menuBar ? barHit(x) != p.barIdx || y > barH + d * 24f : x > d * 72f || y < getHeight() - footH() - d * 24f;
            if (p.barIdx >= 0 && away) {
                if (p.barIdx >= 0) barPressT[p.barIdx] = 0f;
                p.barIdx = -1;
            }
            return;
        }
        Key k = p.key;
        if (k == null) return;
        if (p.mode == 2) {
            selectAlt(x);
            return;
        }
        if (k.kind == K_SPACE) {
            if (p.mode == 0 && Math.abs(x - p.sx) > d * 12f) {
                p.mode = 1;
                p.curX = x;
                cursorMode = true;
                cursorT = 1f;
                host.tick(4);
            }
            if (p.mode == 1) {
                float step = d * 11f;
                while (x - p.curX >= step) {
                    p.curX += step;
                    host.cursor(1);
                    host.tick(4);
                }
                while (p.curX - x >= step) {
                    p.curX -= step;
                    host.cursor(-1);
                    host.tick(4);
                }
            }
            return;
        }
        if (k.kind == K_CHAR && p.mode == 0) {
            float slack = d * 7f;
            boolean moved = Math.hypot(x - p.sx, y - p.sy) > d * 16f
                && (x < k.cell.left - slack || x > k.cell.right + slack || y < k.cell.top - slack || y > k.cell.bottom + slack);
            Key nk = moved ? hit(x, y - d * 3f) : null;
            if (nk != null && nk != k && nk.kind == K_CHAR) {
                handler.removeCallbacks(p.longPress);
                k.pressT = 0f;
                if (p.pop != null) p.pop.tgt = 0f;
                p.key = nk;
                nk.pressT = 1f;
                nk.tx = x;
                nk.ty = y;
                p.pop = showPop(nk);
                if (nk.alts != null) handler.postDelayed(p.longPress, hold);
                host.tick(4);
            } else {
                k.tx = x;
                k.ty = y;
            }
        }
    }

    private void finish(Ptr p, boolean cancel) {
        handler.removeCallbacks(p.longPress);
        handler.removeCallbacks(p.repeat);
        p.down = false;
        if (p.mode == 4) {
            p.mode = 0;
            return;
        }
        if (p.mode == 3) {
            if (p.barIdx >= 0) {
                barPressT[p.barIdx] = 0f;
                if (!cancel) performBar(p.barIdx);
            }
            p.mode = 0;
            return;
        }
        Key k = p.key;
        if (k == null) return;
        k.pressT = 0f;
        if (p.pop != null) p.pop.tgt = 0f;
        if (p.mode == 1) {
            cursorMode = false;
            for (Ptr o : ptrs) if (o != p && o.down && o.mode == 1) cursorMode = true;
            cursorT = cursorMode ? 1f : 0f;
            p.mode = 0;
            p.key = null;
            return;
        }
        if (p.mode == 2) {
            if (!cancel && altKey != null && altSel >= 0 && altSel < altChars.length) {
                host.type(altChars[altSel]);
                if (shift == 1) shift = 0;
            }
            altT = 0f;
            p.mode = 0;
            p.key = null;
            return;
        }
        if (!cancel) {
            switch (k.kind) {
                case K_CHAR:
                    host.type(page == 0 && shift > 0 ? k.up : k.low);
                    if (shift == 1) shift = 0;
                    break;
                case K_SPACE:
                    host.space();
                    break;
                case K_ENTER:
                    host.enter();
                    break;
                case K_PAGE:
                    setPage(k.target);
                    break;
                default:
                    break;
            }
        }
        p.key = null;
    }

    private void onLong(Ptr p) {
        if (!p.down || p.mode != 0 || p.key == null || p.key.alts == null) return;
        p.mode = 2;
        showAlt(p.key);
        if (p.pop != null) {
            p.pop.live = false;
            p.pop = null;
            altA = 1f;
        }
        host.tick(4);
        wake();
    }

    private void onRepeat(Ptr p) {
        if (!p.down || p.key == null || p.key.kind != K_DEL) return;
        if (host.canDelete()) {
            host.tick(5);
            host.backspace();
        }
        handler.postDelayed(p.repeat, 100);
    }

    private void tapShift() {
        long now = SystemClock.uptimeMillis();
        if (page != 0) return;
        if (shift == 0) shift = 1;
        else if (shift == 1) shift = now - lastShift < 380 ? 2 : 0;
        else shift = 0;
        lastShift = now;
    }

    private Pop showPop(Key k) {
        if (!previewOn) return null;
        Pop p = null;
        for (Pop q : pops) if (!q.live) {
            p = q;
            break;
        }
        if (p == null) {
            p = pops[0];
            for (Pop q : pops) if (q.pos < p.pos) p = q;
        }
        p.live = true;
        p.key = k;
        p.tgt = 1f;
        p.pos = !animOn || k.kind != K_CHAR ? 1f : 0.7f;
        openOver();
        p.vel = 0f;
        p.text = k.kind == K_DEL ? "⌫" : k.kind == K_SHIFT ? "⇧" : k.kind == K_ENTER ? "↵" : k.num || page != 0 ? k.low : (shift > 0 ? k.up : k.low);
        RectF kr = k.r;
        float bw = Math.min(d * 52f, Math.max(kr.width() * 1.12f, d * 38f));
        float bh = menuBar ? Math.min(rowH * 0.85f, kr.top - d * 5f) : rowH * 0.85f;
        if (bh < d * 34f) bh = d * 34f;
        float cx = kr.centerX();
        float left = Math.max(d * 3f, Math.min(cx - bw / 2f, getWidth() - bw - d * 3f));
        float bottom = kr.top - d * 3f;
        p.b.set(left, bottom - bh, left + bw, bottom);
        float R = d * 14f;
        p.path.reset();
        p.path.addRoundRect(p.b, R, R, Path.Direction.CW);
        float yb = bottom - R, yk = kr.top + d * 9f, ym = (yb + yk) / 2f;
        neck.reset();
        neck.moveTo(p.b.left, yb);
        neck.lineTo(p.b.right, yb);
        neck.cubicTo(p.b.right, ym, kr.right, ym, kr.right, yk);
        neck.lineTo(kr.left, yk);
        neck.cubicTo(kr.left, ym, p.b.left, ym, p.b.left, yb);
        neck.close();
        tmpPath.reset();
        tmpPath.addRoundRect(kr, rad, rad, Path.Direction.CW);
        p.path.op(neck, Path.Op.UNION);
        p.path.op(tmpPath, Path.Op.UNION);
        return p;
    }

    private void showAlt(Key k) {
        String[] src = k.alts;
        altChars = new String[src.length];
        altChars = new String[src.length];
        for (int i = 0; i < src.length; i++) altChars[i] = page == 0 && shift > 0 ? src[i].toUpperCase() : src[i];
        if (page == 0 && shift > 0 && kb.equals("ja")) {
            for (int i = 0; i < altChars.length; i++) {
                char c = altChars[i].charAt(0);
                if (c >= 'ぁ' && c <= 'ゖ') altChars[i] = String.valueOf((char) (c + 0x60));
            }
        }
        altKey = k;
        altSel = 0;
        int n = altChars.length;
        altCw = Math.min(d * 40f, (getWidth() - d * 16f) / n);
        RectF kr = k.r;
        float bw = Math.min(d * 52f, Math.max(kr.width() * 1.12f, d * 38f));
        float bh = menuBar ? Math.min(rowH * 0.85f, kr.top - d * 5f) : rowH * 0.85f;
        if (bh < d * 34f) bh = d * 34f;
        float w = n == 1 ? bw : Math.max(bw, altCw * n + d * 12f);
        float left = Math.max(d * 3f, Math.min(kr.centerX() - w / 2f, getWidth() - w - d * 3f));
        float bottom = kr.top - d * 3f;
        altR.set(left, bottom - bh, left + w, bottom);
        float R = d * 14f;
        float yb = bottom - R, yk = kr.top + d * 9f, ym = (yb + yk) / 2f;
        altPath.reset();
        altPath.addRoundRect(altR, R, R, Path.Direction.CW);
        neck.reset();
        neck.moveTo(altR.left, yb);
        neck.lineTo(altR.right, yb);
        neck.cubicTo(altR.right, ym, kr.right, ym, kr.right, yk);
        neck.lineTo(kr.left, yk);
        neck.cubicTo(kr.left, ym, altR.left, ym, altR.left, yb);
        neck.close();
        tmpPath.reset();
        tmpPath.addRoundRect(kr, rad, rad, Path.Direction.CW);
        altPath.op(neck, Path.Op.UNION);
        altPath.op(tmpPath, Path.Op.UNION);
        if (n > 1) {
            float high = Math.min(d * 60f, rowH * 0.95f);
            float low = kr.top - d * 4f;
            float over = menuBar ? Math.max(d * 2f, low - high) : low - high;
            w = altCw * n + d * 12f;
            left = Math.max(d * 4f, Math.min(kr.centerX() - w / 2f, getWidth() - w - d * 4f));
            altR.set(left, over, left + w, over + high);
            altPath.reset();
            altPath.addRoundRect(altR, high / 2f, high / 2f, Path.Direction.CW);
        }
        altLive = true;
        altT = 1f;
        openOver();
        selectAlt(k.r.centerX());
    }

    private void selectAlt(float x) {
        if (!altLive) return;
        int i = (int) ((x - altR.left - d * 6f) / altCw);
        i = Math.max(0, Math.min(altChars.length - 1, i));
        if (i != altSel) {
            altSel = i;
            host.tick(4);
        }
    }

    private void performBar(int idx) {
        if (idx == 0 && (panelMode || sticky)) {
            host.closeMenu();
        } else if (idx == 0 && !menuBar) {
            host.tool(T_EMOJI);
        } else if (idx == 0) {
            toolOpen = !toolOpen;
            toolTT = toolOpen ? 1f : 0f;
            getContext().getSharedPreferences("l", Context.MODE_PRIVATE).edit().putBoolean("menu", toolOpen).apply();
        } else if (idx >= 1 && idx <= 5 && !panelMode) {
            String s = clip != null ? clip : sug[idx - 1];
            if (s != null && !s.isEmpty()) host.pick(s);
        } else if (idx >= 10 && idx < 10 + TOOLS.length && !panelMode) {
            host.tool(TOOLS[idx - 10]);
        } else if (idx == 21) {
            host.hide();
        } else if (idx == 20) {
            Runnable r = statusRun;
            statusT = 0f;
            busy = false;
            if (r != null) r.run();
        }
    }

    private static float clamp(float v) {
        return v < 0f ? 0f : v > 1f ? 1f : v;
    }

    private boolean step(float dt) {
        boolean more = false;
        float fast = 1f - (float) Math.exp(-dt * 36f);
        float slow = 1f - (float) Math.exp(-dt * 13f);
        float mid = 1f - (float) Math.exp(-dt * 18f);
        for (Row row : rows) {
            for (Key k : row.keys) {
                float dd = k.pressT - k.press;
                if (dd > 0.004f || dd < -0.004f) {
                    k.press += dd * (dd > 0f ? fast : slow);
                    more = true;
                } else k.press = k.pressT;
            }
        }
        for (int i = 0; i < barPress.length; i++) {
            float dd = barPressT[i] - barPress[i];
            if (dd > 0.004f || dd < -0.004f) {
                barPress[i] += dd * (dd > 0f ? fast : slow);
                more = true;
            } else barPress[i] = barPressT[i];
        }
        float dd = toolTT - toolT;
        if (Math.abs(dd) > 0.004f) {
            toolT += dd * mid;
            more = true;
        } else toolT = toolTT;
        if (keysA != keysAT) {
            keysA = keysAT > keysA ? Math.min(keysAT, keysA + dt / 0.2f) : Math.max(keysAT, keysA - dt / 0.11f);
            more = true;
        }
        dd = cursorT - cursorFade;
        if (Math.abs(dd) > 0.004f) {
            cursorFade += dd * mid;
            more = true;
        } else cursorFade = cursorT;
        dd = statusT - statusA;
        if (Math.abs(dd) > 0.004f) {
            statusA += dd * mid;
            more = true;
        } else statusA = statusT;
        if (statusT > 0f && statusUntil > 0 && SystemClock.uptimeMillis() > statusUntil) statusT = 0f;
        if (statusA > 0.004f) more = true;
        if (busy) more = true;
        dd = altT - altA;
        if (Math.abs(dd) > 0.004f) {
            altA += dd * mid;
            more = true;
        } else {
            altA = altT;
            if (altA == 0f) altLive = false;
        }
        if (sugFade < 1f) {
            sugFade = Math.min(1f, sugFade + dt * 5f);
            more = true;
        }
        if (enterP < 1f) {
            enterP = Math.min(1f, enterP + dt / 0.16f);
            more = true;
        }
        float sdt = Math.min(dt, 0.02f);
        for (Pop p : pops) {
            if (!p.live) continue;
            if (p.tgt > 0.5f) {
                if (animOn) {
                    p.vel += (1f - p.pos) * 760f * sdt;
                    p.vel *= (float) Math.exp(-sdt * 24f);
                    p.pos += p.vel * sdt;
                } else p.pos = 1f;
            } else {
                p.pos += (0f - p.pos) * fast;
                p.vel = 0f;
                if (p.pos < 0.04f) {
                    p.live = false;
                    p.pos = 0f;
                }
            }
            more = true;
        }
        return more;
    }

    @Override
    protected void onDraw(Canvas c) {
        if (skin == null || rows.isEmpty() || rowH <= 0f) return;
        long now = System.nanoTime();
        float dt = lastFrame == 0 ? 0.016f : Math.min(0.05f, (now - lastFrame) / 1e9f);
        lastFrame = now;
        boolean more = step(dt);
        boolean lensing = popGlass && popping() && c.isHardwareAccelerated() && android.os.Build.VERSION.SDK_INT >= 33;
        if (lensing) {
            record();
            more = true;
        }
        boolean cut = lensing && menuBar;
        if (cut) {
            c.save();
            for (Pop p : pops) if (p.live && p.pos * 1.6f >= 1f) c.clipOutPath(p.path);
            if (altLive && altA >= 1f) c.clipOutPath(altPath);
        }
        if (menuBar) drawBar(c);
        else drawFoot(c);
        float t = slideDir == 0 ? 1f : Math.min(1f, (SystemClock.uptimeMillis() - slideAt) / 240f);
        if (t >= 1f) slideDir = 0;
        if (keysA > 0.01f) {
            if (slideDir != 0) {
                drawSwap(c, t);
                more = true;
            } else {
                drawKeys(c);
            }
        }
        if (cut) c.restore();
        if (menuBar) {
            drawPops(c);
            drawAlt(c);
        } else if (over != null) over.getContentView().invalidate();
        if (more) postInvalidateOnAnimation();
        else lastFrame = 0;
    }

    private android.widget.PopupWindow over;
    private final int[] spot = new int[2];

    private int lift() {
        return (int) (d * 130f);
    }

    private void openOver() {
        if (menuBar || getWindowToken() == null || getWidth() <= 0) return;
        getLocationInWindow(spot);
        int x = spot[0], y = spot[1] - lift(), w = getWidth(), h = getHeight() + lift();
        if (over == null) {
            View sheet = new View(getContext()) {
                @Override
                protected void onDraw(Canvas c) {
                    if (skin == null || rows.isEmpty() || rowH <= 0f) return;
                    c.translate(0f, lift());
                    drawPops(c);
                    drawAlt(c);
                }
            };
            over = new android.widget.PopupWindow(sheet, w, h);
            over.setTouchable(false);
            over.setClippingEnabled(false);
            over.setAnimationStyle(0);
        }
        if (over.isShowing()) over.update(x, y, w, h);
        else {
            over.setWidth(w);
            over.setHeight(h);
            over.showAtLocation(this, android.view.Gravity.NO_GRAVITY, x, y);
        }
    }

    private void closeOver() {
        if (over != null) over.dismiss();
        over = null;
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility != VISIBLE) {
            closeOver();
            dropBubble();
        }
    }

    private void drawFoot(Canvas c) {
        float cx = d * 34f, cy = getHeight() - footH() / 2f;
        float pr = barPress[0];
        if (pr > 0.01f) {
            flat.setColor(skin.dark ? 0xFFFFFFFF : skin.text);
            flat.setAlpha((int) (46 * pr));
            c.drawCircle(cx, cy, d * 20f * sizeScale(), flat);
        }
        iconP.setColor(skin.text);
        iconP.setAlpha((int) (255 * clamp(keysA)));
        Icons.draw(c, Icons.SMILE, cx, cy, d * 11f * sizeScale() * (1f - 0.06f * pr), iconP, false);
        iconP.setAlpha(255);
    }

    private void drawBar(Canvas c) {
        float w = getWidth();
        float capT = d * 5f, capB = barH - d * 5f, capL = leftW, capR = w - rightW;
        float capRad = (capB - capT) / 2f;
        float cy = barH / 2f;
        boolean showCap = !panelMode;

        float bx = leftW / 2f + d * 1f, br = d * 17f;
        float bp = barPress[0];
        flat.setColor(skin.dark ? 0xFFFFFFFF : skin.text);
        flat.setAlpha(skin.black ? 0 : (int) (28 + 50 * bp + (toolT > 0.5f ? 24 : 0)));
        c.drawCircle(bx, cy, br * (1f - 0.06f * bp), flat);
        iconP.setColor(skin.text);
        iconP.setAlpha((int) (255 * Math.max(0f, 1f - 2f * toolT)));
        if (toolT < 0.5f) Icons.draw(c, panelMode || sticky ? Icons.CHEVRON_L : Icons.GRID, bx, cy, d * 7.2f, iconP, false);
        iconP.setAlpha((int) (255 * Math.max(0f, 2f * toolT - 1f)));
        if (toolT > 0.5f) Icons.draw(c, Icons.CHEVRON_L, bx, cy, d * 7.4f, iconP, false);
        iconP.setAlpha(255);

        if (closeArrow) {
            float hx = w - rightW / 2f - d * 1f;
            flat.setColor(skin.dark ? 0xFFFFFFFF : skin.text);
            flat.setAlpha(skin.black ? 0 : (int) (28 + 50 * barPress[21]));
            c.drawCircle(hx, cy, d * 17f * (1f - 0.06f * barPress[21]), flat);
            iconP.setColor(skin.text);
            Icons.draw(c, Icons.DOWN, hx, cy, d * 7.2f, iconP, false);
        }

        float cw = (capR - capL) / sugN;
        if (showCap && toolT < 0.5f) {
            float a = (1f - 2f * toolT) * (1f - statusA * 0.96f);
            c.save();
            c.translate(-toolT * d * 24f, 0f);
            if (clip != null) drawClip(c, capL, capR, capT, capB, a);
            for (int i = 0; clip == null && i < sugN; i++) {
                float x0 = capL + i * cw;
                float pr = barPress[1 + i];
                if (pr > 0.01f) {
                    flat.setColor(skin.dark ? 0xFFFFFFFF : skin.text);
                    flat.setAlpha((int) (46 * pr * a));
                    c.drawRoundRect(x0 + d * 3f, capT + d * 3f, x0 + cw - d * 3f, capB - d * 3f, capRad - d * 3f, capRad - d * 3f, flat);
                }
                String s = sugShown[i];
                if (s != null && !s.isEmpty()) {
                    sugP.setTextSize(sugSize * (sugN > 3 ? 0.84f : 0.94f));
                    sugP.setColor(skin.text);
                    sugP.setAlpha((int) (255 * a * sugFade * (i == (sugN == 5 ? 2 : 1) ? 1f : 0.55f)));
                    c.drawText(s, x0 + cw / 2f, cy + offSug, sugP);
                }
                if (i > 0) {
                    divP.setColor(skin.hair);
                    divP.setAlpha((int) (Color.alpha(skin.hair) * a));
                    c.drawLine(x0, cy - d * 9f, x0, cy + d * 9f, divP);
                }
            }
            c.restore();
        }
        if (showCap && toolT > 0.5f) {
            float a = (2f * toolT - 1f) * (1f - statusA * 0.96f);
            float tw = toolWidth();
            c.save();
            c.clipRect(capL, 0f, capR, barH);
            c.translate((1f - toolT) * d * 24f, 0f);
            for (int i = 0; i < TOOLS.length; i++) {
                int id = TOOLS[i];
                float x0 = capL + i * tw - toolScroll;
                float cx = x0 + tw / 2f;
                float pr = barPress[10 + i];
                if (pr > 0.01f) {
                    flat.setColor(skin.dark ? 0xFFFFFFFF : skin.text);
                    flat.setAlpha((int) (46 * pr * a));
                    c.drawRoundRect(x0 + d * 3f, capT + d * 3f, x0 + tw - d * 3f, capB - d * 3f, capRad - d * 3f, capRad - d * 3f, flat);
                }
                float iy = capT + d * 13f - pr * d * 1.5f;
                iconP.setColor(skin.text);
                iconP.setAlpha((int) (255 * a));
                switch (id) {
                    case T_EMOJI:
                        Icons.draw(c, Icons.SMILE, cx, iy, d * 6.5f, iconP, false);
                        break;
                    case T_HAND:
                        Icons.draw(c, Icons.HAND, cx, iy, d * 6.5f, iconP, false);
                        break;
                    case T_FLOAT: {
                        float u = d * 6.5f;
                        if (compact) {
                            float line = iconP.getStrokeWidth();
                            iconP.setStrokeWidth(d * 1.7f);
                            float a1 = u * 0.95f, a2 = u * 0.3f, leg = u * 0.55f;
                            for (int sx = -1; sx <= 1; sx += 2) {
                                for (int sy = -1; sy <= 1; sy += 2) {
                                    c.drawLine(cx + sx * a2, iy + sy * a2, cx + sx * a1, iy + sy * a1, iconP);
                                    c.drawLine(cx + sx * a1, iy + sy * a1, cx + sx * (a1 - leg), iy + sy * a1, iconP);
                                    c.drawLine(cx + sx * a1, iy + sy * a1, cx + sx * a1, iy + sy * (a1 - leg), iconP);
                                }
                            }
                            iconP.setStrokeWidth(line);
                            break;
                        }
                        android.graphics.Paint.Style was = iconP.getStyle();
                        float line = iconP.getStrokeWidth();
                        iconP.setStyle(android.graphics.Paint.Style.STROKE);
                        iconP.setStrokeWidth(d * 1.6f);
                        c.drawRoundRect(cx - u, iy - u * 0.85f, cx + u, iy + u * 0.85f, d * 2f, d * 2f, iconP);
                        iconP.setStyle(android.graphics.Paint.Style.FILL);
                        c.drawRoundRect(cx - u * 0.05f, iy, cx + u * 0.65f, iy + u * 0.5f, d, d, iconP);
                        iconP.setStyle(was);
                        iconP.setStrokeWidth(line);
                        break;
                    }
                    case T_TRANSLATE:
                        toolP.setTextSize(toolSize * 1.25f);
                        toolP.setColor(skin.text);
                        toolP.setAlpha((int) (255 * a));
                        c.drawText("A文", cx, iy + centerOff(toolP, toolSize * 1.25f, "H"), toolP);
                        toolP.setTextSize(toolSize);
                        break;
                    case T_LANG:
                        Icons.draw(c, Icons.GLOBE, cx, iy, d * 6.5f, iconP, false);
                        break;
                    case T_CLIP:
                        Icons.draw(c, Icons.CLIP, cx, iy, d * 6.5f, iconP, false);
                        break;
                    case T_LOOK:
                        Icons.draw(c, Icons.LOOK, cx, iy, d * 6.5f, iconP, false);
                        break;
                    default:
                        Icons.draw(c, Icons.GEAR, cx, iy, d * 6.5f, iconP, false);
                        break;
                }
                iconP.setAlpha(255);
                toolP.setColor(skin.sub);
                toolP.setAlpha((int) (255 * a));
                String lab = new String[]{"Translate", "Language", "Clipboard", "Look", "Set up", "Emoji", "One hand", "Floating"}[id];
                lab = L.t(getContext(), id == T_FLOAT && compact ? "Full" : lab);
                c.drawText(lab, cx, capB - d * 10f + offTool, toolP);
            }
            c.restore();
        }
        if (showCap && statusA > 0.01f && statusMsg != null) {
            float a = statusA;
            flat.setColor(skin.mark);
            flat.setAlpha((int) (46 * a));
            c.drawRoundRect(capL + d * 3f, capT + d * 3f, capR - d * 3f, capB - d * 3f, capRad - d * 3f, capRad - d * 3f, flat);
            String msg = statusMsg;
            if (busy) msg = msg + "...".substring(0, (int) ((SystemClock.uptimeMillis() / 320) % 4));
            sugP.setTextSize(sugSize * 0.9f);
            float mw = sugP.measureText(statusMsg);
            float aw = statusAct == null ? 0f : sugP.measureText(statusAct);
            float gap = statusAct == null ? 0f : d * 14f;
            float x = (capL + capR) / 2f - (mw + gap + aw) / 2f;
            sugP.setTextAlign(Paint.Align.LEFT);
            sugP.setColor(skin.text);
            sugP.setAlpha((int) (255 * a));
            c.drawText(msg, x, cy + offSug, sugP);
            if (statusAct != null) {
                sugP.setColor(skin.mark);
                sugP.setAlpha((int) (255 * a));
                c.drawText(statusAct, x + mw + gap, cy + offSug, sugP);
            }
            sugP.setTextAlign(Paint.Align.CENTER);
        }
    }

    private void drawSwap(Canvas c, float t) {
        float w = getWidth(), h = getHeight();
        float leaving = 1f - Math.min(1f, t * 2.4f);
        if (leaving > 0f) {
            c.saveLayerAlpha(0f, barH, w, h, (int) (255 * leaving * keysA));
            float grow = 1f + 0.03f * (1f - leaving);
            c.scale(grow, grow, w / 2f, (barH + h) / 2f);
            c.drawPicture(oldKeys);
            c.restore();
        }
        float far = (float) Math.hypot(w, h - barH);
        for (int r = 0; r < rows.size(); r++) {
            for (Key k : rows.get(r).keys) {
                float wait = 0.35f * (float) Math.hypot(k.r.centerX(), h - k.r.centerY()) / far;
                float u = clamp((t - wait) / 0.65f);
                float e = 1f - (1f - u) * (1f - u) * (1f - u);
                if (e > 0.01f) drawKey(c, k, r, e * keysA, 0f, 0.82f + 0.18f * e);
            }
        }
    }

    private void drawKeys(Canvas c) {
        float u = clamp(enterP);
        float e = 1f - (1f - u) * (1f - u);
        float ga = e * keysA;
        if (ga <= 0.01f) return;
        float dy = (e - 1f) * d * 14f;
        for (int r = 0; r < rows.size(); r++) {
            for (Key k : rows.get(r).keys) drawKey(c, k, r, ga, dy, 1f);
        }
    }

    private void drawKey(Canvas c, Key k, int r, float ga, float dy, float sk) {
        RectF rc = k.r;
        boolean accent = k.kind == K_ENTER && !skin.black || (k.kind == K_SHIFT && shift > 0);
        float sc = (animOn ? 1f - 0.06f * k.press : 1f) * sk;
        c.save();
        c.translate(0f, dy);
        if (sc != 1f) c.scale(sc, sc, rc.centerX(), rc.centerY());
        float off = d * 1.5f;
        boolean glassy = liquid && !skin.mono;
        float body = solid;
        if (!glassy) {
            shadowP.setColor(skin.shadow);
            shadowP.setAlpha((int) (Color.alpha(skin.shadow) * ga * body * body));
            c.drawRoundRect(rc.left, rc.top + off, rc.right, rc.bottom + off, rad, rad, shadowP);
        }
        if (glassy && !accent) {
            fillP.setShader(null);
            fillP.setColor(0xFFFFFFFF);
            fillP.setAlpha((int) ((skin.dark ? (k.fn ? 34 : 52) : (k.fn ? 72 : 112)) * ga * (0.4f + 0.6f * solid) / 0.82f));
        } else {
            fillP.setShader(accent ? accSh[r] : k.fn ? fnSh[r] : keySh[r]);
            if (accent && skin.black) {
                fillP.setShader(null);
                fillP.setColor(0xFFD8D8D8);
            }
            fillP.setAlpha((int) (255 * ga * (accent ? Math.max(0.25f, body) : body)));
        }
        c.drawRoundRect(rc, rad, rad, fillP);
        if (k.press > 0.01f) {
            overP.setColor(glassy ? 0xFF000000 : skin.dark || k.kind == K_SPACE ? 0xFFFFFFFF : skin.mark);
            overP.setAlpha((int) ((skin.dark ? 54 : 44) * k.press * ga));
            c.drawRoundRect(rc, rad, rad, overP);
        }
        if (glassy) {
            rimP.setStrokeWidth(Math.max(1f, d));
            rimP.setShader(rimSh[r]);
            rimP.setAlpha((int) (235 * ga));
        } else {
            rimP.setShader(null);
            rimP.setColor(skin.hair);
            rimP.setAlpha((int) (Color.alpha(skin.hair) * ga));
        }
        float hw = rimP.getStrokeWidth() / 2f;
        if (!skin.black) c.drawRoundRect(rc.left + hw, rc.top + hw, rc.right - hw, rc.bottom - hw, rad - hw, rad - hw, rimP);
        drawLabel(c, k, accent, ga);
        c.restore();
    }

    private void drawLabel(Canvas c, Key k, boolean accent, float ga) {
        RectF rc = k.r;
        boolean bare = skin.mono && solid < 0.45f && !accent;
        float cx = rc.centerX(), cy = rc.centerY();
        int ink = accent ? skin.onAccent : (bare ? skin.text : skin.ink);
        if (skin.black && k.kind == K_ENTER) ink = (bare ? skin.text : skin.ink);
        float cf = 1f - 0.86f * cursorFade;
        switch (k.kind) {
            case K_CHAR: {
                boolean up = page == 0 && shift > 0;
                String s = up ? k.up : k.low;
                Paint p = k.num ? numP : keyP;
                p.setColor((bare ? skin.text : skin.ink));
                p.setAlpha((int) (255 * ga * cf));
                float o = k.num ? offNum : (up || page != 0 ? offUp : offLow);
                c.drawText(s, cx, cy + o, p);
                if (k.hint != null && page == 0) {
                    hintP.setColor((bare ? skin.text : skin.ink));
                    hintP.setAlpha((int) (110 * ga * cf));
                    c.drawText(k.hint, rc.right - d * 5f, rc.top + hintSize + d * 3f, hintP);
                }
                break;
            }
            case K_SHIFT:
                iconP.setColor(ink);
                iconP.setAlpha((int) (255 * ga * (page == 0 ? 1f : 0.4f)));
                Icons.draw(c, Icons.SHIFT, cx, cy - (shift == 2 ? d * 1.5f : 0f), Math.min(rc.height(), rc.width()) * 0.27f, iconP, shift > 0);
                if (shift == 2) c.drawLine(cx - d * 6f, cy + d * 10f, cx + d * 6f, cy + d * 10f, iconP);
                iconP.setAlpha(255);
                break;
            case K_DEL:
                iconP.setColor(ink);
                iconP.setAlpha((int) (255 * ga));
                Icons.draw(c, Icons.BACK, cx, cy, Math.min(rc.height(), rc.width()) * 0.27f, iconP, false);
                iconP.setAlpha(255);
                break;
            case K_ENTER:
                iconP.setColor(ink);
                iconP.setAlpha((int) (255 * ga));
                Icons.draw(c, enterIcon, cx, cy, Math.min(rc.height(), rc.width()) * 0.27f, iconP, false);
                iconP.setAlpha(255);
                break;
            case K_SPACE: {
                if (cursorFade > 0.01f) {
                    iconP.setColor((bare ? skin.text : skin.ink));
                    iconP.setAlpha((int) (255 * cursorFade * ga));
                    float sh = (float) Math.sin(SystemClock.uptimeMillis() / 140.0) * d * 2f * cursorFade;
                    Icons.draw(c, Icons.CHEVRON_L, cx - d * 26f + sh, cy, d * 6f, iconP, false);
                    Icons.draw(c, Icons.CHEVRON_R, cx + d * 26f - sh, cy, d * 6f, iconP, false);
                    iconP.setAlpha(255);
                }
                fnP.setColor((bare ? skin.sub : skin.inkSub));
                fnP.setAlpha((int) (255 * ga * (1f - cursorFade)));
                c.drawText(k.low, cx, cy + offFn, fnP);
                break;
            }
            default: {
                fnP.setColor(ink);
                fnP.setAlpha((int) (255 * ga));
                c.drawText(k.low, cx, cy + offFn, fnP);
                break;
            }
        }
    }

    private void drawPopText(Canvas c, Pop p) {
        float size = p.key.kind == K_CHAR ? Math.min(p.b.height() * 0.62f, letterSize * 1.45f) : Math.min(p.b.height() * 0.4f, fnSize);
        popP.setTextSize(size);
        float room = p.b.width() * 0.72f, wide = popP.measureText(p.text);
        if (wide > room) size *= room / wide;
        popP.setTextSize(size);
        popP.getTextBounds(p.text, 0, p.text.length(), tb);
        float high = p.b.height() * 0.64f;
        if (tb.height() > high) {
            popP.setTextSize(size * high / tb.height());
            popP.getTextBounds(p.text, 0, p.text.length(), tb);
        }
        Paint.Align align = popP.getTextAlign();
        popP.setTextAlign(Paint.Align.LEFT);
        c.drawText(p.text, p.b.centerX() - tb.exactCenterX(), p.b.centerY() - tb.exactCenterY(), popP);
        popP.setTextAlign(align);
    }

    private android.widget.PopupWindow bubble;
    private LiveGlass bubbleGlass;
    private final Object bubbleKey = new Object();
    private final Runnable bubbleGone = this::dropBubble;

    void showBubble(View scene, View cell, final String glyph) {
        dropBubble();
        if (!previewOn || skin == null || cell.getWindowToken() == null || cell.getWidth() <= 0) return;
        int[] at = new int[2], from = new int[2];
        cell.getLocationInWindow(at);
        scene.getLocationInWindow(from);
        final float kw = cell.getWidth(), kh = cell.getHeight(), pad = d * 20f;
        float bw = Math.max(d * 56f, kw * 1.2f), bh = Math.max(d * 56f, kh * 1.2f);
        final int w = (int) Math.ceil(Math.max(bw, kw) + pad * 2f), h = (int) Math.ceil(bh + kh + d * 3f + pad * 2f);
        int x = Math.round(at[0] + kw / 2f - w / 2f);
        x = Math.max(0, Math.min(x, scene.getRootView().getWidth() - w));
        final int y = Math.round(at[1] + kh + pad - h);
        final RectF key = new RectF(at[0] - x, h - pad - kh, at[0] - x + kw, h - pad);
        float left = Math.max(d * 3f, Math.min(key.centerX() - bw / 2f, w - bw - d * 3f));
        final RectF head = new RectF(left, key.top - d * 3f - bh, left + bw, key.top - d * 3f);
        final float round = d * 14f;
        float yb = head.bottom - round, yk = key.top + d * 9f, ym = (yb + yk) / 2f;
        Path stem = new Path();
        stem.moveTo(head.left, yb);
        stem.lineTo(head.right, yb);
        stem.cubicTo(head.right, ym, key.right, ym, key.right, yk);
        stem.lineTo(key.left, yk);
        stem.cubicTo(key.left, ym, head.left, ym, head.left, yb);
        stem.close();
        Path foot = new Path();
        foot.addRoundRect(key, rad, rad, Path.Direction.CW);
        final Path shape = new Path();
        shape.addRoundRect(head, round, round, Path.Direction.CW);
        shape.op(stem, Path.Op.UNION);
        shape.op(foot, Path.Op.UNION);
        if (popGlass && android.os.Build.VERSION.SDK_INT >= 33) {
            if (bubbleGlass == null) bubbleGlass = new LiveGlass();
            Canvas into = bubbleGlass.begin(w, h);
            if (glass != null) {
                View owner = this;
                while (owner.getBackground() != glass && owner.getParent() instanceof View) owner = (View) owner.getParent();
                int[] base = new int[2];
                owner.getLocationInWindow(base);
                into.save();
                into.translate(base[0] - x, base[1] - y);
                glass.draw(into);
                into.restore();
            }
            into.save();
            into.translate(from[0] - x, from[1] - y);
            scene.draw(into);
            into.restore();
            bubbleGlass.end();
        }
        final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
        ink.setTextSize(d * 34f);
        ink.setTextAlign(Paint.Align.CENTER);
        ink.setColor(skin.text);
        View sheet = new View(getContext()) {
            @Override
            protected void onDraw(Canvas c) {
                if (popGlass && bubbleGlass != null && android.os.Build.VERSION.SDK_INT >= 33 && c.isHardwareAccelerated() && bubbleGlass.ready()) {
                    c.save();
                    c.clipPath(shape);
                    bubbleGlass.draw(c, bubbleKey, head, key, round, rad, key.top + d * 9f, d, 1f, frost());
                    c.restore();
                    rim(c, shape, head.top, key.bottom, 1f);
                } else {
                    popFill.setColor(skin.pop);
                    c.drawPath(shape, popFill);
                    popRim.setColor(skin.dark ? 0xFFFFFFFF : 0xFF16202E);
                    popRim.setAlpha(skin.dark ? 90 : 36);
                    if (!skin.black) c.drawPath(shape, popRim);
                }
                c.drawText(glyph, head.centerX(), head.centerY() - (ink.ascent() + ink.descent()) / 2f, ink);
            }
        };
        bubble = new android.widget.PopupWindow(sheet, w, h);
        bubble.setTouchable(false);
        bubble.setClippingEnabled(false);
        bubble.setAnimationStyle(0);
        bubble.showAtLocation(cell, android.view.Gravity.NO_GRAVITY, x, y);
    }

    void hideBubble() {
        handler.removeCallbacks(bubbleGone);
        handler.postDelayed(bubbleGone, 70);
    }

    void dropBubble() {
        handler.removeCallbacks(bubbleGone);
        if (bubble != null) bubble.dismiss();
        bubble = null;
    }

    private void drawPops(Canvas c) {
        for (Pop p : pops) {
            if (!p.live) continue;
            float a = clamp(p.pos * 1.6f);
            if (a <= 0.01f) continue;
            float s = 0.7f + 0.3f * Math.min(1.15f, p.pos);
            c.save();
            if (popGlass) glassPop(c, p, a);
            c.translate(0f, (1f - Math.min(1f, p.pos)) * d * 10f);
            c.scale(s, s, p.key.r.centerX(), p.key.r.bottom);
            if (!popGlass) {
                popFill.setColor(skin.pop);
                popFill.setAlpha((int) (Color.alpha(skin.pop) * a));
                c.drawPath(p.path, popFill);
                popRim.setColor(skin.dark ? 0xFFFFFFFF : 0xFF16202E);
                popRim.setAlpha((int) ((skin.dark ? 90 : 36) * a));
                if (!skin.black) c.drawPath(p.path, popRim);
            }
            popP.setColor(skin.text);
            popP.setAlpha((int) (255 * a));
            int kind = p.key.kind;
            if (kind == K_DEL || kind == K_SHIFT || kind == K_ENTER) {
                iconP.setColor(skin.text);
                iconP.setAlpha((int) (255 * a));
                Icons.draw(c, kind == K_DEL ? Icons.BACK : kind == K_SHIFT ? Icons.SHIFT : enterIcon, p.b.centerX(), p.b.centerY(), Math.max(d * 8f, p.b.height() * 0.16f), iconP, kind == K_SHIFT && shift > 0);
                iconP.setAlpha(255);
            } else {
                drawPopText(c, p);
            }
            c.restore();
        }
    }

    private LiveGlass live;
    private final Paint paneP = new Paint(Paint.ANTI_ALIAS_FLAG);

    private boolean popping() {
        for (Pop p : pops) if (p.live && p.pos > 0.01f) return true;
        return altLive && altA > 0.01f;
    }

    private void record() {
        if (live == null) live = new LiveGlass();
        Canvas into = live.begin(getWidth(), getHeight());
        if (glass != null) {
            float gx = 0f, gy = 0f;
            View v = this;
            while (v.getBackground() != glass && v.getParent() instanceof View) {
                gx += v.getLeft();
                gy += v.getTop();
                v = (View) v.getParent();
            }
            into.save();
            into.translate(-gx, -gy);
            glass.draw(into);
            into.restore();
        }
        if (snowLayer != null) snowLayer.copy(into);
        if (menuBar) drawBar(into);
        else drawFoot(into);
        if (keysA > 0.01f) drawKeys(into);
        live.end();
    }

    private float frost() {
        int ink = skin.text;
        boolean darkInk = ((ink >> 16 & 255) * 3 + (ink >> 8 & 255) * 6 + (ink & 255)) / 10 < 128;
        return darkInk ? 0.3f : 0.13f;
    }

    private boolean lens(Canvas c) {
        return live != null && android.os.Build.VERSION.SDK_INT >= 33 && c.isHardwareAccelerated() && live.ready();
    }

    private void tint(Canvas c, Path shape, float a) {
        paneP.setColor(0xFFFFFFFF);
        paneP.setAlpha((int) (255 * frost() * a));
        c.drawPath(shape, paneP);
    }

    private void rim(Canvas c, Path shape, float top, float bottom, float a) {
        popRim.setShader(new LinearGradient(0f, top, 0f, bottom, new int[]{0x8CFFFFFF, 0x38FFFFFF, 0x24FFFFFF, 0x30FFFFFF, 0x66FFFFFF}, new float[]{0f, 0.2f, 0.5f, 0.8f, 1f}, Shader.TileMode.CLAMP));
        popRim.setColor(0xFF000000);
        popRim.setAlpha((int) (255 * a));
        c.drawPath(shape, popRim);
        popRim.setShader(null);
    }

    private void glassPop(Canvas c, Pop p, float a) {
        if (p.b.width() < 2f || p.b.height() < 2f) return;
        if (lens(c)) {
            c.save();
            c.clipPath(p.path);
            live.draw(c, p, p.b, p.key.r, d * 14f, rad, p.key.r.top + d * 9f, d, a, frost());
            c.restore();
        } else tint(c, p.path, a);
        rim(c, p.path, p.b.top, p.key.r.bottom, a);
    }

    private void drawAlt(Canvas c) {
        if (!altLive || altA <= 0.01f) return;
        float a = clamp(altA);
        c.save();
        if (altChars.length > 1) {
            float grow = 0.9f + 0.1f * a;
            c.scale(grow, grow, altR.centerX(), altR.bottom);
        }
        if (popGlass) {
            if (lens(c)) {
                c.save();
                c.clipPath(altPath);
                if (altChars.length > 1) live.draw(c, altR, altR, altR, altR.height() / 2f, altR.height() / 2f, altR.bottom, d, a, frost());
                else live.draw(c, altR, altR, altKey.r, d * 14f, rad, altKey.r.top + d * 9f, d, a, frost());
                c.restore();
            } else tint(c, altPath, a);
            rim(c, altPath, altR.top, altChars.length > 1 ? altR.bottom : altKey.r.bottom, a);
        } else {
            popFill.setColor(skin.pop);
            popFill.setAlpha((int) (Color.alpha(skin.pop) * a));
            c.drawPath(altPath, popFill);
            popRim.setColor(skin.dark ? 0xFFFFFFFF : 0xFF16202E);
            popRim.setAlpha((int) ((skin.dark ? 90 : 36) * a));
            if (!skin.black) c.drawPath(altPath, popRim);
        }
        int n = altChars.length;
        float size = n == 1 ? Math.min(altR.height() * 0.62f, letterSize * 1.45f) : Math.min(d * 28f, letterSize * 0.95f);
        for (int i = 0; i < n; i++) {
            float x0 = altR.left + d * 6f + i * altCw;
            float cx = n == 1 ? altR.centerX() : x0 + altCw / 2f;
            if (n > 1 && i == altSel) {
                flat.setColor(skin.mark);
                flat.setAlpha((int) (255 * a));
                tmpR.set(x0 + d * 1f, altR.top + d * 5f, x0 + altCw - d * 1f, altR.bottom - d * 5f);
                c.drawRoundRect(tmpR, d * 10f, d * 10f, flat);
            }
            popP.setTextSize(size);
            popP.setColor(n > 1 && i == altSel ? skin.onAccent : skin.text);
            popP.setAlpha((int) (255 * a));
            c.drawText(altChars[i], cx, altR.centerY() + centerOff(popP, size, "H"), popP);
        }
        c.restore();
    }

    @Override
    protected void onDetachedFromWindow() {
        for (Ptr p : ptrs) {
            handler.removeCallbacks(p.longPress);
            handler.removeCallbacks(p.repeat);
        }
        closeOver();
        super.onDetachedFromWindow();
    }
}
