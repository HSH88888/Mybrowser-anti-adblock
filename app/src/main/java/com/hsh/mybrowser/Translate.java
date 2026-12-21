package com.hsh.mybrowser;

import android.annotation.SuppressLint;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.net.URLEncoder;

/**
 * 번역 모드 (하단 '文' 버튼, 스피커 옆. 길게 누르면 칠할 언어 고르기).
 * 켜면 translate_pick.js 가 화면의 문장마다 언어를 알아내 언어별 옅은 색을 칠하고, 문장을 누르면
 * 화면 아래쪽 창(aiWeb)에서 구글 AI 모드에 번역을 물어 답을 보여 준다.
 * 한국어 문장 → 영어로, 그 밖의 언어(영어·중국어·일본어·프랑스어 등) → 한국어로.
 * Claude 토큰을 쓰지 않음. 원래 페이지는 그대로 남아 있어 피드 위치를 잃지 않음.
 */
final class Translate implements Feature {
    static final int MENU_TRANSLATE_SELECTION = 9002;
    /** 언어 코드 (translate_pick.js 와 같음) · 이름 · 색 이름 */
    static final String[] LANG_CODES = {"en", "ko", "zh", "ja", "fr", "es", "de", "ru"};
    static final String[] LANG_NAMES = {"영어", "한국어", "중국어", "일본어", "프랑스어", "스페인어", "독일어", "러시아어"};
    /** 언어별 기본 색 (LANG_CODES 순서) */
    static final String[] DEFAULT_COLORS = {"#6edc46", "#ffa032", "#ff5a82", "#aa6eff", "#3caaff", "#3caaff", "#3caaff", "#00beaa"};
    /** 고를 수 있는 색 (노랑은 '누른 문장' 표시와 겹쳐서 뺌) */
    static final String[] PALETTE = {"#6edc46", "#2eb872", "#00beaa", "#3caaff", "#3d6bff", "#5c6bc0",
            "#aa6eff", "#ff5a82", "#ff4d4d", "#ffa032", "#b07a4a", "#9e9e9e"};
    static final String[] PALETTE_NAMES = {"연두", "초록", "청록", "하늘", "파랑", "남색",
            "보라", "분홍", "빨강", "주황", "갈색", "회색"};

    /**
     * 해석 요청 문구 (文 버튼 길게 누르기 → 「해석 요청 문구 바꾸기」로 사용자가 고침)와
     * 아래 창 높이 규칙 (1.0.108 — 손잡이를 끌어 25~90%, 22% 이하로 내리거나 아래로 튕기면 닫기).
     * 안드로이드 클래스를 안 써서 tests/TranslateCheck.java 가 일반 자바로 확인함.
     */
    static final class Pure {
        /** 문구 최대 길이 */
        static final int MAX = 500;
        /** 언어 이름이 들어갈 자리 */
        static final String LANG_MARK = "{언어}";
        /** 1. 외국어 → 한국어 (기본값 = 예전 문구 그대로) */
        static final String DEFAULT_FOREIGN = "다음 {언어} 문장을 자연스러운 한국어로 해석해 주고, 어려운 단어나 표현이 있으면 짧게 설명해 줘:";
        /** 2. 한국어 → 영어 */
        static final String DEFAULT_KO = "다음 한국어 문장을 자연스러운 영어로 번역해 주고, 영어 표현 중 어려운 단어나 표현이 있으면 짧게 설명해 줘:";
        /** 3. 선택한 글 (언어 모름) */
        static final String DEFAULT_ANY = "다음 글을 번역해 줘. 한국어면 자연스러운 영어로, 다른 언어면 자연스러운 한국어로 옮기고, 어려운 단어나 표현이 있으면 짧게 설명해 줘:";

        /** 창 높이 비율 — 처음 45%, 손잡이로 25%~90% (1.0.108) */
        static final float DEFAULT_FRAC = 0.45f;
        static final float MIN_FRAC = 0.25f;
        static final float MAX_FRAC = 0.90f;
        /** 손을 뗄 때 이 비율(22%) 이하로 내렸거나, 아래로 이 속도(px/s) 넘게 튕기면 창을 닫는다 */
        static final float CLOSE_FRAC = 0.22f;
        static final float FLING_DOWN = 900f;
        /** 끌기 시작 판정 (dp) · 끌어 내릴 수 있는 가장 낮은 높이 (dp) */
        static final int DRAG_SLOP_DP = 8;
        static final int DRAG_FLOOR_DP = 72;
        /** 손잡이 막대 36×4dp · 위아래 여백 · 창 위 두 모서리 20dp */
        static final int GRIP_W_DP = 36, GRIP_H_DP = 4, GRIP_PAD_TOP_DP = 8, GRIP_PAD_BOTTOM_DP = 6, CORNER_DP = 20;
        /** 창을 닫은 뒤 시스템 바를 한 번 더 숨겨 보는 시간 (ms) */
        static final int BARS_RECHECK_MS = 350;

