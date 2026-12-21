package com.hsh.mybrowser;

import android.app.Dialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.speech.tts.TextToSpeech;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.method.LinkMovementMethod;
import android.text.style.BackgroundColorSpan;
import android.text.style.ClickableSpan;
import android.text.style.ForegroundColorSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 독립 확장 기능 허브 (`ExtensionHub`) — Antigravity.
 *
 * <p>브라우저 본체와 섞이지 않도록 사이트별 특수 기능을 확장 프로그램 단위로 격리한다.
 * 스위치가 꺼져 있으면 웹페이지에 JS를 한 줄도 주입하지 않으며, 끄는 순간 teardown 함수로
 * 페이지 안 자막 카드·타이머·리스너를 즉시 정리한다.
 *
 * <h3>2.0.26 — 하단 툴바 위 카드 ↔ 떠 있는 팝업</h3>
 * 유튜브 이중 자막 카드는 기본으로 <b>하단 툴바 바로 위</b>에 붙는다(`setBottomInset` → `window.__mybExtBottomPx`,
 * 값은 `FullscreenBar.applyP`가 지금 보이는 하단 바 높이로 알려 준다 — 바가 숨으면 0이라 화면 맨 아래로 간다).
 * 확장 카드의 `떠 있는 팝업으로 보기` 스위치(`Pure.popupKey`, 기본 꺼짐)를 켜면 손가락으로 끌어 옮길 수 있는
 * 팝업이 된다(`setPopup` → `window.__mybExtPopup_yt_lr`). 값은 앱이 저장해 다음 페이지에도 그대로다.
 */
final class ExtensionHub implements Feature {

    static final float CARD_MAX_DP = 380f;

    final MainActivity a;
    private Dialog dialog;
    private LinearLayout card;
    private ScrollView scroll;
    /** 지금 보이는 하단 툴바 높이(px) — FullscreenBar.applyP가 알려 준다 (2.0.26) */
    private int bottomPx = 0;
    /** 사전 카드 🔊 발음용 — 한 번 만들고 다시 쓴다 (매번 만들면 첫 소리가 1초 넘게 늦다, 2.0.29) */
    private TextToSpeech tts;
    private boolean ttsReady = false;
    private String pendingSpeak = null;
    /**
     * 2.0.37 🔊 — 앱이 직접 받은 구글 TTS mp3 재생.
     * 웹뷰 안 `new Audio(translate_tts…)`는 `Referer: https://m.youtube.com/` 때문에 **HTTP 404**이고,
     * 앱이 **Referer 없이** 받아 이 플레이어로 들려준다(실패하면 기기 TTS 0.9배속).
     */
    private static final String GTTS_URL =
            "https://translate.google.com/translate_tts?ie=UTF-8&client=tw-ob&tl=en&q=";
    private MediaPlayer gttsPlayer;
    private HttpURLConnection gttsConn;
    private File gttsFile;
    private int speakSeq = 0;          // 새 발음이 오면 이전 요청(늦게 끝난 다운로드·재생)을 무시한다
    private String gttsText = null;    // 지금 요청한 말 — 재생이 실패하면 기기 TTS로 넘긴다

    // ------------------------------------------------------------------ 전체화면 네이티브 이중 자막 오버레이
    private static final Pattern WORD_PAT = Pattern.compile("[A-Za-z][A-Za-z'-]*");
    private static final int[] FS_ALPHA_STEPS = {100, 85, 65, 45, 25, 0};
    private static final String[] FS_ALPHA_LABELS = {
            "100% · 완전 불투명",
            "85% · 진하게 (기본)",
            "65% · 보통",
            "45% · 반투명",
            "25% · 옅게",
            "0% · 배경 없음 (글자만)"
    };
    private LinearLayout fsSubCard;
    private TextView fsOrigView, fsKoView;
    private TextView fsBtnPause, fsBtnKo, fsBtnAlpha;
    private TextView fsCtrlPill;
    /** 제어 줄 알약 — 폭에 따라 1~2줄로 나눠 오른쪽 `끄기`까지 다 보이게 (2.0.40) */
    private LinearLayout fsCtrlWrap;
    private final List<TextView> fsCtrlPills = new ArrayList<>();
    private int fsInnerW = 0;
    private LinearLayout fsDictBox;
    private ScrollView fsDictScroll;
    private TextView fsDictTitle, fsDictBody, fsDictSayEn;
    /** 전체화면 사전 박스의 ☆/★ 저장 버튼 (2.0.40) */
    private TextView fsDictStar;
    /** 단어장 — 브라우저 설정과 분리된 저장소 (2.0.40) */
    private YtVocabStore vocabStore;
    private YtVocabUi vocabUi;
    private String fsOrig = "";
    private String fsKo = "";
    private boolean fsAutoPause = false;
    private boolean fsShowKo = true;
    private String fsDictWord = "";
    private String fsDictEn = "";
    /** 하단 8칸의 '이중 자막' 칸 (2.0.37) */
    private BrowserBars.BarItem barItem;

    ExtensionHub(MainActivity a) {
        this.a = a;
    }

    // ------------------------------------------------------------------ 순수 로직 (tests/ExtensionHubCheck.java)

    static final class Pure {
        private Pure() {
        }

        static final String EXT_YT_LR = "yt_lr";
        /** 확장 아래 붙는 스위치 이름 — 기본 꺼짐 = 하단 툴바 위에 고정 (2.0.26) */
        static final String POPUP_TITLE = "떠 있는 팝업으로 보기";
        /** 전체화면에서도 이중 자막 네이티브 바를 띄울지 — 기본 켜짐 */
        static final String FS_TITLE = "전체화면에서도 자막 보기";

        static final class Ext {
            final String id;
            final String name;
            final String summary;
            final boolean defaultOn;

            Ext(String id, String name, String summary, boolean defaultOn) {
                this.id = id;
                this.name = name;
                this.summary = summary;
                this.defaultOn = defaultOn;
            }
        }

        static final Ext[] ALL = {
                new Ext(EXT_YT_LR,
                        "유튜브 이중 자막",
                        "주소창 아래 원어·한글 자막과 단어 사전",
                        false),
        };

        static String prefKey(String id) {
            return "ext_on_" + id;
        }

        /** 확장별 '떠 있는 팝업으로 보기' (기본 꺼짐 = 하단 툴바 위 고정) — 이름은 Prefs에 모아 둔다 */
        static String popupKey(String id) {
            return Prefs.EXT_POPUP_PREFIX + id;
        }

        /** 확장별 '전체화면에서도 자막 보기' (기본 켜짐) */
        static String fsKey(String id) {
            return "ext_fs_" + id;
        }

        /** 전체화면 이중 자막 카드 배경 불투명도 (0·35·60·85%, 기본 85%) */
        static String fsAlphaKey(String id) {
            return "ext_fs_alpha_" + id;
        }

