package com.scboard;

import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.inputmethodservice.InputMethodService;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.InputType;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputContentInfo;
import android.webkit.MimeTypeMap;
import android.widget.FrameLayout;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class keyboardservice extends InputMethodService implements boardview.Host, ClipboardManager.OnPrimaryClipChangedListener {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService net = Executors.newSingleThreadExecutor();
    private final ExecutorService brain = Executors.newSingleThreadExecutor();
    private final ExecutorService feel = Executors.newSingleThreadExecutor();
    private android.os.Vibrator vibrator;
    private android.media.SoundPool clicks;
    private final int[] clickIds = new int[4];
    private int suggestTurn;
    private SharedPreferences prefs;
    private ClipboardManager clipboard;
    private AudioManager audio;
    private Predictor predictor;
    private ClipStore clips;
    private boardview board;
    private FrameLayout root, stage, host;
    private GlassDrawable glass;
    private Skin skin;
    private View panel;
    private String built = "";
    private int session;
    private boolean password, predictOn;
    private long lastSpace;
    private String undoFrom, undoTo;
    private final Runnable refreshRun = new Runnable() {
        public void run() {
            refresh();
        }
    };
    private final Runnable saveRun = new Runnable() {
        public void run() {
            predictor.save();
        }
    };

    private static final class Ctx {
        String cur = "", prev = "";
        boolean capNext;
    }

    private final java.util.function.Consumer<Boolean> blurWatch = on -> {
        if (this.glass != null && this.shown) applyBlur();
    };

    public void onCreate() {
        setTheme(R.style.ImeQuiet);
        super.onCreate();
        prefs = getSharedPreferences("l", MODE_PRIVATE);
        Theme.tidy(prefs);
        clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        clipboard.addPrimaryClipChangedListener(this);
        audio = (AudioManager) getSystemService(AUDIO_SERVICE);
        clicks = new android.media.SoundPool.Builder().setMaxStreams(4)
            .setAudioAttributes(new android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build();
        int[] files = {R.raw.keyclick, R.raw.delclick, R.raw.spaceclick, R.raw.enterclick};
        for (int i = 0; i < files.length; i++) clickIds[i] = clicks.load(this, files[i], 1);
        vibrator = (android.os.Vibrator) getSystemService(VIBRATOR_SERVICE);
        predictor = new Predictor(this);
        if (Build.VERSION.SDK_INT >= 31) ((android.view.WindowManager) getSystemService(WINDOW_SERVICE)).addCrossWindowBlurEnabledListener(blurWatch);
        clips = new ClipStore(this);
    }

    public void onDestroy() {
        clipboard.removePrimaryClipChangedListener(this);
        if (Build.VERSION.SDK_INT >= 31) ((android.view.WindowManager) getSystemService(WINDOW_SERVICE)).removeCrossWindowBlurEnabledListener(blurWatch);
        predictor.save();
        clicks.release();
        if (glass != null) glass.stop();
        super.onDestroy();
    }

    @Override
    public boolean onEvaluateFullscreenMode() {
        return false;
    }

    private int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private String signature() {
        return L.code(this) + "|" + prefs.getInt("theme", 0) + "|" + prefs.getString("lang", "en") + "|" + Theme.wallStamp(this)
            + "|" + prefs.getBoolean("numrow", false) + "|" + prefs.getInt("height", 1) + "|" + prefs.getInt("hscale", -1) + "|" + prefs.getBoolean("float", false)
            + "|" + prefs.getBoolean("menubar", true) + "|" + prefs.getBoolean("closearrow", true);
    }

    private Skin makeSkin() {
        boolean wall = new File(getFilesDir(), "wall").exists();
        Skin made = new Skin(this, prefs.getInt("theme", 0), wall);
        return made.black && wall ? new Skin(this, prefs.getInt("theme", 0), false) : made;
    }

    @Override
    public View onCreateInputView() {
        built = signature();
        Translator.use(L.code(this));
        skin = makeSkin();
        Bitmap wall = skin.wall ? Theme.wallpaper(this) : null;
        if (wall == null && skin.wall) skin = new Skin(this, prefs.getInt("theme", 0), false);
        Spin.tint(skin);
        if (glass != null) glass.stop();
        glass = new GlassDrawable(skin, wall, corner(), getResources().getDisplayMetrics().density);
        glass.motion(this, skin.wall ? Walls.motion(this) : null);
        board = new boardview(this, this);
        SnowLayer snowfall = new SnowLayer(this);
        board.setSnowLayer(snowfall);
        board.setGlass(glass);
        board.setNumRow(prefs.getBoolean("numrow", false));
        board.setHeightPref(prefs.getInt("height", 1));
        board.setAnim(prefs.getBoolean("anim", true));
        board.setPreview(prefs.getBoolean("preview", true));
        board.setSnow(prefs.getBoolean("snow", false));
        board.loadPrefs();
        board.setCompact(floating());
        board.setSkin(skin);
        board.setLang(prefs.getString("lang", "en"));
        if (getWindow().getWindow() != null) getWindow().getWindow().setWindowAnimations(0);
        root = new GenieFrame(this);
        root.setPadding(dp(5), 0, dp(5), 0);
        glass.extra = () -> handRow == null ? 0 : handRow.getTop();
        root.setBackground(glass);
        root.setOnApplyWindowInsetsListener((v, i) -> {
            v.setPadding(dp(5), 0, dp(5), floating() ? 0 : i.getSystemWindowInsetBottom());
            return i;
        });
        stage = new FrameLayout(this);
        stage.addView(snowfall, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        stage.addView(board, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        host = new FrameLayout(this);
        FrameLayout.LayoutParams hp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, board.totalPx() - board.barPx());
        hp.topMargin = board.barPx();
        stage.addView(host, hp);
        final FrameLayout panelHost = host;
        final boardview keys = board;
        keys.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            int want = b - t - ((FrameLayout.LayoutParams) panelHost.getLayoutParams()).topMargin;
            if (panelHost.getLayoutParams().height != want) panelHost.post(() -> {
                panelHost.getLayoutParams().height = want;
                panelHost.requestLayout();
            });
        });
        column = new android.widget.LinearLayout(this);
        column.setOrientation(android.widget.LinearLayout.VERTICAL);
        handRow = new android.widget.LinearLayout(this);
        handRow.setBaselineAligned(false);
        handRow.addView(stage, new android.widget.LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        handSide = null;
        applyHand();
        column.addView(handRow, new android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        if (floating()) column.addView(dragRow(), new android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(30)));
        root.addView(column, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        translateBar = null;
        leavingBar = null;
        boxInput = null;
        panel = null;
        animRoot = root;
        spread = false;
        final GenieFrame genie = (GenieFrame) root;
        genie.follow(on -> {
            if (animRoot != genie) return;
            if (on) aim(genie);
            if (spread == on) return;
            spread = on;
            if (floating()) {
                place();
                if (on) blurRadius(0);
                else if (!closing && !leaving && !entering) applyBlur();
            }
        });
        if (!shown && prefs.getBoolean("anim", true)) ((GenieFrame) root).veil(true);
        try {
            getWindow().getWindow().setWindowAnimations(0);
            getWindow().getWindow().setNavigationBarColor(Color.TRANSPARENT);
            if (!skin.dark) root.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        } catch (RuntimeException ignored) {
        }
        frame = new FrameLayout(this);
        frame.setClipChildren(false);
        holdHeight = 0;
        frame.addView(root, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, android.view.Gravity.BOTTOM));
        place();
        return frame;
    }

    private FrameLayout frame;
    private int holdHeight;

    private boolean floating() {
        return prefs.getBoolean("float", false);
    }

    private int corner() {
        return dp(floating() ? 36 : 26);
    }

    private int floatWidth() {
        android.util.DisplayMetrics m = getResources().getDisplayMetrics();
        return (int) (Math.min(m.widthPixels, m.heightPixels) * 0.82f);
    }

    private int floatX() {
        int reach = Math.max(0, (getResources().getDisplayMetrics().widthPixels - floatWidth()) / 2);
        return Math.max(-reach, Math.min(reach, dragging ? dragX : prefs.getInt("floatx", 0)));
    }

    private int floatY() {
        int tall = board == null ? 0 : board.totalPx() + dp(30);
        int top = Math.max(0, getResources().getDisplayMetrics().heightPixels - tall - dp(80));
        return Math.max(0, Math.min(top, dragging ? dragY : prefs.getInt("floaty", dp(60))));
    }

    private boolean dragging;
    private int dragX, dragY;

    private void aim(GenieFrame v) {
        float x = v.getWidth() - dp(6), y = v.getHeight() - dp(14);
        if (floating()) {
            int screen = getResources().getDisplayMetrics().widthPixels;
            x = screen - dp(6) - ((screen - floatWidth()) / 2 + floatX());
            y += floatY();
        }
        v.aim(x, y);
    }

    private void place() {
        android.view.Window w = getWindow().getWindow();
        if (w == null) return;
        android.view.WindowManager.LayoutParams a = w.getAttributes();
        boolean on = floating();
        boolean wide = on && spread;
        int width = on && !wide ? floatWidth() : ViewGroup.LayoutParams.MATCH_PARENT;
        int x = on && !wide ? floatX() : 0;
        int y = on && !wide ? floatY() : 0;
        if (on && root != null && frame != null) {
            FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(wide ? floatWidth() : ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, android.view.Gravity.BOTTOM | android.view.Gravity.LEFT);
            if (wide) {
                p.leftMargin = (getResources().getDisplayMetrics().widthPixels - floatWidth()) / 2 + floatX();
                p.bottomMargin = floatY();
            }
            root.setLayoutParams(p);
            frame.setMinimumHeight(wide ? Math.max(root.getHeight() + floatY() + dp(24), getResources().getDisplayMetrics().heightPixels - dp(56)) : 0);
        }
        if (a.width == width && a.x == x && a.y == y) return;
        a.setCanPlayMoveAnimation(false);
        a.width = width;
        a.height = ViewGroup.LayoutParams.WRAP_CONTENT;
        a.gravity = android.view.Gravity.BOTTOM | android.view.Gravity.CENTER_HORIZONTAL;
        a.x = x;
        a.y = y;
        w.setAttributes(a);
    }

    private boolean spread;

    private View morphing;

    private void toggleFloat() {
        stopSuck();
        leaving = false;
        leaveTurn++;
        entering = false;
        boolean glide = prefs.getBoolean("anim", true) && root != null && root.getWidth() > 0;
        int oldWidth = glide ? root.getWidth() : 0, oldHeight = glide ? root.getHeight() : 0;
        float oldLeft = windowLeft(), oldLift = floating() ? floatY() : 0;
        android.graphics.Bitmap before = glide ? GenieFrame.capture(root) : null;
        rebuild();
        if (board != null) {
            board.finishEnter();
            board.holdSnow(false);
        }
        veil(false);
        if (animRoot != null) {
            genie(animRoot, 0f);
            animRoot.setAlpha(1f);
        }
        if (before != null && animRoot != null) morph((GenieFrame) animRoot, before, oldWidth, oldHeight, oldLeft, oldLift);
        else applyBlur();
    }

    private float windowLeft() {
        return floating() ? (getResources().getDisplayMetrics().widthPixels - floatWidth()) / 2 + floatX() : 0;
    }

    private void morph(final GenieFrame v, final android.graphics.Bitmap before, int oldWidth, int oldHeight, float oldLeft, float oldLift) {
        morphing = v;
        entering = true;
        blurRadius(0);
        spread = floating();
        place();
        v.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                v.getViewTreeObserver().removeOnPreDrawListener(this);
                if (morphing != v || v.getWidth() == 0 || v.getHeight() == 0) return true;
                float lift = floating() ? floatY() : 0;
                int room = (int) Math.max(v.getHeight() + lift, oldHeight + oldLift);
                hold(room, floating() ? 0 : v.getHeight());
                float top = v.getHeight() - (oldLift - lift) - oldHeight;
                v.flow(before, oldLeft - windowLeft(), top, oldWidth, oldHeight, paced(560), () -> {
                    endMorph();
                    entering = false;
                    applyBlur();
                });
                return false;
            }
        });
    }

    private void endMorph() {
        final View v = morphing;
        if (v == null) return;
        morphing = null;
        ((GenieFrame) v).stop();
        ((GenieFrame) v).endFlow();
        spread = false;
        place();
        hold(0, 0);
        v.requestLayout();
    }

    private void revive() {
        final View v = animRoot;
        float at = v instanceof GenieFrame ? ((GenieFrame) v).progress() : 0f;
        stopSuck();
        if (at <= 0f) {
            entering = false;
            genie(v, 0f);
            applyBlur();
            return;
        }
        entering = true;
        blurRadius(0);
        suck(v, at, 0f, Math.max(220, (int) (650 * at)), () -> {
            entering = false;
            if (board != null) board.holdSnow(false);
            applyBlur();
        });
    }

    private void rebuild() {
        prefs.edit().putBoolean("float", !floating()).apply();
        setInputView(onCreateInputView());
        place();
        EditorInfo info = getCurrentInputEditorInfo();
        if (info != null) onStartInputView(info, true);
    }

    private void jiggle(float dx, float dy) {
        if (prefs.getBoolean("anim", true) && animRoot instanceof GenieFrame) ((GenieFrame) animRoot).wobble(dx, dy);
    }

    private long paced(long ms) {
        int s = Math.max(0, Math.min(100, prefs.getInt("animspeed", 85)));
        float k;
        if (s < 50) k = 6f - s * 0.1f;
        else if (s <= 85) k = 1f;
        else k = 1f - (s - 85) * (0.65f / 15f);
        return Math.max(60L, (long) (ms * k));
    }

    private View dragRow() {
        FrameLayout row = new FrameLayout(this);
        View pill = new View(this);
        pill.setBackground(Ui.solid(this, skin.text & 0x00FFFFFF | 0x90000000, 3));
        row.addView(pill, new FrameLayout.LayoutParams(dp(90), dp(5), android.view.Gravity.CENTER));
        final float[] from = new float[4];
        row.setOnTouchListener((v, e) -> {
            android.view.Window w = getWindow().getWindow();
            android.view.WindowManager.LayoutParams a = w.getAttributes();
            switch (e.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    from[0] = e.getRawX();
                    from[1] = e.getRawY();
                    from[2] = floatX();
                    from[3] = floatY();
                    dragX = (int) from[2];
                    dragY = (int) from[3];
                    dragging = true;
                    return true;
                case android.view.MotionEvent.ACTION_MOVE:
                    int wasX = floatX(), wasY = floatY();
                    dragX = (int) (from[2] + e.getRawX() - from[0]);
                    dragY = (int) (from[3] - e.getRawY() + from[1]);
                    dragX = floatX();
                    dragY = floatY();
                    if (dragX == wasX && dragY == wasY) return true;
                    place();
                    jiggle(floatX() - wasX, wasY - floatY());
                    return true;
                case android.view.MotionEvent.ACTION_UP:
                case android.view.MotionEvent.ACTION_CANCEL:
                    prefs.edit().putInt("floatx", floatX()).putInt("floaty", floatY()).apply();
                    dragging = false;
                    return true;
                default:
                    return false;
            }
        });
        return row;
    }

    private void hold(int room, int settled) {
        boolean was = holdHeight > 0;
        holdHeight = settled;
        frame.setMinimumHeight(room);
        frame.requestLayout();
        if (settled > 0) blurRadius(0);
        else if (was && !closing && !leaving && !entering) applyBlur();
    }

    private long entryDelay() {
        float scale = Math.max(android.provider.Settings.Global.getFloat(getContentResolver(), android.provider.Settings.Global.TRANSITION_ANIMATION_SCALE, 1f),
            android.provider.Settings.Global.getFloat(getContentResolver(), android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f));
        return (long) Math.max(60f, Math.min(900f, 450f * scale));
    }

    @Override
    public void onStartInputView(EditorInfo info, boolean restarting) {
        Smooth.force(this);
        super.onStartInputView(info, restarting);
        place();
        boolean reset = !restarting || !shown;
        if (!restarting && translateBar != null) {
            if (info.packageName != null && info.packageName.equals(translateApp)) focusApp();
            else closeTranslate();
        }
        session++;
        if (prefs.getBoolean("reset", false)) {
            predictor.reset();
            prefs.edit().putBoolean("reset", false).apply();
        }
        if (!signature().equals(built) || board == null) setInputView(onCreateInputView());
        board.setAnim(prefs.getBoolean("anim", true));
        board.setPreview(prefs.getBoolean("preview", true));
        board.setSnow(prefs.getBoolean("snow", false));
        board.loadPrefs();
        applyHand();
        applyBlur();
        clips.importRecent(this::scheduleRefresh);
        if (reset) {
            closePanel(false);
            board.closeTools();
            board.clearStatus();
        }
        int cls = info.inputType & InputType.TYPE_MASK_CLASS;
        int var = info.inputType & InputType.TYPE_MASK_VARIATION;
        password = (cls == InputType.TYPE_CLASS_TEXT && (var == InputType.TYPE_TEXT_VARIATION_PASSWORD || var == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD || var == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD))
            || (cls == InputType.TYPE_CLASS_NUMBER && var == InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        if (password) closeTranslate();
        predictOn = prefs.getBoolean("predict", true) && cls == InputType.TYPE_CLASS_TEXT && !password
            && var != InputType.TYPE_TEXT_VARIATION_URI && var != InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
            && var != InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS && (info.inputType & InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS) == 0;
        boolean numeric = cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE || cls == InputType.TYPE_CLASS_DATETIME;
        board.setPad(!numeric ? 0 : cls == InputType.TYPE_CLASS_PHONE ? 2 : cls == InputType.TYPE_CLASS_DATETIME ? 3 : 1);
        if (reset) board.jumpPage(numeric ? boardview.PAGE_PAD : 0);
        int enterIcon = Icons.ENTER;
        int action = info.imeOptions & EditorInfo.IME_MASK_ACTION;
        boolean multi = (info.inputType & InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0;
        if ((info.imeOptions & EditorInfo.IME_FLAG_NO_ENTER_ACTION) == 0 && !multi) {
            if (action == EditorInfo.IME_ACTION_GO) enterIcon = Icons.GO;
            else if (action == EditorInfo.IME_ACTION_SEARCH) enterIcon = Icons.SEARCH;
            else if (action == EditorInfo.IME_ACTION_SEND) enterIcon = Icons.SEND;
            else if (action == EditorInfo.IME_ACTION_NEXT) enterIcon = Icons.NEXT;
            else if (action == EditorInfo.IME_ACTION_DONE) enterIcon = Icons.CHECK;
        }
        board.setEnterIcon(enterIcon);
        boolean address = cls == InputType.TYPE_CLASS_TEXT && var == InputType.TYPE_TEXT_VARIATION_URI;
        behindField = address && action == EditorInfo.IME_ACTION_GO;
        root.requestLayout();
        InputConnection ic = getCurrentInputConnection();
        boolean caps = prefs.getBoolean("autocap", false) && ic != null && cls == InputType.TYPE_CLASS_TEXT && !password && ic.getCursorCapsMode(info.inputType) != 0;
        board.setShift(caps ? 1 : 0);
        if (!shown) {
            root.setTranslationY(0f);
            if (prefs.getBoolean("anim", true)) {
                entering = true;
                board.finishEnter();
                root.setAlpha(0f);
                blurRadius(0);
            } else {
                board.playEnter();
                root.setAlpha(1f);
            }
        }
        if (shown && !closing && !entering) veil(false);
        onPrimaryClipChanged();
        scheduleRefresh();
        Updater.check(this, () -> {});
    }

    @Override
    public void onFinishInputView(boolean finishing) {
        behindField = false;
        focusApp();
        handler.removeCallbacks(refreshRun);
        closePanel(false);
        if (board != null) board.releaseAll();
        predictor.save();
        super.onFinishInputView(finishing);
    }

    @Override
    public void onUpdateSelection(int os, int oe, int ns, int ne, int cs, int ce) {
        super.onUpdateSelection(os, oe, ns, ne, cs, ce);
        unlinkDeleted();
        if (composed && ns == 0 && ne == 0 && translateBar != null && os > 0) {
            composed = false;
            done = "";
            translateBar.box.setText("");
        } else if (boxInput != null && (os != ns || oe != ne) && !(ns == 0 && ne == 0)
                && SystemClock.uptimeMillis() - wroteAt > 500 && (cs < 0 || ns != ce || ne != ce)) {
            appTapped();
        }
        scheduleRefresh();
    }

    @Override
    public void onViewClicked(boolean focusChanged) {
        super.onViewClicked(focusChanged);
        appTapped();
    }

    @Override
    public boolean onShowInputRequested(int flags, boolean configChange) {
        if (!configChange && isInputViewShown()) appTapped();
        return super.onShowInputRequested(flags, configChange);
    }

    private void appTapped() {
        if (translateBar == null) return;
        if (searching) {
            endSearch(false);
            return;
        }
        if (panel instanceof TranslatePanel) closePanel(true);
        focusApp();
    }

    private void focusApp() {
        if (boxInput == null) return;
        handler.removeCallbacks(translateRun);
        InputConnection real = super.getCurrentInputConnection();
        if (real != null && composed) real.finishComposingText();
        EditorInfo editor = getCurrentInputEditorInfo();
        linked = composed ? lastResult : null;
        linkedField = editor == null ? 0 : editor.fieldId;
        anchor(appText(real));
        composed = false;
        done = "";
        boxInput = null;
        translateBar.active(false);
        scheduleRefresh();
    }

    private String linked, lastResult;
    private int linkedField;

    private android.view.inputmethod.ExtractedText appText(InputConnection real) {
        if (real == null) return null;
        android.view.inputmethod.ExtractedText text = real.getExtractedText(new android.view.inputmethod.ExtractedTextRequest(), 0);
        return text == null || text.text == null ? null : text;
    }

    private String before, after;

    private void anchor(android.view.inputmethod.ExtractedText text) {
        before = null;
        after = null;
        if (linked == null || text == null) return;
        String all = text.text.toString();
        int at = all.lastIndexOf(linked);
        if (at < 0) return;
        before = all.substring(0, at);
        after = all.substring(at + linked.length());
    }

    private void relink(InputConnection real) {
        android.view.inputmethod.ExtractedText text = appText(real);
        if (linked != null && text != null) {
            int at = text.text.toString().lastIndexOf(linked);
            if (at >= 0) {
                int start = text.startOffset + at, end = start + linked.length();
                wroteAt = SystemClock.uptimeMillis();
                real.setSelection(end, end);
                real.setComposingRegion(start, end);
                composed = true;
                done = translateBar.box.getText().toString();
            }
        }
        linked = null;
    }

    private void unlinkDeleted() {
        if (boxInput != null || linked == null || translateBar == null) return;
        EditorInfo editor = getCurrentInputEditorInfo();
        if (editor == null || editor.fieldId != linkedField) return;
        android.view.inputmethod.ExtractedText text = appText(super.getCurrentInputConnection());
        if (text == null || before == null) return;
        String all = text.text.toString();
        String now;
        if (all.length() >= before.length() + after.length() && all.startsWith(before) && all.endsWith(after)) {
            now = all.substring(before.length(), all.length() - after.length());
        } else if (all.isEmpty()) {
            now = "";
        } else {
            if (all.contains(linked)) anchor(text);
            return;
        }
        if (now.startsWith(linked)) return;
        String old = linked, fresh = now;
        int max = Math.min(old.length(), fresh.length()), head = 0, tail = 0;
        while (head < max && old.charAt(head) == fresh.charAt(head)) head++;
        while (tail < max - head && old.charAt(old.length() - 1 - tail) == fresh.charAt(fresh.length() - 1 - tail)) tail++;
        if (!now.isEmpty() && fresh.length() != head + tail) return;
        String source = translateBar.box.getText().toString();
        int removed = old.length() - head - tail;
        int count = now.isEmpty() ? source.length() : Math.min(removed, source.length());
        int start = tail == 0 ? source.length() - count : Math.round(head * (float) source.length() / old.length());
        start = Math.max(0, Math.min(start, source.length() - count));
        String left = source.substring(0, start) + source.substring(start + count);
        linked = now.isEmpty() ? null : now;
        translateBar.box.setText(left);
        translateBar.box.setSelection(translateBar.box.length());
    }

    private void focusBox() {
        if (translateBar == null) return;
        if (searching) {
            endSearch(false);
            return;
        }
        boolean picking = panel instanceof TranslatePanel;
        if (picking) closePanel(true);
        if (boxInput == null) {
            InputConnection real = super.getCurrentInputConnection();
            if (real != null) real.finishComposingText();
            relink(real);
            boxInput = translateBar.box.onCreateInputConnection(new EditorInfo());
            translateBar.box.requestFocus();
            translateBar.active(true);
        }
        if (picking) done = "";
        if (picking) translateBox(false);
        scheduleRefresh();
    }

    private void scheduleRefresh() {
        handler.removeCallbacks(refreshRun);
        handler.postDelayed(refreshRun, board != null && board.repeating() ? 180 : 28);
        handler.removeCallbacks(saveRun);
        handler.postDelayed(saveRun, 6000);
    }

    private boolean wordChar(char c) {
        return Character.isLetter(c) || c == '\'' || c == '\u2019';
    }

    private Ctx parse(String s) {
        Ctx x = new Ctx();
        int e = s.length();
        int i = e;
        while (i > 0 && wordChar(s.charAt(i - 1))) i--;
        x.cur = s.substring(i);
        int j = i;
        boolean sentenceStart = false;
        while (j > 0 && (s.charAt(j - 1) == ' ' || s.charAt(j - 1) == ',' || s.charAt(j - 1) == ';' || s.charAt(j - 1) == ':')) j--;
        if (j == 0) sentenceStart = true;
        else {
            char t = s.charAt(j - 1);
            if (t == '.' || t == '!' || t == '?' || t == '\n') sentenceStart = true;
        }
        if (!sentenceStart) {
            int k = j;
            while (k > 0 && wordChar(s.charAt(k - 1))) k--;
            x.prev = s.substring(k, j);
        }
        x.capNext = sentenceStart;
        return x;
    }

    private Ctx context(InputConnection ic) {
        CharSequence t = ic.getTextBeforeCursor(120, 0);
        return parse(t == null ? "" : t.toString());
    }

    private final Pinyin pinyin = new Pinyin();
    private int zhPage;
    private String zhTyped = "";

    private boolean chinese() {
        return board != null && board.keyboard().equals("zh");
    }

    private String latin(InputConnection ic) {
        CharSequence t = ic.getTextBeforeCursor(40, 0);
        if (t == null) return "";
        int i = t.length();
        while (i > 0 && ((t.charAt(i - 1) | 32) >= 'a' && (t.charAt(i - 1) | 32) <= 'z' || Pinyin.zhuyin(t.charAt(i - 1)))) i--;
        return t.subSequence(i, t.length()).toString();
    }

    private void commitHan(InputConnection ic, String word, int used) {
        String typed = latin(ic);
        ic.beginBatchEdit();
        ic.deleteSurroundingText(typed.length(), 0);
        ic.commitText(word + typed.substring(Math.min(used, typed.length())), 1);
        ic.endBatchEdit();
        zhPage = 0;
    }

    private void suggestHan(InputConnection ic, final int turn) {
        final String typed = latin(ic);
        if (!typed.equals(zhTyped)) zhPage = 0;
        zhTyped = typed;
        final int room = Math.max(3, Math.min(5, prefs.getInt("sugn", 4))) - 1;
        brain.execute(() -> {
            java.util.ArrayList<String> all = new java.util.ArrayList<>(pinyin.find(this, typed).keySet());
            handler.post(() -> {
                if (turn != suggestTurn || board == null) return;
                java.util.ArrayList<String> show = new java.util.ArrayList<>();
                if (!all.isEmpty()) {
                    if (zhPage * room >= all.size()) zhPage = 0;
                    show.addAll(all.subList(zhPage * room, Math.min(all.size(), zhPage * room + room)));
                    if (all.size() > room) show.add("\u203a");
                }
                board.force(!show.isEmpty());
                board.setSuggestions(show);
            });
        });
    }

    private int tail(InputConnection ic, int letters) {
        if (letters <= 0) return 0;
        CharSequence t = ic.getTextBeforeCursor(letters * 2, 0);
        if (t == null) return 0;
        int at = t.length();
        for (int i = 0; i < letters && at > 0; i++) at -= Character.charCount(Character.codePointBefore(t, at));
        return t.length() - at;
    }

    private void refresh() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null || board == null) return;
        final Ctx c = context(ic);
        final int turn = ++suggestTurn;
        if (!chinese()) board.force(false);
        if (!predictOn) {
            board.force(false);
            board.setSuggestions(null);
        } else if (chinese()) {
            suggestHan(ic, turn);
        } else {
            predictor.use(board.keyboard());
            brain.execute(() -> {
                final java.util.ArrayList<String> words = predictor.suggest(c.prev, c.cur, c.capNext);
                words.removeIf(predictor::foreign);
                EmojiHint.add(words, c.cur.isEmpty() ? c.prev : c.cur);
                handler.post(() -> {
                    if (turn == suggestTurn && board != null) board.setSuggestions(words);
                });
            });
        }
        refreshClip(c.cur);
        if (prefs.getBoolean("autocap", false) && board.getShift() == 0 && !password && board.getPage() == 0) {
            EditorInfo ei = getCurrentInputEditorInfo();
            if (ei != null && (ei.inputType & InputType.TYPE_MASK_CLASS) == InputType.TYPE_CLASS_TEXT && ic.getCursorCapsMode(ei.inputType) != 0) board.setShift(1);
        }
    }

    private String thumbKey;
    private Bitmap thumbImage;

    private void refreshClip(String current) {
        clipLabel = null;
        Bitmap preview = null;
        if (!isPasswordField() && current.isEmpty()) {
            java.util.ArrayList<ClipStore.Item> all = clips.list();
            if (!all.isEmpty()) {
                ClipStore.Item top = all.get(0);
                String key = top.media() ? top.f : top.t;
                long now = android.os.SystemClock.uptimeMillis();
                if (!key.equals(clipKey)) {
                    clipKey = key;
                    clipAt = now;
                    clipUsed = key.equals(prefs.getString("clipDone", ""));
                }
                if (!clipUsed && now - clipAt < 600000) {
                    clipItem = top;
                    String text = top.video() ? L.t(keyboardservice.this, "Video") : top.media() ? L.t(keyboardservice.this, "Screenshot") : top.t.replace('\n', ' ').trim();
                    clipLabel = text.length() > 80 ? text.substring(0, 80) : text;
                    if (clipLabel.isEmpty()) clipLabel = null;
                    if (top.media()) {
                        if (!top.f.equals(thumbKey)) {
                            thumbKey = top.f;
                            thumbImage = clips.thumb(top);
                        }
                        preview = thumbImage;
                    }
                }
            }
        }
        board.setClip(clipLabel, preview);
    }

    private void learnBefore(InputConnection ic) {
        if (!predictOn) return;
        Ctx c = context(ic);
        if (!chinese() && !c.cur.isEmpty() && prefs.getBoolean("learn", true)) predictor.learn(c.prev, c.cur);
    }

    @Override
    public void type(String s) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        undoTo = null;
        String fixed = null, typed = null;
        if (s.length() == 1 && !wordChar(s.charAt(0))) {
            if (".,!?;:".indexOf(s.charAt(0)) >= 0) {
                typed = context(ic).cur;
                fixed = fix(ic, typed);
            }
            learnBefore(ic);
        }
        ic.commitText(s, 1);
        if (fixed != null) keepUndo(typed, fixed + s);
        scheduleRefresh();
    }

    @Override
    public void space() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        long now = SystemClock.uptimeMillis();
        if (predictOn && chinese()) {
            String pending = latin(ic);
            java.util.Iterator<java.util.Map.Entry<String, Integer>> first = pinyin.find(this, pending).entrySet().iterator();
            if (first.hasNext()) {
                java.util.Map.Entry<String, Integer> top = first.next();
                commitHan(ic, top.getKey(), top.getValue());
                scheduleRefresh();
                return;
            }
        }
        CharSequence t = ic.getTextBeforeCursor(120, 0);
        String s = t == null ? "" : t.toString();
        undoTo = null;
        String typed = parse(s).cur;
        String fixed = fix(ic, typed);
        if (fixed != null) s = s.substring(0, s.length() - typed.length()) + fixed;
        if (predictOn) {
            Ctx c = parse(s);
            if (!chinese() && !c.cur.isEmpty() && prefs.getBoolean("learn", true)) predictor.learn(c.prev, c.cur);
        }
        if (now - lastSpace < 450 && s.length() >= 2 && s.endsWith(" ") && Character.isLetterOrDigit(s.charAt(s.length() - 2)) && prefs.getBoolean("dotspace", true)) {
            ic.beginBatchEdit();
            ic.deleteSurroundingText(1, 0);
            ic.commitText(". ", 1);
            ic.endBatchEdit();
            lastSpace = 0;
        } else {
            ic.commitText(" ", 1);
            lastSpace = now;
            if (fixed != null) keepUndo(typed, fixed + " ");
        }
        scheduleRefresh();
    }

    @Override
    public void backspace() {
        if (undo()) {
            scheduleRefresh();
            return;
        }
        if (searching) erase(searchField);
        else if (boxInput != null) erase(translateBar.box);
        else wipe();
        scheduleRefresh();
    }

    private void wipe() {
        InputConnection ic = getCurrentInputConnection();
        EditorInfo info = getCurrentInputEditorInfo();
        if (ic == null) return;
        CharSequence picked = ic.getSelectedText(0);
        CharSequence left = ic.getTextBeforeCursor(32, 0);
        if (info == null || info.inputType == InputType.TYPE_NULL || (picked != null && picked.length() > 0) || left == null || left.length() == 0) {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL);
            return;
        }
        android.icu.text.BreakIterator marks = android.icu.text.BreakIterator.getCharacterInstance();
        marks.setText(left.toString());
        int start = marks.preceding(left.length());
        ic.deleteSurroundingText(left.length() - Math.max(0, start), 0);
    }

    @Override
    public boolean canDelete() {
        if (searching) return searchField.getSelectionEnd() > 0;
        if (boxInput != null) return translateBar.box.getSelectionEnd() > 0;
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return false;
        EditorInfo info = getCurrentInputEditorInfo();
        if (info == null || info.inputType == InputType.TYPE_NULL) return true;
        CharSequence picked = ic.getSelectedText(0);
        if (picked != null && picked.length() > 0) return true;
        CharSequence left = ic.getTextBeforeCursor(2, 0);
        return left != null && left.length() > 0;
    }

    @Override
    public void enter() {
        undoTo = null;
        if (searching) return;
        if (boxInput != null) {
            if (translateBar.box.length() > 0) {
                translateBox(true);
                return;
            }
            closeTranslate(true);
        }
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) learnBefore(ic);
        if (!sendDefaultEditorAction(true)) sendKeyChar('\n');
        scheduleRefresh();
    }

    @Override
    public void cursor(int dir) {
        undoTo = null;
        if (boxInput != null) {
            android.widget.EditText box = translateBar.box;
            box.setSelection(Math.max(0, Math.min(box.length(), box.getSelectionStart() + dir)));
            return;
        }
        if (atEdge(dir)) return;
        sendDownUpKeyEvents(dir < 0 ? KeyEvent.KEYCODE_DPAD_LEFT : KeyEvent.KEYCODE_DPAD_RIGHT);
    }

    private String fix(InputConnection ic, String typed) {
        if (!predictOn || typed.isEmpty()) return null;
        String kb = board.keyboard();
        if (!kb.equals("en") && !kb.equals("id")) return null;
        String fixed = predictor.correct(typed, prefs.getInt("autofix", 1));
        if (fixed == null) return null;
        ic.beginBatchEdit();
        ic.deleteSurroundingText(tail(ic, typed.length()), 0);
        ic.commitText(fixed, 1);
        ic.endBatchEdit();
        return fixed;
    }

    private void keepUndo(String from, String to) {
        undoFrom = from;
        undoTo = to;
    }

    private boolean undo() {
        if (undoTo == null) return false;
        String to = undoTo;
        undoTo = null;
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return false;
        CharSequence before = ic.getTextBeforeCursor(to.length(), 0);
        CharSequence selected = ic.getSelectedText(0);
        if (before == null || !to.contentEquals(before) || (selected != null && selected.length() > 0)) return false;
        ic.beginBatchEdit();
        ic.deleteSurroundingText(to.length(), 0);
        ic.commitText(undoFrom, 1);
        ic.endBatchEdit();
        predictor.learn("", undoFrom);
        predictor.learn("", undoFrom);
        return true;
    }

    private boolean atEdge(int dir) {
        InputConnection ic = getCurrentInputConnection();
        EditorInfo ei = getCurrentInputEditorInfo();
        if (ic == null || ei == null || ei.inputType == InputType.TYPE_NULL) return false;
        CharSequence selected = ic.getSelectedText(0);
        if (selected != null && selected.length() > 0) return false;
        CharSequence side = dir < 0 ? ic.getTextBeforeCursor(1, 0) : ic.getTextAfterCursor(1, 0);
        return side != null && side.length() == 0;
    }

    private void commitSpaced(InputConnection ic, String text) {
        CharSequence after = ic.getTextAfterCursor(1, 0);
        ic.beginBatchEdit();
        if (after != null && after.length() > 0 && after.charAt(0) == ' ') ic.deleteSurroundingText(0, 1);
        ic.commitText(text + " ", 1);
        ic.endBatchEdit();
    }

    @Override
    public void pick(String word) {
        undoTo = null;
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        if (word.equals(clipLabel)) {
            ClipStore.Item item = clipItem;
            dismissClip();
            pasteItem(item);
            scheduleRefresh();
            return;
        }
        if (EmojiHint.is(word)) {
            CharSequence before = ic.getTextBeforeCursor(1, 0);
            boolean glued = before != null && before.length() > 0 && !Character.isWhitespace(before.charAt(0));
            commitSpaced(ic, glued ? " " + word : word);
            lastSpace = 0;
            scheduleRefresh();
            return;
        }
        if (chinese()) {
            if (word.equals("\u203a")) {
                zhPage++;
            } else {
                Integer used = pinyin.find(this, latin(ic)).get(word);
                if (used != null) commitHan(ic, word, used);
            }
            scheduleRefresh();
            return;
        }
        Ctx c = context(ic);
        ic.beginBatchEdit();
        int old = tail(ic, c.cur.length());
        if (old > 0) ic.deleteSurroundingText(old, 0);
        commitSpaced(ic, word);
        ic.endBatchEdit();
        if (prefs.getBoolean("learn", true)) predictor.learn(c.prev, word);
        lastSpace = 0;
        scheduleRefresh();
    }

    @Override
    public void tick(int kind) {
        final boolean sound = kind != 4 && prefs.getBoolean("sound", true);
        final boolean buzz = kind != 5 && prefs.getBoolean("vibrate", true) && vibrator != null && vibrator.hasVibrator();
        if (!sound && !buzz) return;
        final int click = kind == 5 ? clickIds[1] : kind >= 1 && kind <= 3 ? clickIds[kind] : clickIds[0];
        final float volume = prefs.getInt("sndvol", 100) / 100f;
        final float rate = new float[]{0.8f, 1f, 1.25f}[Math.max(0, Math.min(2, prefs.getInt("sndtone", 1)))];
        final int set = prefs.getInt("vibms", 14) * 2;
        final int ms = kind == 4 ? 28 : 18 + set;
        feel.execute(() -> {
            if (sound) clicks.play(click, volume, volume, 1, 0, rate);
            if (buzz) {
                int strength = vibrator.hasAmplitudeControl() ? 255 : android.os.VibrationEffect.DEFAULT_AMPLITUDE;
                vibrator.vibrate(android.os.VibrationEffect.createOneShot(ms, strength),
                    android.os.VibrationAttributes.createForUsage(android.os.VibrationAttributes.USAGE_ALARM));
            }
        });
    }

    private View animRoot;
    private boolean closing, shown, entering, behindField, leaving, gone;
    private int leaveTurn;
    @Override
    public void onComputeInsets(InputMethodService.Insets out) {
        super.onComputeInsets(out);
        if (root == null || !isInputViewShown() || root.getHeight() == 0) return;
        int[] at = new int[2];
        View parent = (View) root.getParent();
        if (parent == null) return;
        parent.getLocationInWindow(at);
        at[0] += root.getLeft();
        at[1] += root.getTop();
        boolean behind = behindField && prefs.getBoolean("behind", false) && clear("bgclear", 57) > 0;
        int reserved = behind || floating() ? getWindow().getWindow().getDecorView().getHeight() : at[1];
        if (!behind && !floating() && holdHeight > 0 && frame != null) {
            int[] edge = new int[2];
            frame.getLocationInWindow(edge);
            reserved = edge[1] + frame.getHeight() - holdHeight;
        }
        if (!behind && !floating()) {
            int tall = holdHeight > 0 ? holdHeight : root.getHeight();
            reserved = Math.max(0, Math.min(reserved, getWindow().getWindow().getDecorView().getHeight() - tall));
        }
        out.contentTopInsets = reserved;
        out.visibleTopInsets = reserved;
        out.touchableInsets = InputMethodService.Insets.TOUCHABLE_INSETS_REGION;
        out.touchableRegion.set(at[0], at[1], at[0] + root.getWidth(), at[1] + root.getHeight());
    }

    private void applyBlur() {
        boolean flat = skin.black;
        boolean on = !flat && prefs.getBoolean("glass", true);
        glass.see = Math.round(255 * (1f - clear("bgclear", 57) / 100f));
        if (board != null) board.setSolid(1f - clear("keyclear", 56) / 100f);
        glass.setLiquid(on);
        if (board != null) {
            board.setLiquid(on);
            board.setPopGlass(prefs.getBoolean("glass", true));
        }
        glass.invalidateSelf();
        if (root != null) root.requestLayout();
        if (android.os.Build.VERSION.SDK_INT < 31) return;
        try {
            android.view.Window w = getWindow().getWindow();
            android.graphics.drawable.GradientDrawable shape = new android.graphics.drawable.GradientDrawable();
            shape.setColor(0x01FFFFFF);
            float r = corner();
            shape.setCornerRadius(r);
            w.setBackgroundDrawable(shape);
            blurRadius(!entering && blurAllowed() ? blurSize() : 0);
            if (animRoot != null) animRoot.invalidate();
        } catch (RuntimeException ignored) {
        }
    }

    private int clear(String key, int def) {
        return prefs.getInt(key, skin.black ? 0 : def);
    }

    private int blurSize() {
        return dp(clear("blur", 10) * 0.6f);
    }

    private boolean blurAllowed() {
        return android.os.Build.VERSION.SDK_INT >= 31 && ((android.view.WindowManager) getSystemService(WINDOW_SERVICE)).isCrossWindowBlurEnabled();
    }

    private final android.os.Handler animHandler = new android.os.Handler(android.os.Looper.getMainLooper());

    private int blurNow;
    private android.animation.ValueAnimator blurAnim;

    private void blurRadius(int radius) {
        if (android.os.Build.VERSION.SDK_INT < 31) return;
        if (blurAnim != null) blurAnim.cancel();
        blurAnim = android.animation.ValueAnimator.ofInt(blurNow, radius);
        blurAnim.setDuration(prefs.getBoolean("anim", true) ? (radius == 0 ? 90 : 240) : 0);
        blurAnim.addUpdateListener(a -> {
            android.view.Window w = getWindow().getWindow();
            if (w == null) return;
            blurNow = (int) a.getAnimatedValue();
            w.setBackgroundBlurRadius(blurNow);
        });
        blurAnim.start();
    }

    private void veil(boolean on) {
        if (animRoot instanceof GenieFrame) ((GenieFrame) animRoot).veil(on);
    }

    private void genie(View v, float t) {
        if (v instanceof GenieFrame) ((GenieFrame) v).setGenie(t);
    }

    private void suck(View v, float from, float to, int ms, Runnable end) {
        if (board != null) board.settle();
        if (v instanceof GenieFrame) ((GenieFrame) v).play(from, to, paced(ms), end);
        else end.run();
    }

    private void stopSuck() {
        endMorph();
        animHandler.removeCallbacksAndMessages(null);
        if (animRoot instanceof GenieFrame) ((GenieFrame) animRoot).stop();
        closing = false;
    }

    private Object backCallback;

    private void watchBack(boolean on) {
        if (android.os.Build.VERSION.SDK_INT < 33) return;
        try {
            android.window.OnBackInvokedDispatcher dispatcher = getWindow().getOnBackInvokedDispatcher();
            if (backCallback != null) dispatcher.unregisterOnBackInvokedCallback((android.window.OnBackInvokedCallback) backCallback);
            backCallback = null;
            if (on) {
                android.window.OnBackInvokedCallback callback = this::closeAnimated;
                dispatcher.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_OVERLAY, callback);
                backCallback = callback;
            }
        } catch (RuntimeException ignored) {
        }
    }

    @Override
    public void showWindow(boolean showInput) {
        gone = false;
        Smooth.force(this);
        if ((leaving || closing || shown && animRoot instanceof GenieFrame && ((GenieFrame) animRoot).progress() > 0f) && animRoot != null) {
            leaving = false;
            leaveTurn++;
            revive();
        }
        if (!shown && animRoot != null && prefs.getBoolean("anim", true)) {
            entering = true;
            animRoot.setAlpha(0f);
            blurRadius(0);
        }
        super.showWindow(showInput);
    }

    @Override
    public void hideWindow() {
        if (leaving || closing) return;
        if (animRoot != null && shown && !gone && !closing && prefs.getBoolean("anim", true)) {
            leaving = true;
            final int turn = ++leaveTurn;
            stopSuck();
            blurRadius(0);
            suck(animRoot, animRoot instanceof GenieFrame ? ((GenieFrame) animRoot).progress() : 0f, 1f, 350, () -> {
                if (turn != leaveTurn) return;
                leaving = false;
                gone = true;
                hideWindow();
            });
            return;
        }
        if (animRoot != null) {
            animRoot.setAlpha(0f);
            blurRadius(0);
        }
        super.hideWindow();
    }

    @Override
    public void onWindowShown() {
        super.onWindowShown();
        place();
        watchBack(true);
        stopSuck();
        final View v = animRoot;
        if (v == null) return;
        boolean veiled = v instanceof GenieFrame && ((GenieFrame) v).veiled();
        boolean again = shown && !veiled;
        shown = true;
        if (board != null) board.holdSnow(false);
        if (again || !prefs.getBoolean("anim", true)) {
            entering = false;
            veil(false);
            genie(v, 0f);
            v.setAlpha(1f);
            applyBlur();
            return;
        }
        entering = true;
        if (board != null) board.holdSnow(true);
        veil(true);
        v.setAlpha(1f);
        blurRadius(0);
        animHandler.postDelayed(() -> {
            suck(v, 1f, 0f, 650, () -> {
                entering = false;
                if (board != null) board.holdSnow(false);
                applyBlur();
                if (floating()) jiggle(0f, dp(14));
            });
            animHandler.postDelayed(() -> {
                if (blurAllowed() && !spread) blurRadius(blurSize());
            }, paced(500));
        }, entryDelay());
    }

    @Override
    public void onWindowHidden() {
        super.onWindowHidden();
        if (glass != null) glass.stop();
        closeTranslate();
        watchBack(false);
        stopSuck();
        if (animRoot != null) genie(animRoot, 0f);
        shown = false;
        entering = false;
        veil(prefs.getBoolean("anim", true));
    }

    private void closeAnimated() {
        final View v = animRoot;
        if (v == null || !prefs.getBoolean("anim", true)) {
            requestHideSelf(0);
            return;
        }
        if (closing) return;
        stopSuck();
        closing = true;
        blurRadius(0);
        if (board != null) {
            board.finishEnter();
            board.holdSnow(true);
        }
        suck(v, v instanceof GenieFrame ? ((GenieFrame) v).progress() : 0f, 1f, 700, () -> {
            animHandler.postDelayed(() -> {
                closing = false;
                gone = true;
                requestHideSelf(0);
                hideWindow();
            }, 80);
        });
    }

    @Override
    public boolean onKeyDown(int code, android.view.KeyEvent event) {
        if (code == android.view.KeyEvent.KEYCODE_BACK && isInputViewShown()) {
            closeAnimated();
            return true;
        }
        return super.onKeyDown(code, event);
    }

    @Override
    public void hide() {
        closeAnimated();
    }

    @Override
    public void closeMenu() {
        if (panel instanceof TranslatePanel) finishPick();
        else if (panel != null) closePanel(true);
        else closeTranslate(true);
    }

    @Override
    public void tool(int id) {
        switch (id) {
            case boardview.T_EMOJI:
                openEmoji();
                break;
            case boardview.T_HAND:
                prefs.edit().putInt("hand", (prefs.getInt("hand", 0) + 1) % 3).apply();
                applyHand();
                break;
            case boardview.T_FLOAT:
                toggleFloat();
                break;
            case boardview.T_TRANSLATE:
                openTranslate();
                break;
            case boardview.T_LANG:
                openKeyboards();
                break;
            case boardview.T_CLIP:
                openClips();
                break;
            case boardview.T_LOOK:
                openLook();
                break;
            default:
                startActivity(new Intent(this, settingsactivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                break;
        }
    }

    private String clipKey, clipLabel;
    private ClipStore.Item clipItem;
    private long clipAt;
    private boolean clipUsed;

    private TranslateBar translateBar;
    private String translateApp;
    private long wroteAt;
    private InputConnection boxInput;
    private android.widget.LinearLayout column;
    private boolean composed;
    private String done = "";
    private final Runnable translateRun = () -> translateBox(false);

    @Override
    public InputConnection getCurrentInputConnection() {
        return boxInput != null ? boxInput : super.getCurrentInputConnection();
    }

    private void openTranslate() {
        if (password) return;
        closePanel(false);
        showBar("");
    }

    private void showBar(String text) {
        EditorInfo editor = getCurrentInputEditorInfo();
        translateApp = editor == null ? null : editor.packageName;
        boolean fresh = translateBar == null;
        if (translateBar != null) column.removeView(translateBar);
        dropLeaving();
        translateBar = new TranslateBar(this, skin, Translator.nameOf(prefs.getString("from", "auto")), Translator.nameOf(prefs.getString("lang", "en")), new TranslateBar.Listener() {
            public void source() {
                pickLanguage(true);
            }

            public void target() {
                pickLanguage(false);
            }

            public void swap() {
                swapLanguages();
            }

            public void changed() {
                handler.removeCallbacks(translateRun);
                handler.postDelayed(translateRun, 550);
                scheduleRefresh();
            }

            public void focus() {
                focusBox();
            }
        });
        column.addView(translateBar, 0);
        boxInput = translateBar.box.onCreateInputConnection(new EditorInfo());
        translateBar.box.append(text);
        board.setSticky(true);
        if (fresh) expand(translateBar);
        scheduleRefresh();
    }

    private View leavingBar;
    private android.animation.ValueAnimator barAnim;

    private void dropLeaving() {
        View old = leavingBar;
        leavingBar = null;
        if (barAnim != null) barAnim.cancel();
        barAnim = null;
        if (old != null) column.removeView(old);
        if (frame != null) hold(0, 0);
    }

    private void expand(final View bar) {
        if (!prefs.getBoolean("anim", true) || column.getWidth() == 0) return;
        bar.measure(View.MeasureSpec.makeMeasureSpec(column.getWidth(), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int full = bar.getMeasuredHeight();
        int target = root.getHeight() + full;
        bar.getLayoutParams().height = 0;
        bar.setAlpha(0f);
        hold(target, target);
        slide(bar, 0, full, () -> {
            bar.getLayoutParams().height = ViewGroup.LayoutParams.WRAP_CONTENT;
            bar.requestLayout();
            hold(0, 0);
        });
    }

    private void slide(final View bar, int from, final int to, final Runnable end) {
        if (barAnim != null) barAnim.cancel();
        final float max = Math.max(1, Math.max(from, to));
        barAnim = android.animation.ValueAnimator.ofInt(from, to);
        barAnim.setDuration(240);
        barAnim.setInterpolator(new DecelerateInterpolator(1.8f));
        barAnim.addUpdateListener(a -> {
            int height = (int) a.getAnimatedValue();
            bar.getLayoutParams().height = height;
            bar.setAlpha(height / max);
            bar.requestLayout();
        });
        barAnim.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                end.run();
            }
        });
        barAnim.start();
    }

    private void closeTranslate() {
        closeTranslate(false);
    }

    private void closeTranslate(boolean animate) {
        handler.removeCallbacks(translateRun);
        if (!animate) dropLeaving();
        if (translateBar == null) return;
        boxInput = null;
        linked = null;
        final View bar = translateBar;
        translateBar = null;
        if (animate && prefs.getBoolean("anim", true) && bar.getHeight() > 0) {
            leavingBar = bar;
            hold(root.getHeight(), root.getHeight() - bar.getHeight());
            slide(bar, bar.getHeight(), 0, () -> {
                column.removeView(bar);
                if (leavingBar == bar) leavingBar = null;
                hold(0, 0);
            });
        } else column.removeView(bar);
        InputConnection real = super.getCurrentInputConnection();
        if (real != null && composed) real.finishComposingText();
        composed = false;
        done = "";
        board.setSticky(false);
        board.clearStatus();
        scheduleRefresh();
    }

    private void pickLanguage(boolean source) {
        handler.removeCallbacks(translateRun);
        openPanel(new TranslatePanel(this, skin, prefs.getString("from", "auto"), prefs.getString("lang", "en"), recent(), source, new TranslatePanel.Listener() {
            public void pick(boolean side, String code) {
                if (side) {
                    prefs.edit().putString("from", code).apply();
                    if (!code.equals("auto")) touch(code);
                } else remember(code);
                board.setLang(prefs.getString("lang", "en"));
                if (translateBar != null) translateBar.names(Translator.nameOf(prefs.getString("from", "auto")), Translator.nameOf(prefs.getString("lang", "en")));
            }

            public void search(android.widget.EditText field) {
                startSearch(field);
            }

            public void found() {
                endSearch(true);
            }
        }));
    }

    private void finishPick() {
        closePanel(true);
        done = "";
        translateBox(false);
    }

    private void swapLanguages() {
        String from = prefs.getString("from", "auto"), to = prefs.getString("lang", "en");
        String next = !from.equals("auto") ? from : to.equals("id") ? "en" : "id";
        prefs.edit().putString("from", to).apply();
        remember(next);
        board.setLang(next);
        if (panel instanceof TranslatePanel) closePanel(false);
        if (translateBar != null) {
            String source = Translator.nameOf(prefs.getString("from", "auto")), target = Translator.nameOf(prefs.getString("lang", "en"));
            if (prefs.getBoolean("anim", true)) translateBar.swapped(source, target);
            else translateBar.names(source, target);
        }
        done = "";
        translateBox(false);
    }

    private void translateBox(boolean commit) {
        if (translateBar == null || boxInput == null) return;
        handler.removeCallbacks(translateRun);
        final TranslateBar bar = translateBar;
        final String text = bar.box.getText().toString();
        InputConnection real = super.getCurrentInputConnection();
        if (real == null) return;
        if (text.trim().isEmpty()) {
            if (composed) {
                wroteAt = SystemClock.uptimeMillis();
                real.setComposingText("", 1);
            }
            if (prefs.getString("from", "auto").equals("auto")) bar.from(Translator.nameOf("auto"));
            composed = false;
            done = "";
            return;
        }
        if (commit && composed && text.equals(done)) {
            finishSentence();
            return;
        }
        final String from = prefs.getString("from", "auto"), to = prefs.getString("lang", "en");
        final int current = session;
        final TranslateBar waiter = bar;
        waiter.working(true);
        net.execute(() -> {
            try {
                final String result = Translator.translate(text, from, to);
                final String found = Translator.detected;
                handler.post(() -> {
                    waiter.working(false);
                    InputConnection now = super.getCurrentInputConnection();
                    if (now == null || current != session || bar != translateBar || boxInput == null || !bar.box.getText().toString().equals(text)) return;
                    if (from.equals("auto") && found != null && prefs.getString("from", "auto").equals("auto")) bar.from(Translator.nameOf(found));
                    wroteAt = SystemClock.uptimeMillis();
                    now.setComposingText(result, 1);
                    lastResult = result;
                    composed = true;
                    done = text;
                    if (commit) finishSentence();
                });
            } catch (Exception e) {
                handler.post(() -> {
                    waiter.working(false);
                    board.showStatus(L.t(keyboardservice.this, "Failed, check your internet"), null, null, 2600, false);
                });
            }
        });
    }

    private void finishSentence() {
        InputConnection real = super.getCurrentInputConnection();
        wroteAt = SystemClock.uptimeMillis();
        if (real != null) real.finishComposingText();
        composed = false;
        done = "";
        if (translateBar != null) translateBar.box.setText("");
    }

    private void remember(String code) {
        touch(code);
        prefs.edit().putString("lang", code).apply();
    }

    private void touch(String code) {
        StringBuilder sb = new StringBuilder(code);
        int count = 1;
        for (String s : recent()) {
            if (s.equals(code) || count >= 6) continue;
            sb.append(',').append(s);
            count++;
        }
        prefs.edit().putString("recent", sb.toString()).apply();
    }

    private void erase(android.widget.EditText box) {
        int a = Math.min(box.getSelectionStart(), box.getSelectionEnd());
        int b = Math.max(box.getSelectionStart(), box.getSelectionEnd());
        if (a == b && a > 0) a = Character.offsetByCodePoints(box.getText(), b, -1);
        if (a >= 0 && b > a) box.getText().delete(a, b);
    }

    private void openKeyboards() {
        android.widget.ScrollView first = keyboardList();
        openPanel(first);
        first.post(() -> centerChoice(first));
    }

    private android.widget.ScrollView keyboardList() {
        android.widget.LinearLayout list = new android.widget.LinearLayout(this);
        list.setOrientation(android.widget.LinearLayout.VERTICAL);
        list.setPadding(dp(14), dp(6), dp(14), dp(10));
        final android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        for (int i = 0; i < L.CODES.length; i++) {
            final String code = L.CODES[i];
            addChoice(list, L.name(this, code), code.equals(board.keyboard()), () -> {
                final int y = scroll.getScrollY();
                L.only(this, code);
                board.loadPrefs();
                board.setLang(code);
                reskin();
                android.widget.ScrollView next = keyboardList();
                swapPanel(next);
                next.post(() -> {
                    next.scrollTo(0, y);
                    centerChoice(next);
                });
            });
        }
        scroll.addView(list);
        scroll.setTag(list);
        return scroll;
    }

    private void centerChoice(android.widget.ScrollView scroll) {
        View picked = (View) ((View) scroll.getTag()).getTag();
        if (picked == null) return;
        int most = Math.max(0, scroll.getChildAt(0).getHeight() - scroll.getHeight());
        int y = Math.max(0, Math.min(most, picked.getTop() + picked.getHeight() / 2 - scroll.getHeight() / 2));
        if (!prefs.getBoolean("anim", true)) {
            scroll.scrollTo(0, y);
            return;
        }
        android.animation.ObjectAnimator glide = android.animation.ObjectAnimator.ofInt(scroll, "scrollY", scroll.getScrollY(), y);
        glide.setDuration(420);
        glide.setInterpolator(new DecelerateInterpolator(2f));
        glide.start();
    }

    private void addChoice(android.widget.LinearLayout list, String text, boolean on, Runnable run) {
        android.widget.TextView t = Ui.chip(this, skin, text, on);
        t.setGravity(android.view.Gravity.CENTER);
        t.setOnClickListener(v -> run.run());
        android.widget.LinearLayout.LayoutParams p = new android.widget.LinearLayout.LayoutParams(-1, dp(40));
        p.topMargin = dp(6);
        if (on) list.setTag(t);
        list.addView(t, p);
    }

    private void fitHost(View v) {
        FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) host.getLayoutParams();
        p.topMargin = v instanceof EmojiPanel ? 0 : board.barPx();
        p.height = (board.getHeight() > 0 ? board.getHeight() : board.totalPx()) - p.topMargin;
        host.setLayoutParams(p);
    }

    private void openPanel(View v) {
        endSearch(false);
        if (panel != null) host.removeView(panel);
        panel = v;
        fitHost(v);
        host.addView(v, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        board.setPanelMode(true);
        if (prefs.getBoolean("anim", true)) {
            v.setAlpha(0f);
            v.animate().alpha(1f).setStartDelay(110).setDuration(200).setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator()).start();
        }
    }

    private boolean searching;
    private android.widget.EditText searchField;
    private InputConnection beforeSearch;

    private void startSearch(android.widget.EditText field) {
        if (searching || panel == null) return;
        searching = true;
        searchField = field;
        android.graphics.drawable.GradientDrawable lit = Ui.card(this, skin, 18);
        lit.setStroke(dp(2), skin.accent);
        field.setBackground(lit);
        handler.removeCallbacks(translateRun);
        beforeSearch = boxInput;
        boxInput = field.onCreateInputConnection(new EditorInfo());
        field.requestFocus();
        host.removeView(panel);
        board.setPanelMode(false);
        column.addView(panel, translateBar == null ? 0 : 1, new android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(170)));
        if (prefs.getBoolean("anim", true)) {
            panel.setAlpha(0f);
            panel.setTranslationY(dp(48));
            panel.animate().alpha(1f).translationY(0f).setDuration(260).setInterpolator(new DecelerateInterpolator(2f)).start();
        }
    }

    private void endSearch(boolean smooth) {
        if (!searching) return;
        searching = false;
        searchField.setBackground(Ui.card(this, skin, 18));
        boxInput = beforeSearch;
        int tall = panel.getHeight();
        boolean glide = smooth && prefs.getBoolean("anim", true) && tall > 0;
        if (glide) dropLeaving();
        int full = root.getHeight();
        int at = column.indexOfChild(panel);
        panel.animate().cancel();
        panel.setTranslationY(0f);
        panel.setAlpha(1f);
        column.removeView(panel);
        host.addView(panel, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        board.setPanelMode(true);
        if (!glide) return;
        final View gap = new View(this);
        column.addView(gap, at, new android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, tall));
        leavingBar = gap;
        hold(full, full - tall);
        slide(gap, tall, 0, () -> {
            column.removeView(gap);
            if (leavingBar == gap) leavingBar = null;
            hold(0, 0);
        });
    }

    private void fade(View v) {
        if (!prefs.getBoolean("anim", true)) return;
        v.setAlpha(0f);
        v.animate().alpha(1f).setDuration(180).start();
    }

    private void closePanel(boolean animate) {
        endSearch(animate);
        if (panel == null) {
            if (board != null) board.setPanelMode(false);
            return;
        }
        final View v = panel;
        panel = null;
        if (animate && prefs.getBoolean("anim", true)) {
            v.animate().alpha(0f).setStartDelay(0).setDuration(130).withEndAction(() -> {
                host.removeView(v);
                if (panel == null) board.setPanelMode(false);
            }).start();
        } else {
            v.animate().cancel();
            host.removeView(v);
            board.setPanelMode(false);
        }
    }

    private void swapPanel(View v) {
        if (panel != null) host.removeView(panel);
        panel = v;
        fitHost(v);
        host.addView(v, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private android.widget.LinearLayout handRow, handSide;

    private void applyHand() {
        if (handRow == null) return;
        int mode = prefs.getInt("hand", 0);
        if (prefs.getBoolean("anim", true)) {
            Smooth.force(this);
            android.transition.TransitionSet move = new android.transition.TransitionSet()
                .addTransition(new android.transition.ChangeBounds())
                .addTransition(new android.transition.Fade());
            move.setOrdering(android.transition.TransitionSet.ORDERING_TOGETHER);
            move.setDuration(380);
            move.setInterpolator(new android.view.animation.PathInterpolator(0.2f, 0f, 0f, 1f));
            android.transition.TransitionManager.beginDelayedTransition(handRow, move);
        }
        if (handSide != null) handRow.removeView(handSide);
        handSide = null;
        if (mode == 0) return;
        handSide = new android.widget.LinearLayout(this);
        handSide.setOrientation(android.widget.LinearLayout.VERTICAL);
        handSide.setGravity(android.view.Gravity.CENTER);
        addSide(mode == 1 ? Icons.CHEVRON_L : Icons.CHEVRON_R, () -> {
            prefs.edit().putInt("hand", mode == 1 ? 2 : 1).apply();
            applyHand();
        });
        addSide(Icons.EXPAND, () -> {
            prefs.edit().putInt("hand", 0).apply();
            applyHand();
        });
        int width = (int) (getResources().getDisplayMetrics().widthPixels * 0.17f);
        handRow.addView(handSide, mode == 1 ? 0 : handRow.getChildCount(), new android.widget.LinearLayout.LayoutParams(width, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void addSide(int icon, Runnable run) {
        Ui.IconButton t = new Ui.IconButton(this, skin, icon, 38);
        t.style(skin.cardTop, skin.text, false);
        t.setOnClickListener(v -> run.run());
        android.widget.LinearLayout.LayoutParams p = new android.widget.LinearLayout.LayoutParams(dp(38), dp(38));
        p.topMargin = dp(12);
        handSide.addView(t, p);
    }

    private void openEmoji() {
        EmojiPanel.size = board.sizeScale();
        openPanel(new EmojiPanel(this, skin, prefs.getBoolean("menubar", true) ? null : () -> closePanel(true), board.barPx(), board.leftPx(), board.rightPx(), new EmojiPanel.Listener() {
            public void emoji(String value) {
                tick(0);
                type(value);
            }

            public void preview(View cell, String value) {
                if (panel != null) board.showBubble(panel, cell, value);
            }

            public void release() {
                board.hideBubble();
            }

            public void delete() {
                if (canDelete()) tick(5);
                backspace();
            }
        }));
    }

    private void openClips() {
        final ClipPanel cp = new ClipPanel(this, skin, clips, new ClipPanel.Listener() {
            public void paste(ClipStore.Item item) {
                pasteItem(item);
            }
        });
        openPanel(cp);
        clips.importRecent(cp::fill);
    }

    private String[] recent() {
        String r = prefs.getString("recent", "");
        return r.isEmpty() ? new String[0] : r.split(",");
    }

    private void openLook() {
        openPanel(lookPanel());
    }

    private LookPanel lookPanel() {
        return new LookPanel(this, skin, prefs.getInt("theme", 0), clear("bgclear", 57), clear("keyclear", 56), clear("blur", 10), blurAllowed(), prefs.getBoolean("snow", false), prefs.getBoolean("glass", true), new LookPanel.Listener() {
            public void liquid(boolean on) {
                prefs.edit().putBoolean("glass", on).apply();
                reskin();
            }

            public void snow(boolean on) {
                prefs.edit().putBoolean("snow", on).apply();
                board.setSnow(on);
            }

            public void ui(String code) {
                L.choose(keyboardservice.this, code);
                board.setLang(code);
                reskin();
            }

            public void theme(int i, View from) {
                if (i == prefs.getInt("theme", 0)) return;
                GenieFrame screen = prefs.getBoolean("anim", true) && root instanceof GenieFrame ? (GenieFrame) root : null;
                android.graphics.Bitmap before = screen == null ? null : GenieFrame.capture(screen);
                int[] spot = new int[2], base = new int[2];
                from.getLocationInWindow(spot);
                if (screen != null) screen.getLocationInWindow(base);
                float x = spot[0] - base[0] + from.getWidth() / 2f, y = spot[1] - base[1] + from.getHeight() / 2f;
                prefs.edit().putInt("theme", i).apply();
                reskin();
                if (screen != null && screen == root) screen.sweep(before, x, y, skin.black ? 0xFF8E8E93 : Theme.wave(i));
            }

            public void glass(String key, int value) {
                prefs.edit().putInt(key, value).apply();
                if (key.equals("keyclear")) skin = makeSkin();
                applyBlur();
            }
        });
    }

    private void reskin() {
        Translator.use(L.code(this));
        skin = makeSkin();
        Bitmap wall = skin.wall ? Theme.wallpaper(this) : null;
        if (skin.wall && wall == null) skin = new Skin(this, prefs.getInt("theme", 0), false);
        Spin.tint(skin);
        glass.set(skin, wall);
        glass.motion(this, skin.wall ? Walls.motion(this) : null);
        board.setSkin(skin);
        built = signature();
        if (panel instanceof LookPanel) {
            LookPanel next = lookPanel();
            next.restore((LookPanel) panel);
            swapPanel(next);
        }
        applyBlur();
        if (!skin.dark) root.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        else root.setSystemUiVisibility(0);
    }

    private boolean isPasswordField() {
        return password;
    }

    private void pasteItem(ClipStore.Item o) {
        InputConnection c = getCurrentInputConnection();
        if (c == null || o == null) return;
        if (!o.media()) {
            c.commitText(o.t, 1);
            scheduleRefresh();
            return;
        }
        EditorInfo ei = getCurrentInputEditorInfo();
        String[] accepted = ei == null ? null : ei.contentMimeTypes;
        if (Build.VERSION.SDK_INT >= 25 && accepted != null) {
            for (String type : accepted) {
                if (ClipDescription.compareMimeTypes(o.m, type)) {
                    Uri uri = Uri.parse("content://com.scboard.clips/" + o.f);
                    c.commitContent(new InputContentInfo(uri, new ClipDescription("SCboard", new String[]{o.m})), InputConnection.INPUT_CONTENT_GRANT_READ_URI_PERMISSION, null);
                    return;
                }
            }
        }
        Notice.show(this, skin, "This app doesn't accept that file");
    }

    private void dismissClip() {
        ArrayList<ClipStore.Item> all = clips.list();
        if (!all.isEmpty()) {
            ClipStore.Item top = all.get(0);
            clipKey = top.media() ? top.f : top.t;
            clipUsed = true;
            prefs.edit().putString("clipDone", clipKey).apply();
        }
        clipLabel = null;
        board.setClip(null, null);
    }

    @Override
    public void onPrimaryClipChanged() {
        try {
            ClipData d = clipboard.getPrimaryClip();
            if (d == null || d.getItemCount() == 0 || (password && isInputViewShown())) return;
            ClipDescription desc = d.getDescription();
            if (desc.getExtras() != null && desc.getExtras().getBoolean("android.content.extra.IS_SENSITIVE")) return;
            final Uri uri = d.getItemAt(0).getUri();
            final String mime = uri == null ? null : getContentResolver().getType(uri);
            final boolean media = mime != null && (mime.startsWith("image/") || mime.startsWith("video/"));
            CharSequence t = media ? null : d.getItemAt(0).getText();
            if (!media && t == null) t = d.getItemAt(0).coerceToText(this);
            final String stamp = desc.getTimestamp() + "_" + (media ? uri.toString() : String.valueOf(t)).hashCode();
            if (stamp.equals(prefs.getString("stamp", ""))) return;
            prefs.edit().putString("stamp", stamp).remove("clipDone").apply();
            clipKey = null;
            if (media) {
                final String name = "c" + stamp.replace('-', 'n') + "." + MimeTypeMap.getSingleton().getExtensionFromMimeType(mime);
                final File file = new File(getFilesDir(), "clip_" + name);
                new Thread(() -> {
                    try (InputStream in = getContentResolver().openInputStream(uri); OutputStream out = new FileOutputStream(file)) {
                        ClipStore.copy(in, out);
                        handler.post(() -> {
                            clips.addMedia(name, mime);
                            clipKey = null;
                            scheduleRefresh();
                        });
                    } catch (Exception e) {
                        file.delete();
                    }
                }).start();
            } else if (t != null && t.toString().trim().length() > 0 && t.length() < 100000) {
                clips.addText(t.toString());
                clipKey = null;
                scheduleRefresh();
            }
        } catch (Exception ignored) {
        }
    }
}