        /** 문구 다듬기: 앞뒤 공백 빼고 500자까지 (가운데 줄바꿈은 그대로) */
        static String clean(String t) {
            if (t == null) return "";
            t = t.trim();
            if (t.length() > MAX) t = t.substring(0, MAX).trim();
            return t;
        }

        /** 저장값 → 쓸 문구. 저장 안 했으면(null) 기본 문구, 빈 값이면 "" (= 문장만 보냄) */
        static String phrase(String saved, String def) {
            return saved == null ? def : clean(saved);
        }

        /** 저장할 값. 기본 문구와 같으면 null (= 지워서 나중에 기본 문구가 바뀌어도 따라감) */
        static String toSave(String typed, String def) {
            String t = clean(typed);
            return t.equals(def) ? null : t;
        }

        /**
         * 보낼 글: 문구({언어}를 언어 이름으로, 여러 번 나와도 다 바꿈) + 빈 줄 두 개 + 문장.
         * 문구가 비면 문장만. langName 이 null 이면 {언어} 자리는 지움.
         */
        static String build(String phrase, String langName, String text) {
            String p = phrase == null ? "" : phrase;
            if (p.contains(LANG_MARK)) {
                p = p.replace(LANG_MARK, langName == null ? "" : langName).replaceAll("[ \\t]{2,}", " ");
            }
            p = p.trim();
            return p.isEmpty() ? text : p + "\n\n" + text;
        }

        /** 끌기 중 창 높이: 위로는 90%까지, 아래로는 floorPx까지 (그보다 더 내리면 손을 뗄 때 닫힌다) */
        static int dragHeight(int wantPx, int screenH, int floorPx) {
            int max = Math.round(screenH * MAX_FRAC);
            return Math.max(Math.max(1, floorPx), Math.min(max, wantPx));
        }

        /** 손을 뗀 뒤 높이: 25%~90%로 맞춘다 (닫히지 않았을 때) */
        static int settleHeight(int px, int screenH) {
            int min = Math.round(screenH * MIN_FRAC);
            return Math.max(min, Math.min(Math.round(screenH * MAX_FRAC), px));
        }

        /** 손을 뗄 때 창을 닫을지: 22% 이하로 내렸거나 아래로 빠르게 튕겼으면(velocityY 아래가 +) */
        static boolean closeOnRelease(int px, int screenH, float velocityY) {
            return px <= Math.round(screenH * CLOSE_FRAC) || velocityY >= FLING_DOWN;
        }
    }

    final MainActivity a;
    boolean on = false;
    TextView titleView;
    ImageButton btn;
    LinearLayout panel;
    /** 창 머리(손잡이 막대 + 제목·✕) — 위아래로 끌면 창 높이가 따라온다 (1.0.108) */
    LinearLayout panelHead;
    /** 머리 가운데 둥근 막대 36×4dp */
    View grip;
    boolean aiPanel = false;
    WebView aiWeb;
    ProgressBar aiProgress;
    /** 손잡이 줄 바로 밑 빈 칸: AI 질문 모드(AiAsk)가 입력 칸을 넣음. 번역 때는 숨김 */
    LinearLayout slot;
    /** 지금 창 높이 / 화면 높이 (처음 0.45, 손잡이로 0.25~0.90) — 폴드·회전에도 비율을 지킨다 */
    private float panelFrac = Pure.DEFAULT_FRAC;
    private boolean dragging = false;
    private float dragDownY = 0f;
    private int dragStartPx = 0;
    private VelocityTracker velocity;

    Translate(MainActivity a) {
        this.a = a;
    }

    // ------------------------------------------------------------------ 번역 모드 켜기·끄기

    void toggle() {
        setOn(!on);
    }

    void setOn(boolean v) {
        if (v && a.aiAsk.on) a.aiAsk.setOn(false); // 文 모드와 AI 질문 모드는 동시에 안 켬
        on = v;
        refreshButton();
        if (on) {
            a.web.evaluateJavascript(startJs(), v2 -> {
                if ("0".equals(v2)) a.toast("화면에 번역할 문장이 안 보여요. 스크롤하면 다시 찾아요");
                else if (enabledLangs().isEmpty()) a.toast("문장을 누르면 AI가 번역해 줘요 (색 표시 꺼짐). 文 버튼을 길게 누르면 언어 표시 설정");
                else a.toast("색칠한 문장을 누르면 AI가 번역해 줘요. 文 버튼을 길게 누르면 언어 표시 설정");
            });
        } else {
            a.web.evaluateJavascript("window.__mybTr && __mybTr(false)", null);
            closePanel();
        }
    }

    /** 文 버튼 색 (켜짐 = 강조색). 테마를 바꿀 때도 부름 */
    @Override
    public void onThemeChanged() {
        refreshButton();
        refreshPanel();
    }

    void refreshButton() {
        if (btn != null) {
            btn.setColorFilter(on ? a.accent() : a.color(R.color.on_surface_variant));
            btn.setBackgroundColor(on ? a.accentSoft() : Color.TRANSPARENT);
        }
        if (barItem != null) barItem.setTint(on, a.accent(), a.color(R.color.on_surface_variant));
    }