        static String teardownJs(String id) {
            return "if(window.__mybExtOff_" + id + ")window.__mybExtOff_" + id + "();";
        }

        /** 하단 툴바가 지금 보이는 높이(px)를 페이지에 알리는 한 줄 — 카드가 그만큼 비켜 앉는다 (2.0.26) */
        static String bottomJs(int px) {
            return "if(window.__mybExtBottomPx)window.__mybExtBottomPx(" + Math.max(0, px) + ");";
        }

        /** 떠 있는 팝업으로 보기 ↔ 하단 툴바 위 고정 (2.0.26) */
        static String popupJs(String id, boolean on) {
            return "if(window.__mybExtPopup_" + id + ")window.__mybExtPopup_" + id + "(" + (on ? "1" : "0") + ");";
        }

        /**
         * 전체화면 네이티브 자막 바를 지금 보여 주고 있는지 페이지에 알린다 (2.0.40).
         * 페이지는 이 값을 보고 **전체화면에서도 유튜브 기본 자막(CC)을 숨길지** 정한다 —
         * 앱의 자막 바가 떠 있는데 유튜브 자막이 뒤에 겹쳐 보이면 글자가 두 겹으로 겹친다.
         */
        static String fsSubJs(boolean on) {
            return "if(typeof window.__mybExtFsSub==='function')window.__mybExtFsSub(" + (on ? "1" : "0") + ");";
        }

        /** 페이지를 열 때 심는 전체화면 자막 바 시작값 (2.0.40) */
        static String fsSubSeed(boolean on) {
            return "window.__mybExtFsSub=" + (on ? "1" : "0") + ";";
        }

        /** 페이지를 열 때 심는 시작값 — 첫 그리기부터 제자리에 있게 (2.0.26) */
        static String dockSeed(int px) {
            return "window.__mybExtDock=" + Math.max(0, px) + ";";
        }

        static boolean matchesUrl(String id, String url) {
            if (url == null || url.isEmpty()) return false;
            if (EXT_YT_LR.equals(id)) {
                String u = url.toLowerCase();
                return u.contains("youtube.com/") || u.contains("youtu.be/");
            }
            return false;
        }

        static String summary(int onCount, int total) {
            if (onCount <= 0) return "꺼짐";
            return "켜짐 · " + onCount + "개";
        }
    }

    // ------------------------------------------------------------------ 상태 조회 · 전환

    boolean isOn(String id) {
        if (a.prefs == null) return false;
        for (Pure.Ext e : Pure.ALL) {
            if (e.id.equals(id)) return a.prefs.getBoolean(Pure.prefKey(id), e.defaultOn);
        }
        return false;
    }

    void setOn(String id, boolean on) {
        if (a.prefs != null) a.prefs.edit().putBoolean(Pure.prefKey(id), on).apply();
        if (a.web == null) return;
        if (on) {
            if (Pure.matchesUrl(id, a.currentUrl)) {
                String s = scriptFor(id);
                if (!s.isEmpty()) a.web.evaluateJavascript(s, null);
            }
        } else {
            a.web.evaluateJavascript(Pure.teardownJs(id), null);
            if (Pure.EXT_YT_LR.equals(id)) hideFsSub();
        }
        syncFsSub();
    }

    /** 확장을 떠 있는 팝업으로 볼지 (기본 꺼짐 = 하단 툴바 위 고정) — 2.0.26 */
    boolean isPopup(String id) {
        if (a.prefs == null) return false;
        for (Pure.Ext e : Pure.ALL) {
            if (e.id.equals(id)) return a.prefs.getBoolean(Pure.popupKey(id), false);
        }
        return false;
    }

    /** 팝업 ↔ 고정을 저장하고 지금 페이지에 바로 알린다 (재주입 없이) — 2.0.26 */
    void setPopup(String id, boolean on) {
        if (a.prefs != null) a.prefs.edit().putBoolean(Pure.popupKey(id), on).apply();
        push(Pure.popupJs(id, on));
    }

    /** 전체화면에서도 이중 자막 바를 표시할지 (기본 켜짐) */
    boolean isFsOn(String id) {
        if (a.prefs == null) return true;
        return a.prefs.getBoolean(Pure.fsKey(id), true);
    }

    void setFsOn(String id, boolean on) {
        if (a.prefs != null) a.prefs.edit().putBoolean(Pure.fsKey(id), on).apply();
        syncFsSub();
        refreshFsPill();
    }

    // ------------------------------------------------------------------ 단어장 (2.0.40)

    /**
     * 단어장 저장소 — 브라우저 설정(`Prefs`)과 **다른 파일**(`YtVocabStore.FILE`)이라 서로 섞이지 않는다.
     * `ExtensionHub`는 MainActivity 필드 초기화 때 만들어지므로(p.prefs 아직 null) 생성자가 아닌 **처음 쓸 때** 만든다.
     */
    YtVocabStore vocab() {
        if (vocabStore == null) vocabStore = new YtVocabStore(a);
        return vocabStore;
    }

    /** 단어장·맞추기 창 — 0 = 단어장, 1 = 맞추기 (더보기·사전 카드·전체화면 사전에서 연다) */
    void showVocab(int tab) {
        if (vocabUi == null) vocabUi = new YtVocabUi(a, vocab());
        vocabUi.show(tab);
    }

    boolean isVocabOpen() {
        return vocabUi != null && vocabUi.isOpen();
    }

    void hideVocab() {
        if (vocabUi != null) vocabUi.hide();
    }

    /** 단어장이 바뀌었을 때(앱 화면에서 삭제) 페이지의 자막 노란 표시도 바로 고친다 */
    void pushVocabToPage() {
        if (a.web == null) return;
        String js = "if(window.__mybExtVocabSync)window.__mybExtVocabSync("
                + JSONObject.quote(vocab().keysJson()) + ");";
        push(js);
        if (fsSubCard != null) updateFsSubContent();   // 전체화면 오버레이도 다시 칠한다
    }

    int fsAlphaPct(String id) {
        if (a.prefs == null) return 85;
        return a.prefs.getInt(Pure.fsAlphaKey(id), 85);
    }

    void setFsAlpha(String id, int pct) {
        if (a.prefs != null) a.prefs.edit().putInt(Pure.fsAlphaKey(id), pct).apply();
        applyFsCardAlpha();
    }

    /** 해상도·배속처럼 목록 카드(PillMenu)로 투명도를 한 번에 고른다 */
    void showFsAlphaList(final String id) {
        if (a.video == null || a.video.list == null) return;
        int cur = fsAlphaPct(id);
        int checked = 1; // 기본 85%
        for (int i = 0; i < FS_ALPHA_STEPS.length; i++) {
            if (FS_ALPHA_STEPS[i] == cur) {
                checked = i;
                break;
            }
        }
        a.video.list.show("자막 배경 투명도", "원하는 투명도를 바로 고르세요",
                FS_ALPHA_LABELS, checked, idx -> setFsAlpha(id, FS_ALPHA_STEPS[idx]));
    }

