package com.hsh.mybrowser;

import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.net.URLEncoder;

/**
 * AI 질문 모드 (하단 'AI' 버튼, 🔊와 文 사이 — 사용자가 그려 준 자리).
 * 文 번역 모드처럼 페이지 문장을 누를 수 있게 하되, 해석해 달라고 하지 않고 **누른 문장 그대로** 구글 AI 모드에 바로 물음.
 * 사용자가 정한 '뒤에 붙일 말'(기본 없음)이 있으면 한 칸 띄고 붙임 — AI 버튼 길게 누르기로 고름 (Prefs.AI_ASK_TAIL).
 * - 문장 고르기는 translate_pick.js를 그대로 씀 (`__mybTr(true,'','','ask')`: 모든 언어, 옅은 점선, 누르면 Bridge.askPick).
 * - 아래 창(aiWeb·높이 조절 손잡이·✕·뒤로 가기)은 Translate 것을 같이 씀. 창 위쪽 slot에 '방금 보낸 질문' 한 줄 칸 + 「보내기」
 *   (고쳐서 다시 묻기, 키보드가 올라와도 창 위쪽이라 안 가림). 구글 페이지의 입력칸은 건드리지 않음 (바뀌면 깨져서).
 * - 누른 문장은 클립보드에도 복사. 文 모드와 동시에 안 켬. 글자 선택 메뉴 '🤖 AI에게 묻기'도 같은 규칙.
 *
 * <p>1.0.108: 밑줄·강조 **색**도 고를 수 있다 (Prefs.AI_COLOR, "" = 언어별 기본 색).
 * <p>1.0.109: 文의 `언어 표시 설정`과 같은 규약으로 **언어별 표시(체크) + 언어별 색** (Prefs.AI_LANGS·Prefs.AI_COLORS).
 * `__mybTr(true, 언어, 색, 'ask')`로 넘겨 지금 페이지에 바로 다시 칠한다 — 체크를 뺀 언어는 색만 안 보이고
 * 그 문장을 누르면 그대로 질문한다 (문장 찾기는 언어 설정과 무관). 1.0.108의 한 색(AI_COLOR)은 여덟 언어 색으로 한 번 옮긴다.
 * AI 버튼 길게 누르기(또는 더보기 › 도구 › AI 질문 설정) = `showTailDialog` — 붙일 말과 언어별 색·표시를 함께 고르는 둥근 카드.
 */
final class AiAsk implements Feature {
    static final int MENU_ASK_SELECTION = 9003;

    final MainActivity a;

    AiAsk(MainActivity a) {
        this.a = a;
    }

    // ------------------------------------------------------------------ 안드로이드 없이 도는 부분

    /** 보낼 글 만들기·질문 주소·'뒤에 붙일 말'·색 저장값 (tests/AiAskCheck.java). ※ 안드로이드 클래스 넣지 말 것 */
    static final class Pure {
        private Pure() {
        }

        static final int MAX = 2000, TAIL_MAX = 200;
        /** 언어 코드 — `Translate.LANG_CODES`와 같아야 한다. Pure는 안드로이드 클래스(Translate)를 못 읽어서 여기 따로 둔다
         *  (tests/static_checks.py가 두 목록이 같은지 확인). */
        static final String[] LANGS = {"en", "ko", "zh", "ja", "fr", "es", "de", "ru"};
        /** 고르기 창의 '뒤에 붙일 말' ("" = 없음, 문장만) */
        static final String[] PRESETS = {"", "뜻을 쉽게 설명해줘", "요약해줘", "더 자세히 알려줘"};
        /** 밑줄·강조 색을 고르지 않았을 때 (= 언어별 기본 색) */
        static final String DEFAULT_COLOR = "";
        /**
         * 언어별 AI 기본 밑줄 색 (LANGS 순서) — `translate_pick.js`의 `AI_COLORS`와 같은 값이어야 한다.
         * 색을 고르지 않은 언어는 이 색이 칠해진다.
         */
        static final String[] DEFAULT_COLORS = {"#1a73e8", "#d93025", "#a86a00", "#7b2ff2", "#00838f", "#00838f", "#00838f", "#0b8043"};