    // ------------------------------------------------------------------ 하단 바 文 칸

    private BrowserBars.BarItem barItem;

    /** 하단 바의 文 번역 (누르면 켜기/끄기, 길게 누르면 언어 표시 설정) */
    View buildBottomItem() {
        barItem = a.bars.barItem(R.drawable.ic_translate, "번역", v -> toggle());
        barItem.view.setOnLongClickListener(v -> {
            showLangDialog();
            return true;
        });
        refreshButton();
        return barItem.view;
    }

    /** 메뉴에서 글자 크기를 바꾸면 해석 창에도 적용 */
    void setTextZoom(int z) {
        if (aiWeb != null) aiWeb.getSettings().setTextZoom(z);
    }

    /** 폴드를 펴거나 접을 때·화면을 돌릴 때: 창 높이를 새 화면 비율에 맞춤 (안 하면 예전 화면 크기 그대로 남음) */
    @Override
    public void onScreenChanged() {
        if (panel == null) return;
        setPanelPx(Pure.settleHeight(Math.round(screenH() * panelFrac), screenH()));
    }

    @Override
    public void onPause() {
        if (aiWeb != null) aiWeb.onPause();
    }

    @Override
    public void onResume() {
        if (aiWeb != null) aiWeb.onResume();
    }

    @Override
    public void onDestroy() {
        destroy();
    }

    void destroy() {
        if (aiWeb != null) {
            aiWeb.stopLoading();
            ViewGroup parent = (ViewGroup) aiWeb.getParent();
            if (parent != null) parent.removeView(aiWeb);
            aiWeb.destroy();
        }
        aiWeb = null;
    }

    /** 새 페이지가 열리면 번역 모드가 켜져 있을 때 다시 밑줄을 그음 */
    @Override
    public void onPageFinished(String url) {
        if (on) a.web.evaluateJavascript(startJs(), null);
    }

    /** 칠할 언어 (설정 'trLangs', 기본은 전부) */
    String enabledLangs() {
        return a.prefs.getString(Prefs.TR_LANGS, String.join(",", LANG_CODES));
    }

    /** 언어별 색: 사용자가 고른 색(설정 'trColors') 또는 기본 색. 결과는 LANG_CODES 순서의 #rrggbb */
    String[] langColors() {
        String[] c = DEFAULT_COLORS.clone();
        for (String part : a.prefs.getString(Prefs.TR_COLORS, "").split(",")) {
            String[] kv = part.split(":");
            if (kv.length != 2 || !kv[1].matches("#[0-9a-fA-F]{6}")) continue;
            for (int i = 0; i < LANG_CODES.length; i++) if (LANG_CODES[i].equals(kv[0])) c[i] = kv[1].toLowerCase();
        }
        return c;
    }