    /** VideoControls 2줄에 붙는 전체화면 이중 자막 ON/OFF 알약 — 유튜브 전체화면 + 확장 켜짐일 때만 표시 */
    TextView buildFsPill() {
        fsCtrlPill = a.video.pill("자막 ON");
        fsCtrlPill.setVisibility(View.GONE);
        fsCtrlPill.setOnClickListener(v -> {
            boolean next = !isFsOn(Pure.EXT_YT_LR);
            setFsOn(Pure.EXT_YT_LR, next);
            a.video.showControls();
        });
        return fsCtrlPill;
    }

    void refreshFsPill() {
        if (fsCtrlPill == null) return;
        boolean show = a.video != null && a.video.customView != null
                && isOn(Pure.EXT_YT_LR) && Pure.matchesUrl(Pure.EXT_YT_LR, a.currentUrl);
        fsCtrlPill.setVisibility(show ? View.VISIBLE : View.GONE);
        if (!show) return;
        boolean on = isFsOn(Pure.EXT_YT_LR);
        fsCtrlPill.setText(on ? "자막 ON" : "자막 OFF");
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(a.dp(16));
        if (on) {
            g.setColor(0xD9223A5E);
            g.setStroke(Math.max(1, a.dp(1)), 0xFF8AB4F8);
            fsCtrlPill.setTextColor(0xFF8AB4F8);
        } else {
            g.setColor(0xB3000000);
            g.setStroke(Math.max(1, a.dp(1)), 0x44FFFFFF);
            fsCtrlPill.setTextColor(Color.WHITE);
        }
        fsCtrlPill.setBackground(g);
    }

    /**
     * 하단 툴바가 지금 웹 화면을 얼마나 덮고 있는지 — `FullscreenBar.applyP`가 부른다 (2.0.26).
     * 값이 바뀔 때만 페이지에 넣으므로 스크롤·애니메이션 프레임마다 JS를 부르지 않는다.
     */
    void setBottomInset(int px) {
        int v = Math.max(0, px);
        if (v == bottomPx) return;
        bottomPx = v;
        push(Pure.bottomJs(v));
    }

    /** 켜져 있고 지금 주소에 맞는 확장에게만 한 줄 넣는다 (꺼져 있으면 페이지에 아무것도 안 넣는다) */
    private void push(String js) {
        if (a.web == null || js == null || js.isEmpty()) return;
        for (Pure.Ext e : Pure.ALL) {
            if (isOn(e.id) && Pure.matchesUrl(e.id, a.currentUrl)) {
                a.web.evaluateJavascript(js, null);
                return;
            }
        }
    }

    private String scriptFor(String id) {
        if (Pure.EXT_YT_LR.equals(id) && Js.EXT_YT_LR != null) {
            return "window.__mybExtDark=" + (a.isNight() ? "1" : "0") + ";"
                    + "window.__mybExtPopup=" + (isPopup(id) ? "1" : "0") + ";"
                    + Pure.fsSubSeed(isFsOn(id))
                    + Pure.dockSeed(bottomPx)
                    + Js.EXT_YT_LR;
        }
        return "";
    }

    String menuSummary() {
        int on = 0;
        for (Pure.Ext e : Pure.ALL) if (isOn(e.id)) on++;
        return Pure.summary(on, Pure.ALL.length);
    }

    // ------------------------------------------------------------------ 하단 8칸의 '이중 자막' 칸

    /**
     * 하단 툴바 '이중 자막' 칸 — 왼쪽에 자막(CC) 아이콘, 오른쪽에 **두 줄** `이중` / `자막`
     * (2.0.37 — 사용자 지시 "이중자막을 2줄로 써서 공간을 확보하고 지금 이중자막 왼쪽에 있는건 아이콘으로").
     * 누르면 켜기/끄기, 켜져 있으면 강조색 아이콘·글자 + 옅은 강조색 알약 바탕(`BarItem.setTint`).
     * 저장값은 확장 기능 창의 스위치와 **같은** `ext_on_yt_lr` 하나라 두 곳이 어긋나지 않는다.
     */
    View buildBottomItem() {
        barItem = a.bars.twoLineItem(R.drawable.ic_subtitles, "이중\n자막", v -> toggleFromBar());
        refreshBarItem();
        return barItem.view;
    }

    /** 하단 칸에서 켜고 끈다 — 켜면 지금 페이지가 유튜브일 때 바로 주입, 끄면 그 자리에서 정리 */
    void toggleFromBar() {
        boolean on = !isOn(Pure.EXT_YT_LR);
        setOn(Pure.EXT_YT_LR, on);
        refreshBarItem();
        a.toast(on ? "유튜브 이중 자막을 켰어요 · 유튜브에서만 보여요" : "유튜브 이중 자막을 껐어요");
    }

    /** 저장값에서 켜짐/꺼짐을 다시 읽어 칸 색을 맞춘다 (페이지 이동·앱 복귀·테마·확장 창에서 바꾼 뒤) */
    void refreshBarItem() {
        if (barItem == null) return;
        barItem.setTint(isOn(Pure.EXT_YT_LR), a.accent(), a.color(R.color.on_surface_variant));
    }

    // ------------------------------------------------------------------ 카드 UI

    boolean isOpen() {
        return dialog != null && dialog.isShowing();
    }

    void hide() {
        if (dialog != null && dialog.isShowing()) dialog.dismiss();
        dialog = null;
        card = null;
        scroll = null;
    }

    void show() {
        hide();
        card = SheetUi.card(a, 20);
        card.addView(SheetUi.heading(a, "확장 기능", 17));
        TextView cap = SheetUi.caption(a, "끄면 웹페이지에 코드를 전혀 넣지 않아요");
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = a.dp(4);
        clp.bottomMargin = a.dp(12);
        card.addView(cap, clp);

        LinearLayout list = SheetUi.body(a);
        for (final Pure.Ext e : Pure.ALL) {
            list.addView(extRow(e));
        }
        // 2.0.40 — 단어장은 확장과 별개의 저장소지만, 드는 곳은 여기(확장 기능)에 둔다
        TextView vocabTitle = SheetUi.section(a, "단어장");
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        vlp.topMargin = a.dp(10);
        list.addView(vocabTitle, vlp);
        list.addView(vocabRow());
        scroll = SheetUi.scroll(a, list);
        card.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        dialog = SheetUi.cardDialog(a, card, CARD_MAX_DP);
        dialog.setOnDismissListener(d -> {
            dialog = null;
            card = null;
            scroll = null;
        });
        dialog.show();
        SheetUi.capCard(a, card, scroll);
    }