        /** 공백 정리: 앞뒤 공백, 줄바꿈·연속 공백 → 한 칸 */
        static String clean(String t) {
            return t == null ? "" : t.replaceAll("\\s+", " ").trim();
        }

        /** 저장된 '뒤에 붙일 말' 해석 (없거나 공백뿐이면 "", 너무 길면 자름) */
        static String tail(String saved) {
            String t = clean(saved);
            return t.length() > TAIL_MAX ? t.substring(0, TAIL_MAX) : t;
        }

        /** 보낼 글 = 누른 문장 그대로 + (붙일 말이 있으면 한 칸 띄고). 문장이 비었으면 "" */
        static String query(String sentence, String tail) {
            String s = clean(sentence);
            if (s.isEmpty()) return "";
            String t = tail(tail);
            return t.isEmpty() ? s : s + " " + t;
        }

        /** 질문 주소 (구글 AI 모드, 글 그대로). 비었으면 null */
        static String askUrl(String q) {
            String t = q == null ? "" : q.trim();
            if (t.isEmpty()) return null;
            if (t.length() > MAX) t = t.substring(0, MAX);
            try {
                return "https://www.google.com/search?udm=50&hl=ko&q=" + URLEncoder.encode(t, "UTF-8");
            } catch (Exception e) {
                return null;
            }
        }

        /** 안내에 보일 이름 */
        static String tailName(String tail) {
            String t = tail(tail);
            return t.isEmpty() ? "없음" : "'" + t + "'";
        }

        /** 저장된 색: "#rrggbb"만 받고, 그 밖(빈 값·잘못된 값)은 "" (= 언어별 기본 색) */
        static String color(String saved) {
            String c = saved == null ? "" : saved.trim().toLowerCase();
            return c.matches("#[0-9a-f]{6}") ? c : DEFAULT_COLOR;
        }

        /** 색을 칠할 언어를 고른 적이 없을 때 (= 여덟 언어 전부) */
        static String defaultLangs() {
            return String.join(",", LANGS);
        }

        /**
         * 설정 'aiLangs' 다듬기 — 아는 언어 코드만, 중복 없이, `LANGS` 순서로.
         * 빈 값이면 "" (= 색 표시를 모두 껐다 — 문장을 누르면 질문은 그대로 됨, 文의 `trLangs`와 같은 규약).
         */
        static String langs(String saved) {
            java.util.Set<String> on = new java.util.HashSet<>();
            if (saved != null) {
                for (String p : saved.split(",")) {
                    String c = p.trim().toLowerCase();
                    if (!c.isEmpty()) on.add(c);
                }
            }
            StringBuilder b = new StringBuilder();
            for (String code : LANGS) {
                if (!on.contains(code)) continue;
                if (b.length() > 0) b.append(',');
                b.append(code);
            }
            return b.toString();
        }

        /** 설정 'aiColors'("en:#1a73e8,ko:#d93025") → 언어 코드별 색. 형식이 틀린 값·모르는 언어는 버린다. */
        static java.util.Map<String, String> colors(String saved) {
            java.util.Map<String, String> m = new java.util.HashMap<>();
            if (saved == null) return m;
            for (String p : saved.split(",")) {
                String[] kv = p.split(":");
                if (kv.length != 2) continue;
                String hex = color(kv[1]);
                if (hex.isEmpty()) continue;
                m.put(kv[0].trim().toLowerCase(), hex);
            }
            return m;
        }

        /** 언어별 색 배열 (LANGS 순서, 고르지 않은 언어는 AI 기본 색) */
        static String[] langColors(String saved) {
            String[] c = DEFAULT_COLORS.clone();
            java.util.Map<String, String> m = colors(saved);
            for (int i = 0; i < LANGS.length; i++) {
                String hex = m.get(LANGS[i]);
                if (hex != null) c[i] = hex;
            }
            return c;
        }

        /** 언어별 색 배열 → 설정 'aiColors' 저장값 ("en:#1a73e8,ko:#d93025,…") */
        static String colorsString(String[] c) {
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < LANGS.length; i++) {
                if (b.length() > 0) b.append(',');
                b.append(LANGS[i]).append(':').append(color(c[i]));
            }
            return b.toString();
        }