    static String colorsString(String[] c) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < LANG_CODES.length; i++) {
            if (b.length() > 0) b.append(',');
            b.append(LANG_CODES[i]).append(':').append(c[i]);
        }
        return b.toString();
    }

    static String colorName(String hex) {
        for (int i = 0; i < PALETTE.length; i++) if (PALETTE[i].equalsIgnoreCase(hex)) return PALETTE_NAMES[i];
        return "색";
    }

    String startJs() {
        return Js.TRANSLATE + "__mybTr(true,'" + enabledLangs().replaceAll("[^a-z,]", "") + "','"
                + colorsString(langColors()).replaceAll("[^a-z0-9,:#]", "") + "')";
    }

    /**
     * 文 버튼 길게 누르기: 언어 표시 설정.
     * 체크 = 그 언어에 색을 칠할지 (빼도 문장을 누르면 번역은 됨), 오른쪽 동그라미 = 색 고르기.
     */
    void showLangDialog() {
        String langs = "," + enabledLangs() + ",";
        final String[] colors = langColors();
        final android.widget.CheckBox[] boxes = new android.widget.CheckBox[LANG_CODES.length];
        final TextView[] swatches = new TextView[LANG_CODES.length];

        LinearLayout list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(a.dp(20), a.dp(4), a.dp(16), a.dp(4));
        for (int i = 0; i < LANG_CODES.length; i++) {
            final int idx = i;
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            android.widget.CheckBox cb = new android.widget.CheckBox(a);
            cb.setText(LANG_NAMES[i] + ("ko".equals(LANG_CODES[i]) ? " → 영어로" : " → 한국어로"));
            cb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            cb.setChecked(langs.contains("," + LANG_CODES[i] + ","));
            cb.setMinHeight(a.dp(48));
            boxes[i] = cb;
            row.addView(cb, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView sw = new TextView(a);
            sw.setGravity(Gravity.CENTER);
            sw.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            sw.setTextColor(a.color(R.color.on_surface));
            sw.setPadding(a.dp(12), a.dp(6), a.dp(12), a.dp(6));
            swatches[i] = sw;
            paintSwatch(sw, colors[i]);
            sw.setOnClickListener(v -> pickColor(LANG_NAMES[idx], colors[idx], hex -> {
                colors[idx] = hex;
                paintSwatch(sw, hex);
            }));
            row.addView(sw);
            list.addView(row);
        }
        TextView reset = new TextView(a);
        reset.setText("색 처음대로");
        reset.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        reset.setTextColor(a.accent());
        reset.setPadding(a.dp(4), a.dp(12), a.dp(4), a.dp(8));
        reset.setOnClickListener(v -> {
            for (int i = 0; i < LANG_CODES.length; i++) {
                colors[i] = DEFAULT_COLORS[i];
                paintSwatch(swatches[i], colors[i]);
            }
        });
        list.addView(reset);
        TextView promptBtn = new TextView(a);
        promptBtn.setText("해석 요청 문구 바꾸기");
        promptBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        promptBtn.setTextColor(a.accent());
        promptBtn.setPadding(a.dp(4), a.dp(8), a.dp(4), a.dp(12));
        promptBtn.setOnClickListener(v -> showPromptDialog());
        list.addView(promptBtn);
        android.widget.ScrollView scroll = new android.widget.ScrollView(a);
        scroll.addView(list);

        new android.app.AlertDialog.Builder(a)
                .setCustomTitle(dialogTitle("언어 표시 설정",
                        "체크를 빼면 색만 안 보이고, 문장을 누르면 그대로 번역돼요.\n"
                                + "오른쪽 색 동그라미를 누르면 색을 바꿀 수 있어요."))
                .setView(scroll)
                .setPositiveButton("확인", (d, w) -> {
                    StringBuilder b = new StringBuilder();
                    for (int i = 0; i < LANG_CODES.length; i++) {
                        if (!boxes[i].isChecked()) continue;
                        if (b.length() > 0) b.append(',');
                        b.append(LANG_CODES[i]);
                    }
                    a.prefs.edit().putString(Prefs.TR_LANGS, b.toString())
                            .putString(Prefs.TR_COLORS, colorsString(colors)).apply();
                    if (b.length() == 0) a.toast("색 표시를 모두 껐어요. 문장을 누르면 그대로 번역돼요");
                    if (on) a.web.evaluateJavascript(startJs(), null);
                    else setOn(true);
                })
                .setNegativeButton("취소", null)
                .setNeutralButton("색 모두 끄기", (d, w) -> {
                    a.prefs.edit().putString(Prefs.TR_LANGS, "").apply();
                    a.toast("색 표시를 모두 껐어요. 문장을 누르면 그대로 번역돼요");
                    if (on) a.web.evaluateJavascript(startJs(), null);
                    else setOn(true);
                })
                .show();
    }

    /** 색 동그라미: 페이지에 칠해지는 것처럼 옅은 배경 + 진한 테두리 + 색 이름 */
    void paintSwatch(TextView sw, String hex) {
        int c = Color.parseColor(hex);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(a.dp(16));
        g.setColor((c & 0x00FFFFFF) | 0x55000000);
        g.setStroke(a.dp(2), c);
        sw.setBackground(g);
        sw.setText(colorName(hex));
    }

    interface ColorCallback {
        void onColor(String hex);
    }

    /** 색 고르기 창: 12가지 색 (4개씩 3줄) */
    void pickColor(String langName, String current, ColorCallback cb) {
        LinearLayout grid = new LinearLayout(a);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setPadding(a.dp(16), a.dp(8), a.dp(16), a.dp(8));
        final android.app.AlertDialog[] dlg = new android.app.AlertDialog[1];
        LinearLayout row = null;
        for (int i = 0; i < PALETTE.length; i++) {
            if (i % 4 == 0) {
                row = new LinearLayout(a);
                row.setOrientation(LinearLayout.HORIZONTAL);
                grid.addView(row);
            }
            final String hex = PALETTE[i];
            TextView t = new TextView(a);
            t.setGravity(Gravity.CENTER);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            t.setTextColor(a.color(R.color.on_surface));
            paintSwatch(t, hex);
            if (hex.equalsIgnoreCase(current)) {
                t.setText("✓ " + PALETTE_NAMES[i]);
                t.setTypeface(Typeface.DEFAULT_BOLD);
            }
            t.setOnClickListener(v -> {
                cb.onColor(hex);
                if (dlg[0] != null) dlg[0].dismiss();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, a.dp(44), 1f);
            lp.setMargins(a.dp(4), a.dp(5), a.dp(4), a.dp(5));
            row.addView(t, lp);
        }
        dlg[0] = new android.app.AlertDialog.Builder(a)
                .setTitle(langName + " 색 고르기")
                .setView(grid)
                .setNegativeButton("취소", null)
                .show();
    }

    /** 대화상자 제목 + 작은 설명 (기본 제목은 두 줄까지만 보여서 설명이 잘렸음) */
    View dialogTitle(String title, String hint) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(a.dp(24), a.dp(20), a.dp(24), a.dp(4));
        TextView t = new TextView(a);
        t.setText(title);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        t.setTextColor(a.color(R.color.on_surface));
        box.addView(t);
        TextView h = new TextView(a);
        h.setText(hint);
        h.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        h.setTextColor(a.color(R.color.on_surface_variant));
        h.setPadding(0, a.dp(6), 0, 0);
        box.addView(h);
        return box;
    }

    static String langName(String code) {
        for (int i = 0; i < LANG_CODES.length; i++) if (LANG_CODES[i].equals(code)) return LANG_NAMES[i];
        return null;
    }

    /** 해석 요청 문구 세 가지의 저장 이름·기본값·창에 보일 이름 (순서 같음) */
    static final String[] PROMPT_KEYS = {Prefs.TR_PROMPT_FOREIGN, Prefs.TR_PROMPT_KO, Prefs.TR_PROMPT_ANY};
    static final String[] PROMPT_DEFAULTS = {Pure.DEFAULT_FOREIGN, Pure.DEFAULT_KO, Pure.DEFAULT_ANY};
    static final String[] PROMPT_NAMES = {"1. 외국어 → 한국어", "2. 한국어 → 영어", "3. 글자 선택 메뉴 (언어 모름)"};

    /** i번 문구 (저장 안 했으면 기본 문구) */
    String promptPhrase(int i) {
        return Pure.phrase(a.prefs.getString(PROMPT_KEYS[i], null), PROMPT_DEFAULTS[i]);
    }

    /** 보낼 글. 한국어는 영어로(2번), 아는 외국어는 한국어로(1번), 언어를 모르면(선택한 글, 3번) */
    String query(String lang, String text) {
        if ("ko".equals(lang)) return Pure.build(promptPhrase(1), "한국어", text);
        String name = langName(lang);
        if (name != null) return Pure.build(promptPhrase(0), name, text);
        return Pure.build(promptPhrase(2), null, text);
    }

    /** 「해석 요청 문구 바꾸기」 창: 세 칸(여러 줄), 처음대로·저장·취소. 길면 스크롤, 키보드가 올라오면 창이 줄어듦 */
    void showPromptDialog() {
        final android.widget.EditText[] edits = new android.widget.EditText[PROMPT_KEYS.length];
        LinearLayout list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(a.dp(20), a.dp(4), a.dp(20), a.dp(8));
        for (int i = 0; i < PROMPT_KEYS.length; i++) {
            TextView name = new TextView(a);
            name.setText(PROMPT_NAMES[i]);
            name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            name.setTypeface(Typeface.DEFAULT_BOLD);
            name.setTextColor(a.color(R.color.on_surface));
            name.setPadding(0, a.dp(i == 0 ? 4 : 14), 0, a.dp(4));
            list.addView(name);
            android.widget.EditText e = new android.widget.EditText(a);
            e.setText(promptPhrase(i));
            e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            e.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
            e.setMinLines(2);
            e.setMaxLines(6);
            e.setGravity(Gravity.TOP | Gravity.START);
            e.setHint("비우면 문장만 보내요");
            e.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(Pure.MAX)});
            edits[i] = e;
            list.addView(e, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            if (i == 0) {
                TextView hint = new TextView(a);
                hint.setText("{언어}는 영어·일본어처럼 바뀌어요");
                hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
                hint.setTextColor(a.color(R.color.on_surface_variant));
                list.addView(hint);
            }
        }
        android.widget.ScrollView scroll = new android.widget.ScrollView(a);
        scroll.addView(list);

        final android.app.AlertDialog dlg = new android.app.AlertDialog.Builder(a)
                .setCustomTitle(dialogTitle("해석 요청 문구",
                        "문장 앞에 붙여 AI에게 보내는 말이에요. 문구 뒤에 빈 줄 두 개 + 문장이 붙어요."))
                .setView(scroll)
                .setPositiveButton("저장", (d, w) -> {
                    android.content.SharedPreferences.Editor ed = a.prefs.edit();
                    for (int i = 0; i < PROMPT_KEYS.length; i++) {
                        String v = Pure.toSave(edits[i].getText().toString(), PROMPT_DEFAULTS[i]);
                        if (v == null) ed.remove(PROMPT_KEYS[i]);
                        else ed.putString(PROMPT_KEYS[i], v);
                    }
                    ed.apply();
                    a.toast("해석 요청 문구를 저장했어요");
                })
                .setNegativeButton("취소", null)
                .setNeutralButton("처음대로", null)
                .create();
        // 키보드가 올라오면 창이 줄어 저장 버튼이 키보드 위에 남음 (내용은 스크롤)
        if (dlg.getWindow() != null) {
            dlg.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        dlg.show();
        // 「처음대로」는 칸만 기본 문구로 채우고 창은 그대로 (저장은 「저장」 때)
        dlg.getButton(android.app.AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            for (int i = 0; i < PROMPT_KEYS.length; i++) edits[i].setText(PROMPT_DEFAULTS[i]);
        });
    }

    static String title(String lang) {
        if ("ko".equals(lang)) return "文  AI 번역 · 한국어 → 영어";
        String name = langName(lang);
        return name != null ? "文  AI 해석 · " + name + " → 한국어" : "文  AI 번역";
    }

    // ------------------------------------------------------------------ AI 해석 창

    /**
     * 화면(웹뷰)과 하단 메뉴 사이에 들어가는 창. 처음엔 숨김.
     * 1.0.108: 앱의 최신 둥근 카드 UI — 위 두 모서리만 20dp 둥글고 얇은 outline 테두리·그림자.
     * 머리는 **가운데 손잡이 막대(36×4dp) + 제목 + ✕ 아이콘**이고, 크게/작게 버튼 대신 손잡이·머리를
     * 위아래로 끌어 높이를 바꾼다 (Translate.onHeadTouch).
     */
    @SuppressLint("SetJavaScriptEnabled")
    void buildPanel(LinearLayout main, int index) {
        panel = new LinearLayout(a);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setVisibility(View.GONE);
        panel.setElevation(a.dp(16));   // 웹 화면 위에 떠 보이게 (카드 그림자)

        panelHead = new LinearLayout(a);
        panelHead.setOrientation(LinearLayout.VERTICAL);
        // 머리를 끌면 창 높이가 따라온다 (✕ 버튼은 자식이라 그대로 눌린다)
        panelHead.setOnTouchListener((v, e) -> onHeadTouch(e));

        // ① 가운데 손잡이 막대
        LinearLayout gripRow = new LinearLayout(a);
        gripRow.setOrientation(LinearLayout.HORIZONTAL);
        gripRow.setGravity(Gravity.CENTER);
        gripRow.setPadding(0, a.dp(Pure.GRIP_PAD_TOP_DP), 0, a.dp(Pure.GRIP_PAD_BOTTOM_DP));
        grip = new View(a);
        gripRow.addView(grip, new LinearLayout.LayoutParams(a.dp(Pure.GRIP_W_DP), a.dp(Pure.GRIP_H_DP)));
        panelHead.addView(gripRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // ② 제목 + ✕ 아이콘
        LinearLayout titleRow = new LinearLayout(a);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        titleRow.setPadding(a.dp(18), 0, a.dp(6), 0);
        TextView title = titleView = new TextView(a);
        title.setText("文  AI 해석");
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        titleRow.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        titleRow.addView(a.iconButton(R.drawable.ic_close, a.color(R.color.on_surface_variant), v -> closePanel()),
                new LinearLayout.LayoutParams(a.dp(44), a.dp(40)));
        panelHead.addView(titleRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, a.dp(40)));
        panel.addView(panelHead, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // AI 질문 모드의 입력 칸 자리 (창 위쪽 = 키보드가 올라와도 안 가림)
        slot = new LinearLayout(a);
        slot.setOrientation(LinearLayout.VERTICAL);
        slot.setVisibility(View.GONE);
        panel.addView(slot, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        aiProgress = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
        aiProgress.setIndeterminate(true);
        panel.addView(aiProgress, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, a.dp(3)));

        FrameLayout box = new FrameLayout(a);
        aiWeb = new WebView(a);
        WebSettings s = aiWeb.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setTextZoom(Prefs.textZoom(a.prefs));
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        s.setSupportMultipleWindows(false);
        s.setAllowFileAccess(false);
        CookieManager.getInstance().setAcceptThirdPartyCookies(aiWeb, true);
        // 번역 창의 구글 AI 모드 마이크(음성 입력)도 쓸 수 있게
        aiWeb.setWebChromeClient(new android.webkit.WebChromeClient() {
            @Override
            public void onPermissionRequest(android.webkit.PermissionRequest request) {
                a.mic.onRequest(request);
            }

            /** 페이지가 요청을 취소하면 그 요청만 정리 (1.0.129 — 본 화면과 같은 규칙) */
            @Override
            public void onPermissionRequestCanceled(android.webkit.PermissionRequest request) {
                a.mic.onCanceled(request);
            }
        });
        aiWeb.setWebViewClient(new WebViewClient() {
            /** 본 화면과 같은 엔진 — 이 창이 먼저 알림을 받아도 앱이 꺼지지 않게 같은 처리 (2.0.44, RenderRecovery) */
            @Override
            public boolean onRenderProcessGone(WebView view, android.webkit.RenderProcessGoneDetail detail) {
                return RenderRecovery.onGone(a, view, detail);
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
                Uri u = req.getUrl();
                String scheme = u.getScheme();
                if (!"http".equals(scheme) && !"https".equals(scheme)) return true; // 앱 열기 등은 무시
                String h = u.getHost() == null ? "" : u.getHost();
                if (h.contains("google.")) return false; // 구글 안에서는 이 창에서 계속
                // 답변 속 다른 사이트 링크는 원래 화면에서 열고 창은 닫음
                closePanel();
                a.web.loadUrl(u.toString());
                return true;
            }

            @Override
            public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
                aiProgress.setVisibility(View.VISIBLE);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                aiProgress.setVisibility(View.INVISIBLE);
            }
        });
        box.addView(aiWeb, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        panel.addView(box, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        main.addView(panel, index, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, panelHeight()));
    }

    /**
     * 창 머리(손잡이·제목)를 위아래로 끌면 높이가 손가락을 따라온다 (1.0.108 — 크게/작게 버튼 대신).
     * 위로 끌면 커지고(최대 90%), 아래로 끌면 작아진다(끌어 내릴 수 있는 가장 낮은 높이 72dp).
     * 손을 뗄 때 높이가 22% 이하거나 아래로 빠르게 튕겼으면 창을 닫는다.
     */
    private boolean onHeadTouch(MotionEvent e) {
        if (panel == null) return false;
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            dragging = false;
            dragDownY = e.getRawY();
            dragStartPx = panelPx();
            velocity = VelocityTracker.obtain();
            velocity.addMovement(e);
            return true;
        }
        if (action == MotionEvent.ACTION_MOVE) {
            if (velocity != null) velocity.addMovement(e);
            float up = dragDownY - e.getRawY();   // 위로 끌면 + (창이 커진다)
            if (!dragging && Math.abs(up) > a.dp(Pure.DRAG_SLOP_DP)) dragging = true;
            if (dragging) setPanelPx(Pure.dragHeight(dragStartPx + Math.round(up), screenH(), a.dp(Pure.DRAG_FLOOR_DP)));
            return true;
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            float vy = 0f;
            if (velocity != null) {
                velocity.addMovement(e);
                velocity.computeCurrentVelocity(1000);
                vy = velocity.getYVelocity();   // 아래로 튕기면 + (px/s)
                velocity.recycle();
                velocity = null;
            }
            if (!dragging) return true;   // 그냥 톡 누른 것 — 높이는 그대로
            dragging = false;
            if (Pure.closeOnRelease(panelPx(), screenH(), vy)) closePanel();
            else setPanelPx(Pure.settleHeight(panelPx(), screenH()));
            return true;
        }
        return false;
    }

    private int screenH() {
        return a.getResources().getDisplayMetrics().heightPixels;
    }

    /** 지금 창 높이 (px) — 아직 재기 전이면 정해 둔 비율로 */
    private int panelPx() {
        if (panel == null) return 0;
        ViewGroup.LayoutParams lp = panel.getLayoutParams();
        if (lp != null && lp.height > 0) return lp.height;
        if (panel.getHeight() > 0) return panel.getHeight();
        return panelHeight();
    }

    /** 창 높이를 px로 (끌기·화면 크기 변화에 함께 씀). 비율(panelFrac)도 같이 기억한다 */
    private void setPanelPx(int px) {
        if (panel == null) return;
        ViewGroup.LayoutParams lp = panel.getLayoutParams();
        if (lp == null) return;
        if (lp.height != px) {
            lp.height = px;
            panel.setLayoutParams(lp);
        }
        panelFrac = Math.max(Pure.MIN_FRAC, Math.min(Pure.MAX_FRAC, px / (float) Math.max(1, screenH())));
    }

    /** 지금 창 높이 (화면의 panelFrac — 처음 45%, 손잡이로 바꿈) */
    int panelHeight() {
        return Math.max(1, Math.round(screenH() * panelFrac));
    }

    /**
     * 덮기(오버레이) 모드에서 하단 7칸이 이 창의 아래쪽을 가리지 않게 그 높이만큼 아래 여백을 준다 (2.0.25).
     * 일반 화면은 웹 화면 위에 막대가 떠 있으므로, 창이 mainView의 맨 아래까지 차면 마지막 44dp가 막대에 가린다.
     * 자리를 차지한 고정 막대(MODE_NONE)로 돌아가면 0으로 되돌린다 — FullscreenBar.applyP가 높이가 바뀔 때만 부른다.
     */
    void setBottomInset(int px) {
        if (panel == null) return;
        ViewGroup.LayoutParams lp = panel.getLayoutParams();
        if (!(lp instanceof LinearLayout.LayoutParams)) return;
        LinearLayout.LayoutParams llp = (LinearLayout.LayoutParams) lp;
        int want = Math.max(0, px);
        if (llp.bottomMargin == want) return;
        llp.bottomMargin = want;
        panel.setLayoutParams(llp);
    }

    /** 뒤로 가기: 번역 창이 열려 있으면 닫기 */
    @Override
    public boolean onBack() {
        if (!panelOpen()) return false;
        closePanel();
        return true;
    }

    boolean panelOpen() {
        return panel != null && panel.getVisibility() == View.VISIBLE;
    }

    /** 문장(또는 선택한 글, lang=null)을 구글 AI 모드에 물어봄 */
    void ask(String text, String lang) {
        String t = text == null ? "" : text.trim().replaceAll("\\s+", " ");
        if (t.isEmpty()) return;
        if (t.length() > 1500) t = t.substring(0, 1500);
        String url = "https://www.google.com/search?udm=50&hl=ko";
        try {
            url += "&q=" + URLEncoder.encode(query(lang, t), "UTF-8");
        } catch (Exception ignored) {
        }
        a.urlBar.clearFocus();
        a.bars.hideKeyboard();
        showPanel(title(lang), false);
        aiWeb.loadUrl(url);
    }

    /** 아래 창 열기 (번역·AI 질문 모드 같이 씀). withSlot = 위쪽 입력 칸(AI 질문 모드) 보이기 */
    void showPanel(String title, boolean withSlot) {
        showPanel(title, withSlot, false);
    }

    /**
     * 아래 창 열기. ai = AI 질문 모드 → 손잡이 줄을 AI 색(보라)으로 칠해 번역 창과 한눈에 구분된다
     * (사용자 요청: AI 버튼을 눌렀을 때도 눌린 상태·AI 모드가 보이게).
     */
    void showPanel(String title, boolean withSlot, boolean ai) {
        // 웹뷰 표시를 뺀 크롬 모습으로 (앱 시작 때 정해지므로 여기서 맞춤)
        if (a.defaultUA != null && !a.defaultUA.isEmpty()) aiWeb.getSettings().setUserAgentString(a.defaultUA);
        titleView.setText(title);
        aiPanel = ai;
        refreshPanel();
        slot.setVisibility(withSlot ? View.VISIBLE : View.GONE);
        boolean was = panelOpen();
        panel.setVisibility(View.VISIBLE);
        // 새로 열 때는 늘 기본 높이(45%)에서 시작 (끌어서 바꾼 높이는 닫으면 잊는다 — 1.0.108)
        if (!was) {
            panelFrac = Pure.DEFAULT_FRAC;
            setPanelPx(panelHeight());
        }
    }

    /** 창 바탕: 위 두 모서리만 20dp 둥근 카드 + 얇은 테두리 (1.0.108 — 앱의 다른 카드와 같은 모양) */
    private void paintPanelBg() {
        if (panel == null) return;
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(a.color(R.color.surface));
        float r = a.dp(Pure.CORNER_DP);
        bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        bg.setStroke(Math.max(1, a.dp(1)), a.color(R.color.outline));
        panel.setBackground(bg);
    }

    /** 창 머리 색 (번역 = 투명 · AI 질문 모드 = 옅은 AI 색) — 테마를 바꿀 때도 부름 */
    void refreshPanel() {
        if (panel == null || panelHead == null || titleView == null) return;
        paintPanelBg();
        // AI 질문 모드도 한눈에 구분되게 머리만 옅은 AI 색 (창 위 두 모서리를 따라)
        GradientDrawable hb = new GradientDrawable();
        hb.setColor(aiPanel ? a.aiSoft() : Color.TRANSPARENT);
        float hr = a.dp(Pure.CORNER_DP);
        hb.setCornerRadii(new float[]{hr, hr, hr, hr, 0, 0, 0, 0});
        panelHead.setBackground(hb);
        if (grip != null) {
            GradientDrawable g = new GradientDrawable();
            g.setColor(aiPanel ? a.aiAccent() : a.color(R.color.outline));
            g.setCornerRadius(a.dp(Pure.GRIP_H_DP / 2f));
            grip.setBackground(g);
        }
        titleView.setTextColor(aiPanel ? a.aiAccent() : a.color(R.color.on_surface));
    }

    /** 아래 창이 AI 질문 모드(입력 칸 보임)로 열려 있는지 */
    boolean slotOpen() {
        return panelOpen() && slot.getVisibility() == View.VISIBLE;
    }

    void closePanel() {
        if (panel == null || panel.getVisibility() != View.VISIBLE) return;
        panel.setVisibility(View.GONE);
        slot.setVisibility(View.GONE);
        a.bars.hideKeyboard();
        aiWeb.stopLoading();
        aiWeb.loadUrl("about:blank");
        a.web.evaluateJavascript("window.__mybTr && __mybTr('clear')", null);
        restoreFullscreenBars();
    }

    /**
     * ⛶ 전체 페이지에서 창을 닫을 때 시스템 바(상태바·내비게이션 바)를 다시 숨긴다 (1.0.108 — 실기기 제보 45521).
     *
     * <p>전체 페이지에서 AI 창을 열어 키보드가 올라갔다 내려오면, 숨겨 두었던 시스템 바가 다시 내려와
     * 상단 상태바(카메라 자리)가 페이지 위에 덮이고 하단 7칸이 내비게이션 바에 반쯤 가렸다.
     * 창을 닫으면 다시 숨기고, insets가 0으로 돌아오면 `ThemeHelper.layoutForInsets` → `FullscreenBar.onInsets`가
     * 막대 높이·숨김 거리를 다시 재서 밀린 자리를 바로잡는다.
     */
    private void restoreFullscreenBars() {
        if (!a.video.fullPage()) return;
        a.video.hideBars();
        a.theme.layoutForInsets();
        a.fullscreenBar.onInsets();
        // 키보드가 완전히 내려간 뒤 시스템 바가 한 번 더 올라오는 기기가 있다 → 조금 뒤에 한 번 더
        a.ui.postDelayed(() -> {
            if (a.video.fullPage()) a.video.hideBars();
        }, Pure.BARS_RECHECK_MS);
    }
}