    /** `⭐ 단어장` 줄 — 저장한 단어 목록·뜻 맞추기로 간다 (확장이 꺼져 있어도 열리게 둔다: 저장소가 따로다) */
    private View vocabRow() {
        int n = vocab().count();
        LinearLayout r = SheetUi.row(a, 0, "⭐ 단어장",
                n == 0 ? "담은 단어 없음 · 자막에서 단어를 눌러 ☆ 즐겨찾기" : "담은 단어 " + n + "개 · 뜻 맞추기",
                true, v -> {
                    hide();
                    showVocab(0);
                });
        r.setPadding(a.dp(12), a.dp(4), a.dp(12), a.dp(4));
        return r;
    }

    /** 확장 하나 — 켜고 끄는 줄 + (켜져 있으면) `떠 있는 팝업으로 보기` 줄 (2.0.26) */
    private View extRow(final Pure.Ext e) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.bottomMargin = a.dp(8);
        box.setLayoutParams(blp);

        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(a.dp(12), a.dp(11), a.dp(10), a.dp(11));
        row.setBackground(SheetUi.round(a, a.color(R.color.surface_variant), 14));

        LinearLayout texts = new LinearLayout(a);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(SheetUi.heading(a, e.name, 14));
        texts.addView(SheetUi.caption(a, e.summary));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.rightMargin = a.dp(8);
        row.addView(texts, tlp);

        final LinearLayout popup = popupRow(e);
        final LinearLayout fsOpt = fsRow(e);
        boolean onNow = isOn(e.id);
        popup.setVisibility(onNow ? View.VISIBLE : View.GONE);
        fsOpt.setVisibility(onNow ? View.VISIBLE : View.GONE);

        Switch sw = SheetUi.toggle(a, onNow);
        sw.setOnCheckedChangeListener((b, checked) -> {
            setOn(e.id, checked);
            popup.setVisibility(checked ? View.VISIBLE : View.GONE);   // 끄면 하위 스위치도 숨긴다
            fsOpt.setVisibility(checked ? View.VISIBLE : View.GONE);
            refreshBarItem();   // 하단 '이중 자막' 칸과 같은 저장값 — 두 곳 표시가 어긋나지 않게 (2.0.37)
            a.toast(e.name + (checked ? "을 켰어요" : "을 껐어요"));
        });
        row.addView(sw);
        row.setOnClickListener(v -> sw.toggle());