        /**
         * translate_pick.js 에 넘길 색 문자열 ("en:#3caaff,ko:#d93025") — 고른 언어만 넣는다.
         * 빈 값이면 "" — AI 모드의 언어별 기본 색을 그대로 쓴다 (JS `applyAiColors`).
         */
        static String colorsArg(String saved) {
            java.util.Map<String, String> m = colors(saved);
            StringBuilder b = new StringBuilder();
            for (String code : LANGS) {
                String hex = m.get(code);
                if (hex == null) continue;
                if (b.length() > 0) b.append(',');
                b.append(code).append(':').append(hex);
            }
            return b.toString();
        }

        /**
         * 1.0.108의 한 색('aiColor')을 여덟 언어 색으로 → 'aiColors' 값. 옮길 것이 없으면 null.
         * (이미 'aiColors'가 있으면 옮기지 않는다 — 새 창에서 '색 처음대로'를 눌러도 옛 색이 되살지 않게)
         */
        static String migrate(String oldColor) {
            String c = color(oldColor);
            if (c.isEmpty()) return null;
            StringBuilder b = new StringBuilder();
            for (String code : LANGS) {
                if (b.length() > 0) b.append(',');
                b.append(code).append(':').append(c);
            }
            return b.toString();
        }
    }

    // ------------------------------------------------------------------ 언어별 표시·색 (1.0.109)

    /** 1.0.108의 한 색(aiColor)을 여덟 언어 색(aiColors)으로 한 번 옮긴다 — 새 값이 생기면 다시 안 옮김 */
    private void migrateColor() {
        if (a.prefs == null || a.prefs.contains(Prefs.AI_COLORS)) return;
        String moved = Pure.migrate(a.prefs.getString(Prefs.AI_COLOR, ""));
        // 옮길 색이 없어도 빈 값을 써 둔다 → 다음에 또 옮겨 보지 않는다 (기본 색과 같은 뜻)
        a.prefs.edit().putString(Prefs.AI_COLORS, moved == null ? "" : moved)
                .remove(Prefs.AI_COLOR).apply();
    }

    /** 색을 칠할 언어 (설정 'aiLangs', 기본은 여덟 언어 전부 · 빈 값 = 색 없음) */
    String langs() {
        migrateColor();
        return Pure.langs(a.prefs.getString(Prefs.AI_LANGS, Pure.defaultLangs()));
    }

    /** translate_pick.js 세 번째 인자 ("" = 언어별 기본 색) */
    String colorsArg() {
        migrateColor();
        return Pure.colorsArg(a.prefs.getString(Prefs.AI_COLORS, ""));
    }

    /** 언어별 색 배열 (LANGS 순서, 고르지 않은 언어는 AI 기본 색) */
    private String[] langColors() {
        migrateColor();
        return Pure.langColors(a.prefs.getString(Prefs.AI_COLORS, ""));
    }

    /** 언어별 표시를 저장 (빈 값 = 색 표시 꺼짐) + AI 모드가 켜져 있으면 지금 페이지에 바로 다시 칠함 */
    private void saveLangs(String langs) {
        a.prefs.edit().putString(Prefs.AI_LANGS, Pure.langs(langs)).remove(Prefs.AI_COLOR).apply();
        applyLook();
    }

    /** 언어별 색을 저장 + 지금 페이지에 바로 다시 칠함 */
    private void saveColors(String[] colors) {
        a.prefs.edit().putString(Prefs.AI_COLORS, Pure.colorsString(colors)).remove(Prefs.AI_COLOR).apply();
        applyLook();
    }

    /** AI 모드가 켜져 있으면 지금 페이지에 새 설정으로 다시 칠한다 */
    private void applyLook() {
        if (on && a.web != null) a.web.evaluateJavascript(startJs(), null);
    }

    // ------------------------------------------------------------------ 버튼·켜기/끄기

    boolean on = false;
    private EditText input;
    private TextView sendBtn;

    void refreshButton() {
        if (sendBtn != null) {
            // 둥근 알약 입력칸과 같은 결의 둥근 [보내기] (1.0.108)
            sendBtn.setBackground(SheetUi.round(a, a.aiAccent(), 18));
            sendBtn.setTextColor(a.aiOnAccent());
        }
        if (barItem != null) barItem.setTint(on, a.aiAccent(), a.color(R.color.on_surface_variant));
    }

    // ------------------------------------------------------------------ 하단 바 ✦ 칸

    private BrowserBars.BarItem barItem;

    /** 하단 바의 ✦ AI 질문 (누르면 모드 켜기/끄기, 길게 누르면 '뒤에 붙일 말'·색 고르기) */
    View buildBottomItem() {
        barItem = a.bars.barItem(R.drawable.ic_ai, "AI", v -> setOn(!on));
        barItem.view.setOnLongClickListener(v -> {
            showTailDialog();
            return true;
        });
        refreshButton();
        return barItem.view;
    }

    @Override
    public void onThemeChanged() {
        refreshButton();
    }

    String tail() {
        return Pure.tail(a.prefs.getString(Prefs.AI_ASK_TAIL, ""));
    }

    void setOn(boolean v) {
        if (v && a.translator.on) a.translator.setOn(false); // 文 모드는 끔 (동시에 안 켬)
        on = v;
        refreshButton();
        if (a.web == null) return;
        if (on) {
            a.web.evaluateJavascript(startJs(), null);
            a.toast("AI 모드 켜짐 — " + (langs().isEmpty() ? "색 표시는 꺼져 있어요" : "문장마다 언어별 색이 칠해져요")
                    + ". 문장을 누르면 AI에게 바로 물어봐요 (뒤에 붙일 말: " + Pure.tailName(tail())
                    + " · AI 버튼 길게 누르면 바꾸기)");
        } else {
            a.web.evaluateJavascript("window.__mybTr && __mybTr(false)", null);
            if (a.translator.slotOpen()) a.translator.closePanel();
        }
    }

    /** AI 모드 시작 스크립트 — 표시할 언어(둘째)와 언어별 색(셋째)을 넘김 ("" = 색 없음·기본 색) */
    private String startJs() {
        return Js.TRANSLATE + "__mybTr(true,'" + langs() + "','" + colorsArg().replaceAll("[^a-z0-9,:#]", "") + "','ask')";
    }

    /** 새 페이지에도 다시 */
    @Override
    public void onPageFinished(String url) {
        if (on) a.web.evaluateJavascript(startJs(), null);
    }

    // ------------------------------------------------------------------ 묻기

    /** 누른 문장(또는 선택한 글)을 그대로(+ 뒤에 붙일 말) 구글 AI 모드에 바로 물음. 문장은 클립보드에도 */
    void ask(String text) {
        String s = Pure.clean(text);
        if (s.isEmpty()) return;
        copy(s);
        send(Pure.query(s, tail()));
    }

    /** 글을 그대로 보냄 (위쪽 칸에도 남겨 고쳐서 다시 보낼 수 있게) */
    void send(String q) {
        String url = Pure.askUrl(q);
        if (url == null) {
            a.toast("물어볼 글이 없어요");
            return;
        }
        buildInput();
        if (input != null) {
            input.setText(q.trim());
            input.setSelection(input.length());
            hideKeyboard();
        }
        a.urlBar.clearFocus();
        a.translator.showPanel("✦  AI 질문", true, true);
        a.translator.aiWeb.loadUrl(url);
    }

    private void copy(String t) {
        try {
            ClipboardManager cb = (ClipboardManager) a.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cb != null) cb.setPrimaryClip(ClipData.newPlainText("AI 질문", t));
        } catch (Exception ignored) {
        }
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) a.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null && input != null) imm.hideSoftInputFromWindow(input.getWindowToken(), 0);
        if (input != null) input.clearFocus();
    }

    /** 창 위쪽 '방금 보낸 질문' 한 줄 칸(둥근 알약) + 둥근 「보내기」 (고쳐서 다시 묻기) — 1.0.108 */
    private void buildInput() {
        if (input != null || a.translator.slot == null) return;
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(a.dp(14), a.dp(4), a.dp(12), a.dp(8));

        input = new EditText(a);
        input.setHint("물어볼 글 (고쳐서 다시 보내기)");
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        input.setTextColor(a.color(R.color.on_surface));
        input.setHintTextColor(a.color(R.color.on_surface_variant));
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setImeOptions(EditorInfo.IME_ACTION_SEND);
        input.setOnEditorActionListener((v, id, ev) -> {
            if (id == EditorInfo.IME_ACTION_SEND) {
                send(input.getText().toString());
                return true;
            }
            return false;
        });
        // 둥근 알약 입력칸 (창의 둥근 카드와 같은 결)
        input.setBackground(SheetUi.round(a, a.color(R.color.surface_variant), 20));
        input.setPadding(a.dp(14), a.dp(9), a.dp(14), a.dp(9));
        row.addView(input, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView send = sendBtn = new TextView(a);
        send.setText("보내기");
        send.setTypeface(Typeface.DEFAULT_BOLD);
        send.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        send.setGravity(Gravity.CENTER);
        send.setOnClickListener(v -> send(input.getText().toString()));
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(a.dp(64), a.dp(38));
        sl.leftMargin = a.dp(8);
        row.addView(send, sl);
        refreshButton();
        a.translator.slot.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    // ------------------------------------------------------------------ '뒤에 붙일 말'·언어별 색·표시 고르기 (AI 버튼 길게 누르기)

    /**
     * AI 질문 설정 — 둥근 카드 창(`SheetUi.cardDialog`).
     * ① 질문 뒤에 붙일 말(없음·자주 쓰는 말·직접 입력)
     * ② **언어별 색·표시** — 文의 `언어 표시 설정`과 같다: 언어마다 체크(그 언어에 색을 칠할지) + 오른쪽 색 알약(누르면 12색).
     * 고르면 그 자리에서 저장하고, AI 모드가 켜져 있으면 지금 페이지에 바로 다시 칠한다 (창은 「닫기」로 닫음).
     */
    void showTailDialog() {
        LinearLayout card = SheetUi.card(a, 24);
        card.addView(SheetUi.heading(a, "AI 질문 설정", 17));
        TextView hint = SheetUi.caption(a, "질문 뒤에 붙일 말과, 언어별 색·표시를 고를 수 있어요");
        hint.setSingleLine(false);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = a.dp(4);
        card.addView(hint, hlp);

        card.addView(SheetUi.section(a, "질문 뒤에 붙일 말", 0));
        LinearLayout tailList = new LinearLayout(a);
        tailList.setOrientation(LinearLayout.VERTICAL);
        card.addView(tailList, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        card.addView(SheetUi.section(a, "언어별 색 · 표시", 0));
        TextView langHint = SheetUi.caption(a, "체크를 빼면 그 언어는 색만 안 보이고, 문장을 누르면 그대로 질문해요");
        langHint.setSingleLine(false);
        card.addView(langHint);

        final String[] colors = langColors();
        final LinearLayout langList = new LinearLayout(a);
        langList.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        llp.topMargin = a.dp(4);
        card.addView(langList, llp);

        // 색 처음대로 · 색 모두 끄기 (번역 설정과 같은 두 가지)
        LinearLayout actions = new LinearLayout(a);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        TextView reset = SheetUi.button(a, "색 처음대로", a.color(R.color.surface_variant),
                a.color(R.color.on_surface), v -> {
                    System.arraycopy(Pure.DEFAULT_COLORS, 0, colors, 0, colors.length);
                    saveColors(colors);
                    fillLangList(langList, colors);
                    a.toast("AI 색을 처음대로 돌렸어요");
                });
        TextView off = SheetUi.button(a, "색 모두 끄기", a.color(R.color.surface_variant),
                a.color(R.color.on_surface), v -> {
                    saveLangs("");
                    fillLangList(langList, colors);
                    a.toast("색 표시를 모두 껐어요. 문장을 누르면 그대로 질문해요");
                });
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(0, a.dp(44), 1f);
        alp.rightMargin = a.dp(5);
        actions.addView(reset, alp);
        LinearLayout.LayoutParams alp2 = new LinearLayout.LayoutParams(0, a.dp(44), 1f);
        alp2.leftMargin = a.dp(5);
        actions.addView(off, alp2);
        LinearLayout.LayoutParams acp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        acp.topMargin = a.dp(12);
        card.addView(actions, acp);

        final Dialog d = SheetUi.cardDialog(a, card);
        TextView close = SheetUi.button(a, "닫기", a.color(R.color.surface_variant),
                a.color(R.color.on_surface), v -> d.dismiss());
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, a.dp(SheetUi.BUTTON_H));
        clp.topMargin = a.dp(16);
        card.addView(close, clp);
        fillTailList(tailList);
        fillLangList(langList, colors);
        d.show();
    }

    /** 붙일 말 목록 — 고르면 저장하고 ✓만 그 자리에서 옮긴다 (1.0.108) */
    private void fillTailList(final LinearLayout list) {
        list.removeAllViews();
        final String cur = tail();
        final String custom = Pure.tail(a.prefs.getString(Prefs.AI_ASK_CUSTOM, ""));
        for (final String p : Pure.PRESETS) {
            list.addView(SheetUi.cardChoice(a, p.isEmpty() ? "없음 (문장만)" : p, p.equals(cur), v -> {
                saveTail(p);
                fillTailList(list);
            }));
        }
        if (!custom.isEmpty() && indexOfPreset(custom) < 0) {
            list.addView(SheetUi.cardChoice(a, "직접: " + custom, custom.equals(cur), v -> {
                saveTail(custom);
                fillTailList(list);
            }));
        }
        list.addView(SheetUi.cardChoice(a, "직접 입력…", false, v -> askCustom(custom, () -> fillTailList(list))));
    }

    /**
     * 언어별 줄 (1.0.109) — 왼쪽 체크(그 언어에 색을 칠할지) + 오른쪽 색 알약(누르면 그 언어 색 고르기).
     * 체크를 바꾸면 바로 저장하고 지금 페이지를 다시 칠한다 (체크를 빼도 문장은 찾아 두어 누르면 질문됨).
     */
    private void fillLangList(final LinearLayout list, final String[] colors) {
        list.removeAllViews();
        final String on = "," + langs() + ",";
        for (int i = 0; i < Translate.LANG_CODES.length; i++) {
            final int idx = i;
            final String code = Translate.LANG_CODES[i];
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            android.widget.CheckBox cb = new android.widget.CheckBox(a);
            cb.setText(Translate.LANG_NAMES[i]);
            cb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            cb.setTextColor(a.color(R.color.on_surface));
            cb.setMinHeight(a.dp(48));
            cb.setTag(code);
            cb.setChecked(on.contains("," + code + ","));
            cb.setOnCheckedChangeListener((v, checked) -> saveLangs(checkedLangs(list)));
            row.addView(cb, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView sw = new TextView(a);
            sw.setGravity(Gravity.CENTER);
            sw.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            sw.setTextColor(a.color(R.color.on_surface));
            sw.setPadding(a.dp(12), a.dp(6), a.dp(12), a.dp(6));
            paintLangSwatch(sw, colors[idx], idx);
            sw.setOnClickListener(v -> pickLangColor(idx, colors, () -> fillLangList(list, colors)));
            row.addView(sw);
            list.addView(row);
        }
    }

    /** 목록에서 체크된 언어 코드 ("en,ko", 없으면 "") — 체크를 바꾼 그 자리에서 저장하려고 */
    private static String checkedLangs(LinearLayout list) {
        StringBuilder b = new StringBuilder();
        for (int r = 0; r < list.getChildCount(); r++) {
            View row = list.getChildAt(r);
            if (!(row instanceof LinearLayout)) continue;
            LinearLayout l = (LinearLayout) row;
            if (l.getChildCount() == 0 || !(l.getChildAt(0) instanceof android.widget.CheckBox)) continue;
            android.widget.CheckBox cb = (android.widget.CheckBox) l.getChildAt(0);
            if (!cb.isChecked() || !(cb.getTag() instanceof String)) continue;
            if (b.length() > 0) b.append(',');
            b.append((String) cb.getTag());
        }
        return b.toString();
    }

    /** 색 알약: 페이지에 칠해지는 것처럼 옅은 바탕 + 진한 테두리 (번역 설정과 같은 결) + 색 이름 */
    private void paintLangSwatch(TextView sw, String hex, int idx) {
        a.translator.paintSwatch(sw, hex);
        sw.setText(hex.equalsIgnoreCase(Pure.DEFAULT_COLORS[idx]) ? "기본" : Translate.colorName(hex));
        sw.setTypeface(Typeface.DEFAULT_BOLD);
    }

    /** 그 언어의 색 고르기 — 둥근 카드에 'AI 기본 색' + 번역과 같은 12색(4개씩 3줄) */
    private void pickLangColor(final int idx, final String[] colors, final Runnable after) {
        LinearLayout card = SheetUi.card(a, 24);
        card.addView(SheetUi.heading(a, Translate.LANG_NAMES[idx] + " 색", 17));
        TextView hint = SheetUi.caption(a, "번역 모드와 같은 12색이에요");
        hint.setSingleLine(false);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = a.dp(4);
        card.addView(hint, hlp);

        final Dialog[] holder = new Dialog[1];
        final LinearLayout grid = new LinearLayout(a);
        grid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        glp.topMargin = a.dp(10);
        card.addView(grid, glp);
        final Runnable close = () -> {
            if (holder[0] != null) holder[0].dismiss();
            if (after != null) after.run();
        };

        LinearLayout row = null;
        for (int i = 0; i < Translate.PALETTE.length; i++) {
            if (i % 4 == 0) {
                row = new LinearLayout(a);
                row.setOrientation(LinearLayout.HORIZONTAL);
                grid.addView(row, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            final String hex = Translate.PALETTE[i];
            final String name = Translate.PALETTE_NAMES[i];
            TextView t = new TextView(a);
            t.setGravity(Gravity.CENTER);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            t.setTextColor(a.color(R.color.on_surface));
            a.translator.paintSwatch(t, hex);
            if (hex.equalsIgnoreCase(colors[idx])) {
                t.setText("✓ " + name);
                t.setTypeface(Typeface.DEFAULT_BOLD);
            }
            t.setOnClickListener(v -> {
                colors[idx] = hex;
                saveColors(colors);
                close.run();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, a.dp(44), 1f);
            lp.setMargins(a.dp(4), a.dp(5), a.dp(4), a.dp(5));
            row.addView(t, lp);
        }

        TextView back = SheetUi.button(a, "AI 기본 색으로", a.color(R.color.surface_variant),
                a.color(R.color.on_surface), v -> {
                    colors[idx] = Pure.DEFAULT_COLORS[idx];
                    saveColors(colors);
                    close.run();
                });
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, a.dp(SheetUi.BUTTON_H));
        blp.topMargin = a.dp(14);
        card.addView(back, blp);

        Dialog d = SheetUi.cardDialog(a, card);
        holder[0] = d;
        d.show();
    }

    private static int indexOfPreset(String t) {
        for (int i = 0; i < Pure.PRESETS.length; i++) if (Pure.PRESETS[i].equals(t)) return i;
        return -1;
    }

    private void askCustom(String prev, final Runnable after) {
        final EditText e = new EditText(a);
        e.setSingleLine(true);
        e.setHint("예: 영어로 답해줘");
        e.setText(prev);
        e.setSelection(e.length());
        LinearLayout box = new LinearLayout(a);
        box.setPadding(a.dp(20), a.dp(8), a.dp(20), 0);
        box.addView(e, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        new android.app.AlertDialog.Builder(a)
                .setTitle("뒤에 붙일 말 직접 입력")
                .setView(box)
                .setPositiveButton("저장", (d, w) -> {
                    String t = Pure.tail(e.getText().toString());
                    if (!t.isEmpty()) a.prefs.edit().putString(Prefs.AI_ASK_CUSTOM, t).apply();
                    saveTail(t);
                    if (after != null) after.run();
                })
                .setNegativeButton("취소", null)
                .show();
    }

    private void saveTail(String t) {
        a.prefs.edit().putString(Prefs.AI_ASK_TAIL, Pure.tail(t)).apply();
        a.toast("뒤에 붙일 말: " + Pure.tailName(t));
    }
}