        box.addView(row);
        box.addView(popup);
        box.addView(fsOpt);
        return box;
    }

    /** `전체화면에서도 자막 보기` 스위치 — 전체화면 네이티브 이중 자막 바 ON/OFF (기본 켜짐) */
    private LinearLayout fsRow(final Pure.Ext e) {
        String onSum = "켜짐 · 전체화면 영상 위에 자막 표시";
        String offSum = "꺼짐 · 전체화면에서는 숨김";
        Switch sw = SheetUi.toggle(a, isFsOn(e.id));
        LinearLayout[] holder = new LinearLayout[1];
        LinearLayout r = SheetUi.row(a, R.drawable.ic_fullscreen, Pure.FS_TITLE,
                isFsOn(e.id) ? onSum : offSum, false, v -> {
                    boolean on = !isFsOn(e.id);
                    setFsOn(e.id, on);
                    sw.setChecked(on);
                    TextView sum = SheetUi.summaryOf(holder[0]);
                    if (sum != null) sum.setText(on ? onSum : offSum);
                });
        holder[0] = r;
        r.addView(sw, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        r.setPadding(a.dp(30), a.dp(4), a.dp(12), a.dp(4));
        return r;
    }

    /**
     * `떠 있는 팝업으로 보기` 스위치 — 기본 꺼짐이면 자막 카드가 **하단 툴바 바로 위에 고정**,
     * 켜면 손가락으로 끌어 옮기는 팝업이 된다(2.0.26). 글자·스위치·배경은 앱 설정의 다른 줄과 같다(SheetUi.row).
     */
    private LinearLayout popupRow(final Pure.Ext e) {
        String onSum = "켜짐 · 손가락으로 옮겨요";
        String offSum = "꺼짐 · 하단 바 위에 붙어 있어요";
        Switch sw = SheetUi.toggle(a, isPopup(e.id));
        LinearLayout[] holder = new LinearLayout[1];
        LinearLayout r = SheetUi.row(a, R.drawable.ic_fullscreen, Pure.POPUP_TITLE,
                isPopup(e.id) ? onSum : offSum, false, v -> {
                    boolean on = !isPopup(e.id);
                    setPopup(e.id, on);
                    sw.setChecked(on);
                    TextView sum = SheetUi.summaryOf(holder[0]);
                    if (sum != null) sum.setText(on ? onSum : offSum);
                });
        holder[0] = r;
        r.addView(sw, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        r.setPadding(a.dp(30), a.dp(4), a.dp(12), a.dp(4));   // 확장 아래 딸린 설정임을 들여쓰기로 보인다
        return r;
    }

    // ------------------------------------------------------------------ Feature 알림

    @Override
    public String pageScript(String url) {
        StringBuilder sb = new StringBuilder();
        for (Pure.Ext e : Pure.ALL) {
            if (isOn(e.id) && Pure.matchesUrl(e.id, url)) {
                sb.append(scriptFor(e.id));
            }
        }
        return sb.toString();
    }

    /** 페이지가 바뀌면 하단 칸 색을 저장값에서 다시 읽는다 (2.0.37 — 새로 만든 화면·재개 뒤에도 맞게) */
    @Override
    public void onResume() {
        refreshBarItem();
    }

    @Override
    public void onUrlChanged(String url) {
        refreshBarItem();   // 2.0.37 — 하단 '이중 자막' 칸 색을 저장값에서 다시 읽는다
        if (!Pure.matchesUrl(Pure.EXT_YT_LR, url)) {
            fsOrig = "";
            fsKo = "";
            hideFsSub();
        } else {
            syncFsSub();
        }
    }

    @Override
    public void onVideoUiChanged() {
        syncFsSub();
    }

    @Override
    public void onThemeChanged() {
        refreshBarItem();   // ThemeHelper가 라벨 색을 다시 칠한 뒤라 강조색을 다시 입힌다
        if (a.web != null && isOn(Pure.EXT_YT_LR) && Pure.matchesUrl(Pure.EXT_YT_LR, a.currentUrl)) {
            a.web.evaluateJavascript("if(window.__mybExtTheme_yt_lr)window.__mybExtTheme_yt_lr("
                    + (a.isNight() ? "1" : "0") + ");", null);
        }
        if (fsSubCard != null) syncFsSub();
    }

    @Override
    public void onScreenChanged() {
        if (isOpen()) {
            SheetUi.relayout(dialog, a, CARD_MAX_DP);
            SheetUi.capCard(a, card, scroll);
        }
        if (isVocabOpen()) vocabUi.relayout();   // 2.0.40 — 폴드 접기·펼치기·회전
        if (fsSubCard != null) layoutFsSub();
    }

    @Override
    public boolean onBack() {
        if (isVocabOpen()) {   // 2.0.40 — 단어장 창이 열려 있으면 그것부터 닫는다
            hideVocab();
            return true;
        }
        if (!isOpen()) return false;
        hide();
        return true;
    }

    // ------------------------------------------------------------------ 전체화면 네이티브 이중 자막 바

    /** Bridge.ytSub → 원어·한글 자막 동기화 (전체화면에서 네이티브 오버레이 갱신) */
    void onYtSubtitle(final String orig, final String ko, final boolean autoPause, final boolean showKo) {
        a.runOnUiThread(() -> {
            fsOrig = orig == null ? "" : orig.trim();
            fsKo = ko == null ? "" : ko.trim();
            fsAutoPause = autoPause;
            fsShowKo = showKo;
            if (fsSubCard != null) updateFsSubContent();
        });
    }

    /** Bridge.ytDict → 전체화면 오버레이 안 단어 사전 표시
     *  2.0.39 — 한글 뜻(최대 4개)·영영 풀이(최대 3개 + 예문)가 줄바꿈 그대로 여러 줄로 온다.
     *  본문은 `fsDictScroll`(최대 116dp) 안에서 스크롤되어 카드가 화면을 덮지 않는다(페이지 카드의 .dbody와 같은 규칙). */
    void onYtDict(final String word, final String phonetic, final String ko, final String en) {
        a.runOnUiThread(() -> {
            if (fsSubCard == null || fsDictBox == null) return;
            fsDictWord = word == null ? "" : word.trim();
            fsDictEn = en == null ? "" : en.trim();
            if (fsDictWord.isEmpty()) {
                fsDictBox.setVisibility(View.GONE);
                return;
            }
            String head = fsDictWord + (phonetic != null && !phonetic.isEmpty() ? "  " + phonetic : "");
            fsDictTitle.setText(head);
            String body = (ko == null || ko.isEmpty() ? "뜻을 찾지 못했어요" : ko)
                    + (!fsDictEn.isEmpty() ? "\n" + fsDictEn : "");
            fsDictBody.setText(body);
            if (fsDictSayEn != null) fsDictSayEn.setVisibility(fsDictEn.isEmpty() ? View.GONE : View.VISIBLE);
            fsDictBox.setVisibility(View.VISIBLE);
            refreshFsStar();
            capDictScroll();
        });
    }

    /** 전체화면 사전 박스의 ☆/★ — 페이지에 지금 담겨 있는지 묻는다 (사전 데이터는 페이지가 들고 있다) */
    private void refreshFsStar() {
        if (fsDictStar == null || a.web == null) return;
        final String w = fsDictWord;
        if (w == null || w.isEmpty()) return;
        a.web.evaluateJavascript("(function(){try{return (window.__mybExtVocabHas?window.__mybExtVocabHas("
                + JSONObject.quote(w) + "):0)?'1':'0';}catch(e){return '0';}})()", v -> {
            if (fsDictStar == null) return;
            boolean on = v != null && v.contains("1");
            paintFsStar(on);
        });
    }

    private void paintFsStar(boolean on) {
        if (fsDictStar == null) return;
        fsDictStar.setText(on ? "★ 저장됨" : "☆ 저장");
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(a.dp(12));
        if (on) {
            g.setColor(0xFF223A5E);
            g.setStroke(Math.max(1, a.dp(1)), 0xFF8AE0A0);
            fsDictStar.setTextColor(0xFF8AE0A0);
        } else {
            g.setColor(0x33FFFFFF);
            fsDictStar.setTextColor(0xFFE7EAF0);
        }
        fsDictStar.setBackground(g);
    }

    /** 사전 본문 높이를 내용에 맞추되 최대 116dp — 넘으면 그 안에서 스크롤한다 (2.0.39) */
    private void capDictScroll() {
        if (fsDictScroll == null || fsDictBody == null) return;
        final int cap = a.dp(116);
        fsDictScroll.post(() -> {
            if (fsDictScroll == null || fsDictBody == null) return;
            int full = fsDictBody.getHeight();
            ViewGroup.LayoutParams lp = fsDictScroll.getLayoutParams();
            lp.height = Math.min(cap, Math.max(a.dp(18), full));
            fsDictScroll.setLayoutParams(lp);
            fsDictScroll.scrollTo(0, 0);   // 새 단어는 처음부터
        });
    }

    /**
     * 2.0.38 — 카드 바깥을 한 번 톡 쳐서 영상을 다시 재생할 때, 전체화면 오버레이의 사전 박스도 함께 닫는다.
     * 부르는 곳은 `Bridge.ytDictClose`(확장이 켜져 있고 지금이 유튜브일 때만 — 격리 원칙 유지).
     */
    void closeFsDict() {
        a.runOnUiThread(() -> {
            if (fsDictBox != null) fsDictBox.setVisibility(View.GONE);
        });
    }

    private boolean shouldShowFsSub() {
        return a.overlay != null && a.video != null && a.video.customView != null
                && isOn(Pure.EXT_YT_LR) && isFsOn(Pure.EXT_YT_LR)
                && Pure.matchesUrl(Pure.EXT_YT_LR, a.currentUrl);
    }

    private void syncFsSub() {
        refreshFsPill();
        boolean show = shouldShowFsSub();
        push(Pure.fsSubJs(show));   // 2.0.40 — 전체화면에서도 유튜브 기본 자막을 숨길지 페이지에 알린다
        if (!show) {
            hideFsSub();
            return;
        }
        ensureFsSub();
        layoutFsSub();
        applyFsCardAlpha();
        updateFsSubContent();
    }

    private void hideFsSub() {
        if (a.overlay != null) {
            if (fsSubCard != null && fsSubCard.getParent() == a.overlay) a.overlay.removeView(fsSubCard);
        }
        fsSubCard = null;
        fsOrigView = null;
        fsKoView = null;
        fsBtnPause = null;
        fsBtnKo = null;
        fsBtnAlpha = null;
        fsCtrlWrap = null;
        fsCtrlPills.clear();
        fsDictBox = null;
        fsDictScroll = null;
        fsDictTitle = null;
        fsDictBody = null;
        fsDictStar = null;
    }

    private void ensureFsSub() {
        if (fsSubCard != null && fsSubCard.getParent() == a.overlay) return;
        hideFsSub();

        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(a.dp(12), a.dp(8), a.dp(12), a.dp(10));

        // 상단 제어 줄 — 폭에 따라 1~2줄로 나눠 오른쪽 `끄기`까지 다 보이게 (2.0.40)
        //   예전엔 태그('이중 자막')+가로 스크롤이라 폴드에서 `끄기`가 잘려 보였다(스크린샷 45801·45803·45805·45807).
        fsCtrlWrap = new LinearLayout(a);
        fsCtrlWrap.setOrientation(LinearLayout.VERTICAL);
        LinearLayout bar = new LinearLayout(a);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);

        bar.addView(fsPill("이전", v -> cmdYt("prev", null)));
        bar.addView(fsPill("다음", v -> cmdYt("next", null)));   // 2.0.39 — 카드 제어 줄과 같은 순서
        bar.addView(fsPill("다시", v -> cmdYt("rep", null)));
        fsBtnPause = fsPill("한 문장씩", v -> cmdYt("pause", null));
        bar.addView(fsBtnPause);
        fsBtnKo = fsPill("한글", v -> cmdYt("ko", null));
        bar.addView(fsBtnKo);
        // 2.0.38 — 지금 자막 문장을 앱의 구글 TTS로 읽어 준다 (카드 제어 줄의 🔊와 같은 길)
        bar.addView(fsPill("🔊 문장", v -> cmdYt("playLine", null)));
        fsBtnAlpha = fsPill("85%", v -> showFsAlphaList(Pure.EXT_YT_LR));
        bar.addView(fsBtnAlpha);
        bar.addView(fsPill("끄기", v -> setFsOn(Pure.EXT_YT_LR, false)));
        collectFsPills(bar);
        box.addView(fsCtrlWrap, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        fsOrigView = new TextView(a);
        fsOrigView.setTextColor(Color.WHITE);
        fsOrigView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        fsOrigView.setTypeface(Typeface.DEFAULT_BOLD);
        fsOrigView.setMaxLines(3);
        fsOrigView.setEllipsize(TextUtils.TruncateAt.END);
        fsOrigView.setHighlightColor(Color.TRANSPARENT);
        fsOrigView.setMovementMethod(LinkMovementMethod.getInstance());
        LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        olp.topMargin = a.dp(6);
        box.addView(fsOrigView, olp);

        fsKoView = new TextView(a);
        fsKoView.setTextColor(0xFF8AB4F8);
        fsKoView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        fsKoView.setMaxLines(2);
        fsKoView.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams klp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        klp.topMargin = a.dp(2);
        box.addView(fsKoView, klp);

        // 단어 사전 스트립 (원어 단어 터치 시 표시)
        fsDictBox = new LinearLayout(a);
        fsDictBox.setOrientation(LinearLayout.VERTICAL);
        fsDictBox.setPadding(a.dp(10), a.dp(7), a.dp(10), a.dp(7));
        GradientDrawable dbg = new GradientDrawable();
        dbg.setColor(0xE61B2029);
        dbg.setCornerRadius(a.dp(12));
        dbg.setStroke(Math.max(1, a.dp(1)), 0x33FFFFFF);
        fsDictBox.setBackground(dbg);
        fsDictBox.setVisibility(View.GONE);

        LinearLayout dTop = new LinearLayout(a);
        dTop.setOrientation(LinearLayout.HORIZONTAL);
        dTop.setGravity(Gravity.CENTER_VERTICAL);
        fsDictTitle = new TextView(a);
        fsDictTitle.setTextColor(0xFF8AB4F8);
        fsDictTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        fsDictTitle.setTypeface(Typeface.DEFAULT_BOLD);
        dTop.addView(fsDictTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        dTop.addView(fsPill("🔊 단어", v -> cmdYt("play", fsDictWord)));
        fsDictSayEn = fsPill("🔊 풀이", v -> cmdYt("playEn", fsDictEn));
        fsDictSayEn.setVisibility(View.GONE);
        dTop.addView(fsDictSayEn);
        dTop.addView(fsPill("✕", v -> fsDictBox.setVisibility(View.GONE)));
        fsDictBox.addView(dTop, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 2.0.40 — ☆ 즐겨찾기(단어장 담기) · ⭐ 단어장 — 두 번째 줄에 두어 위 줄이 좁아지지 않게
        LinearLayout dActs = new LinearLayout(a);
        dActs.setOrientation(LinearLayout.HORIZONTAL);
        dActs.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        dActs.setPadding(0, a.dp(4), 0, 0);
        fsDictStar = fsPill("☆ 저장", v -> {
            cmdYt("vocabToggle", null);
            refreshFsStar();
        });
        dActs.addView(fsDictStar);
        dActs.addView(fsPill("⭐ 단어장", v -> showVocab(0)));
        fsDictBox.addView(dActs, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        fsDictBody = new TextView(a);
        fsDictBody.setTextColor(0xFFE7EAF0);
        fsDictBody.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        fsDictBody.setMaxLines(24);   // 2.0.39 — 여러 뜻은 잘리지 않고 스크롤로 본다
        fsDictBody.setEllipsize(TextUtils.TruncateAt.END);
        fsDictScroll = new ScrollView(a);
        fsDictScroll.setVerticalScrollBarEnabled(false);
        fsDictScroll.addView(fsDictBody, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = a.dp(4);
        fsDictBox.addView(fsDictScroll, blp);

        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = a.dp(6);
        box.addView(fsDictBox, dlp);

        fsSubCard = box;
        a.overlay.addView(fsSubCard);
    }

    /** 카드 배경 불투명도 적용 (85% · 60% · 35% · 0% 배경 없음) — 0~35%면 영상 위 가독성을 위해 글자 그림자 강화 */
    private void applyFsCardAlpha() {
        if (fsSubCard == null) return;
        int pct = fsAlphaPct(Pure.EXT_YT_LR);
        int bgA = Math.round(255 * (pct / 100f));
        int strokeA = pct == 0 ? 0 : Math.round(0x44 * (pct / 85f));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.argb(bgA, 0x12, 0x15, 0x1B));
        bg.setCornerRadius(a.dp(16));
        if (strokeA > 0) bg.setStroke(Math.max(1, a.dp(1)), Color.argb(strokeA, 0xFF, 0xFF, 0xFF));
        fsSubCard.setBackground(bg);
        if (fsBtnAlpha != null) {
            String label = pct == 0 ? "0%" : (pct + "%");
            if (!label.equals(fsBtnAlpha.getText().toString())) {
                fsBtnAlpha.setText(label);
                flowFsCtrl(fsInnerW);   // 글자 폭이 바뀌면 줄 나눔도 다시 (2.0.40)
            }
        }
        float shRadius = pct <= 35 ? 4.5f : 1.5f;
        int shColor = pct <= 35 ? 0xE6000000 : 0x66000000;
        if (fsOrigView != null) fsOrigView.setShadowLayer(shRadius, 0f, 1.5f, shColor);
        if (fsKoView != null) fsKoView.setShadowLayer(shRadius, 0f, 1.5f, shColor);
    }

    /** 제어 줄에 만든 알약을 순서대로 모아 둔다 (다시 줄을 나누기 위해) */
    private void collectFsPills(LinearLayout bar) {
        fsCtrlPills.clear();
        for (int i = 0; i < bar.getChildCount(); i++) {
            View c = bar.getChildAt(i);
            if (c instanceof TextView) fsCtrlPills.add((TextView) c);
        }
        bar.removeAllViews();
    }

    private LinearLayout fsCtrlRow() {
        LinearLayout r = new LinearLayout(a);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        return r;
    }

    /**
     * 제어 줄 알약을 폭에 맞춰 1~2줄로 나눈다 (2.0.40).
     * 전에는 `HorizontalScrollView` 안이라 좁은 화면에서 오른쪽 `끄기`가 잘려 보였다 —
     * 한 줄에 다 들어가면 한 줄, 아니면 두 줄로 내려 **모든 버튼이 다 보이게** 한다.
     */
    private void flowFsCtrl(int maxW) {
        if (fsCtrlWrap == null || fsCtrlPills.isEmpty()) return;
        if (maxW > 0) fsInnerW = maxW;
        int limit = Math.max(a.dp(160), maxW > 0 ? maxW : fsInnerW);
        fsCtrlWrap.removeAllViews();
        LinearLayout row = fsCtrlRow();
        int used = 0;
        for (TextView b : fsCtrlPills) {
            // 2.0.46 — 두 번째 줄 나눔부터는 알약이 아직 **예전 줄(row)**에 붙어 있다. fsCtrlWrap.removeAllViews()는
            // 줄만 떼고 알약은 그 줄에 남기므로, 그대로 새 줄에 붙이면 IllegalStateException("already has a parent")으로
            // 앱이 꺼졌다 (전체화면 `자막 ON` 알약 → showControls → onVideoUiChanged → syncFsSub → 다시 줄 나눔).
            ViewParent old = b.getParent();
            if (old instanceof ViewGroup) ((ViewGroup) old).removeView(b);
            b.measure(View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            int w = b.getMeasuredWidth() + a.dp(5);
            if (used > 0 && used + w > limit) {
                fsCtrlWrap.addView(row, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                row = fsCtrlRow();
                used = 0;
            }
            row.addView(b);
            used += w;
        }
        fsCtrlWrap.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    /** 폴드 전면(344dp) · 펼침 세로 · 펼침 가로 모두에 맞춰 폭·여백·글자 크기를 실시간 조정 */
    private void layoutFsSub() {
        if (fsSubCard == null) return;
        int sw = a.getResources().getDisplayMetrics().widthPixels;
        int sh = a.getResources().getDisplayMetrics().heightPixels;
        int left = Math.max(0, a.sysInsets[0]);
        int right = Math.max(0, a.sysInsets[2]);
        int bottom = a.theme != null ? Math.max(0, a.theme.navBarInset) : 0;
        boolean shortLandscape = sh < a.dp(500);

        // 2.0.40 — 좌우 여백을 **같은 값**으로 주어 카드가 화면 하단 가운데에 정확히 앉는다
        //   (FrameLayout은 좌우 마진이 다르면 그 차이만큼 카드를 옆으로 밀어 버린다 — 스크린샷의 치우침)
        int side = Math.max(left, right) + a.dp(10);
        int availW = Math.max(a.dp(240), sw - side * 2);
        int cardW = Math.min(availW, a.dp(520));
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(
                cardW, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        clp.leftMargin = side;
        clp.rightMargin = side;
        clp.bottomMargin = bottom + a.dp(shortLandscape ? 8 : 14);
        fsSubCard.setLayoutParams(clp);

        flowFsCtrl(cardW - a.dp(24));   // 카드 안쪽 폭(좌우 12dp 패딩) — 넘치면 두 줄로

        if (fsOrigView != null) fsOrigView.setTextSize(TypedValue.COMPLEX_UNIT_SP, shortLandscape ? 14f : 15f);
        if (fsKoView != null) fsKoView.setTextSize(TypedValue.COMPLEX_UNIT_SP, shortLandscape ? 12.5f : 13.5f);
    }

    /** 저장한 단어인지 — 단어장(별도 저장소)의 키 목록을 그대로 본다 */
    private boolean savedWord(String word) {
        String w = YtVocabStore.Pure.clean(word);
        return !w.isEmpty() && vocab().has(w);
    }

    private void updateFsSubContent() {
        if (fsOrigView == null || fsKoView == null) return;
        String origText = fsOrig.isEmpty() ? "자막을 불러오는 중…" : fsOrig;
        SpannableStringBuilder sb = new SpannableStringBuilder(origText);
        Matcher m = WORD_PAT.matcher(origText);
        while (m.find()) {
            final String word = m.group();
            if (savedWord(word)) {   // 2.0.40 — 단어장에 담은 단어는 금빛으로 색칠
                int bg = a.isNight() ? 0xFF7A5B00 : 0xFFFFE082;
                int fg = a.isNight() ? 0xFFFFEDB0 : 0xFF3A2B00;
                sb.setSpan(new BackgroundColorSpan(bg), m.start(), m.end(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                sb.setSpan(new ForegroundColorSpan(fg), m.start(), m.end(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            sb.setSpan(new ClickableSpan() {
                @Override
                public void onClick(View widget) {
                    cmdYt("lookup", word);
                }

                @Override
                public void updateDrawState(TextPaint ds) {
                    ds.setUnderlineText(false);
                }
            }, m.start(), m.end(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        fsOrigView.setText(sb);
        fsKoView.setText(fsKo);
        fsKoView.setVisibility(fsShowKo && !fsKo.isEmpty() ? View.VISIBLE : View.GONE);
        styleFsPill(fsBtnPause, fsAutoPause);
        styleFsPill(fsBtnKo, fsShowKo);
    }

    private TextView fsPill(String label, View.OnClickListener l) {
        TextView b = new TextView(a);
        b.setText(label);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setGravity(Gravity.CENTER);
        b.setPadding(a.dp(9), a.dp(4), a.dp(9), a.dp(4));
        styleFsPill(b, false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = a.dp(5);
        b.setLayoutParams(lp);
        b.setOnClickListener(l);
        return b;
    }

    private void styleFsPill(TextView b, boolean on) {
        if (b == null) return;
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(a.dp(12));
        if (on) {
            g.setColor(0xFF223A5E);
            g.setStroke(Math.max(1, a.dp(1)), 0xFF8AB4F8);
            b.setTextColor(0xFF8AB4F8);
        } else {
            g.setColor(0x33FFFFFF);
            b.setTextColor(0xFFE7EAF0);
        }
        b.setBackground(g);
    }

    private void cmdYt(String cmd, String arg) {
        if (a.web == null) return;
        String js = "if(window.__mybExtCmd_yt_lr)window.__mybExtCmd_yt_lr("
                + JSONObject.quote(cmd) + "," + (arg == null ? "''" : JSONObject.quote(arg)) + ");";
        a.web.evaluateJavascript(js, null);
    }

    /**
     * 단어 발음을 들려준다 — 사전 mp3(`dictionaryapi.dev`)가 없거나 재생이 막혔을 때의 백업 (2.0.29).
     * 부르는 곳은 `Bridge.speak`이고, 그쪽이 **확장이 켜져 있고 지금이 유튜브일 때만** 통과시킨다(격리 원칙 유지).
     *
     * <p>2.0.37 — 전에는 웹뷰 안 `new Audio('https://translate.google.com/translate_tts…')`로 불렀는데,
     * 웹뷰가 붙이는 `Referer: https://m.youtube.com/`를 구글 TTS가 **HTTP 404**로 거절해(Referer 없이 부르면 200)
     * 유튜브 화면에서는 이 백업이 늘 실패했다. 그래서 **앱이 Referer 없이 직접 받아** 캐시 폴더 mp3로 쓰고
     * `MediaPlayer`로 재생하며, 네트워크·HTTP·재생이 실패하면 예전처럼 기기 `TextToSpeech`(0.9배속)로 넘어간다.
     */
    void speak(String word) {
        if (word == null) return;
        final String w = word.trim();
        if (w.isEmpty() || w.length() > 300) return;
        a.runOnUiThread(() -> {
            final int seq = ++speakSeq;   // 새 발음 — 늦게 끝난 이전 다운로드·재생은 무시하고 멈춘다
            gttsText = w;
            cancelGtts();
            new Thread(() -> fetchGtts(w, seq), "yt-lr-gtts").start();
        });
    }

    /** 구글 번역 TTS mp3 받기 — **Referer 를 넣지 않는다**(넣으면 404). 받은 파일은 앱 캐시 폴더에 쓴다 */
    private void fetchGtts(String w, int seq) {
        File out = null;
        HttpURLConnection conn = null;
        try {
            URL url = new URL(GTTS_URL + URLEncoder.encode(w, "UTF-8"));
            conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(3000);
            conn.setReadTimeout(4000);
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) MyBrowser-Anti");
            conn.setRequestProperty("Accept", "audio/mpeg,*/*");
            int code = conn.getResponseCode();
            if (code != 200) throw new IOException("HTTP " + code);
            gttsConn = conn;
            out = new File(a.getCacheDir(), "ytlr_tts_" + seq + ".mp3");
            InputStream in = conn.getInputStream();
            FileOutputStream fos = new FileOutputStream(out);
            byte[] buf = new byte[8192];
            int n;
            int total = 0;
            while ((n = in.read(buf)) > 0) {
                fos.write(buf, 0, n);
                total += n;
            }
            fos.close();
            in.close();
            if (total < 512) throw new IOException("too short");   // 404 본문 같은 짧은 응답은 mp3가 아니다
            final File f = out;
            a.runOnUiThread(() -> {
                if (seq != speakSeq) { deleteQuiet(f); return; }   // 그 사이 새 발음이 왔다
                startGtts(f, seq);
            });
        } catch (Exception e) {
            if (out != null) deleteQuiet(out);
            a.runOnUiThread(() -> fallbackToDeviceTts(seq));
        } finally {
            if (gttsConn == conn) gttsConn = null;
            if (conn != null) conn.disconnect();
        }
    }

    /** 받아 둔 mp3 재생 — 준비·재생이 실패하면 즉시 기기 TTS로 넘어간다 */
    private void startGtts(File f, int seq) {
        try {
            MediaPlayer mp = new MediaPlayer();
            gttsPlayer = mp;
            gttsFile = f;
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build());
            mp.setDataSource(f.getAbsolutePath());
            mp.setOnPreparedListener(p -> {
                if (seq != speakSeq) return;
                try {
                    p.start();
                } catch (RuntimeException e) {
                    fallbackToDeviceTts(seq);
                }
            });
            mp.setOnCompletionListener(p -> {
                if (p == gttsPlayer) cancelGtts();   // 다 들었으면 임시 파일까지 정리
            });
            mp.setOnErrorListener((p, what, extra) -> {
                fallbackToDeviceTts(seq);
                return true;
            });
            mp.prepareAsync();
        } catch (Exception e) {
            fallbackToDeviceTts(seq);
        }
    }

    /** mp3 경로가 실패했을 때의 예전 폴백 — 기기 TTS 0.9배속 */
    private void fallbackToDeviceTts(int seq) {
        if (seq != speakSeq) return;   // 이미 새 발음이 왔다
        String w = gttsText;
        cancelGtts();
        if (w != null) speakDevice(w);
    }

    /** 진행 중인 다운로드·재생과 임시 파일을 정리한다 (새 발음·완료·앱 종료) */
    private void cancelGtts() {
        if (gttsConn != null) {
            try { gttsConn.disconnect(); } catch (RuntimeException ignored) {}
            gttsConn = null;
        }
        MediaPlayer mp = gttsPlayer;
        gttsPlayer = null;
        if (mp != null) {
            try { if (mp.isPlaying()) mp.stop(); } catch (RuntimeException ignored) {}
            try { mp.release(); } catch (RuntimeException ignored) {}
        }
        if (gttsFile != null) {
            deleteQuiet(gttsFile);
            gttsFile = null;
        }
    }

    private static void deleteQuiet(File f) {
        try { if (f != null && f.exists()) f.delete(); } catch (RuntimeException ignored) {}
    }

    /** 기기 TTS — 한 번 만들고 다시 쓴다 (매번 만들면 첫 소리가 1초 넘게 늦다, 2.0.29) */
    private void speakDevice(String w) {
        if (tts == null) {
            pendingSpeak = w;
            ttsReady = false;
            tts = new TextToSpeech(a, status -> {
                if (status == TextToSpeech.SUCCESS && tts != null) {
                    ttsReady = true;
                    tts.setLanguage(Locale.US);
                    tts.setSpeechRate(0.9f);   // 휴대폰 시스템 TTS 속도가 빠를 때(2~3배속)도 영단어는 또박또박 0.9배속으로
                    if (pendingSpeak != null) {
                        String say = pendingSpeak;
                        pendingSpeak = null;
                        tts.speak(say, TextToSpeech.QUEUE_FLUSH, null, "yt_lr");
                    }
                }
            });
        } else if (!ttsReady) {
            pendingSpeak = w;
        } else {
            if (tts.isSpeaking()) tts.stop();
            tts.setSpeechRate(0.9f);
            tts.speak(w, TextToSpeech.QUEUE_FLUSH, null, "yt_lr");
        }
    }

    @Override
    public void onDestroy() {
        hide();
        hideVocab();
        hideFsSub();
        cancelGtts();
        if (tts != null) {
            tts.stop();
            tts.shutdown();
            tts = null;
            ttsReady = false;
            pendingSpeak = null;
        }
    }
}
