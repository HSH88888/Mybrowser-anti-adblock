package com.hsh.mybrowser;

import android.app.Dialog;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.WebStorage;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 더보기(⋮) 메뉴의 **목록 내용과 창들** — 1.0.97에서 BrowserMenu.java(963줄)에서 갈라져 나왔다.
 *
 * <ul>
 *   <li>카드 안에서 전환하는 목록: 도구 · 영상 · 페이지 설정 · 앱 설정 ({@link #pageBody(int)} —
 *       1.0.101부터 아래 시트가 아니라 **같은 팝업 카드 안에서** 바뀐다. 틀은 {@link BrowserMenu})</li>
 *   <li>고르기 카드: 재생 속도 · 유튜브 화질 · 검색엔진 · 테마 · 글자 크기
 *       (1.0.101: 아래 시트 → `SheetUi.cardDialog` 둥근 카드 · 테마만 1.0.110부터 `웹페이지 다크 모드 연동` 스위치가 붙은 전용 카드)</li>
 *   <li>안내 카드: 방패(광고 차단) · 방문기록 지우기 (1.0.101: 시스템 AlertDialog → 둥근 카드)</li>
 *   <li>메뉴 항목을 실제로 처리하는 {@link #handle(int)} — 번호(M_*·ID_*)는 {@link BrowserMenu} 한 곳에 있고,
 *       여기서는 `BrowserMenu.M_THEME`처럼 이름을 붙여 쓴다.</li>
 * </ul>
 *
 * 역할 분담: 카드 틀(머리·드릴다운·높이·위치) = {@link BrowserMenu}, 목록 내용·창·동작 = 이 클래스.
 * 이 클래스는 Feature가 아니다 — 뒤로 가기·페이지 이동·테마 변경·폴드 화면 변경 때 창을 닫는 일은
 * {@link BrowserMenu}의 알림이 {@link #close()}·{@link #relayout()}으로 함께 맡는다.
 *
 * 설계·함정: docs/features/menu.md
 */
final class MenuDialogs {
    final MainActivity a;
    final BrowserMenu menu;

    MenuDialogs(BrowserMenu menu) {
        this.menu = menu;
        this.a = menu.a;
    }

    private int[] siteChoices = BrowserMenu.TEXT_ZOOMS, allChoices = BrowserMenu.TEXT_ZOOMS; // 고르기 카드를 열 때 만든 목록 (누른 번호 → 값)
    private String menuUrl; // 고르기 카드를 연 페이지 주소
    private final List<Dialog> open = new ArrayList<>(); // 떠 있는 고르기·안내 카드 (뒤로 가기·닫기에서 한꺼번에 닫음)
    private final Map<Dialog, Runnable> recap = new HashMap<>(); // 폴드 펴기·접기에서 폭·높이를 다시 잡을 것

    // ------------------------------------------------------------------ 열림·닫힘 (BrowserMenu가 부름)

    /** 떠 있는 고르기·안내 카드가 있는지 */
    boolean isOpen() {
        return !open.isEmpty();
    }

    /** 떠 있는 카드를 모두 닫기 */
    void close() {
        for (Dialog d : new ArrayList<>(open)) {
            if (d.isShowing()) d.dismiss();
        }
        open.clear();
        recap.clear();
    }

    /** 폴드 펴기·접기에서 카드 폭·높이를 다시 잡기 */
    void relayout() {
        for (Runnable r : new ArrayList<>(recap.values())) r.run();
    }

    /** 띄운 카드를 기억해 두기 (닫기·폴드 화면 변경에서 함께 처리) */
    private void track(Dialog d) {
        track(d, null, null);
    }

    private void track(Dialog d, LinearLayout card, ScrollView sc) {
        open.add(d);
        recap.put(d, () -> {
            SheetUi.relayout(d, a);
            if (card != null && sc != null) SheetUi.capCard(a, card, sc);
        });
        d.setOnDismissListener(x -> {
            open.remove(d);
            recap.remove(d);
        });
    }

    // ------------------------------------------------------------------ 방패 대화상자

    /** 방패(광고 차단) 안내 카드 — 시스템 AlertDialog 대신 둥근 카드 (1.0.101) */
    void showShieldDialog() {
        String msg = a.adblockOn
                ? "이 페이지에서 광고·추적 " + a.adblock.blockedOnPage.get() + "개를 막았어요.\n"
                + "지금까지 모두 " + a.adblock.blockedTotal.get() + "개를 막았어요."
                : "광고 차단이 꺼져 있어요.";
        LinearLayout card = SheetUi.card(a, 24);
        card.addView(SheetUi.heading(a, "광고 차단", 17));
        TextView m = SheetUi.askText(a, msg);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mlp.topMargin = a.dp(10);
        card.addView(m, mlp);
        final Dialog[] holder = new Dialog[1];
        LinearLayout row = SheetUi.buttons(a, "닫기", v -> {
            if (holder[0] != null) holder[0].dismiss();
        }, a.adblockOn ? "광고 차단 끄기" : "광고 차단 켜기", a.accent(), a.onAccent(), v -> {
            if (holder[0] != null) holder[0].dismiss();
            menu.toggleAdblock();
        });
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = a.dp(18);
        card.addView(row, rlp);
        Dialog d = SheetUi.cardDialog(a, card);
        holder[0] = d;
        track(d);
        d.show();
    }

    // ------------------------------------------------------------------ 카드 안 목록 페이지 (1.0.101)

    /**
     * 항목을 눌렀을 때.
     * 목록 페이지(도구·영상·페이지 설정·앱 설정)면 **팝업을 닫지 않고** 같은 카드 안에서 전환하고,
     * 고르기 카드·동작 항목이면 팝업을 닫은 뒤 처리한다.
     */
    void pick(int id) {
        int p = BrowserMenu.pageOf(id);
        if (p != BrowserMenu.PAGE_MAIN) {
            menu.showPage(p);
            return;
        }
        menu.hide();
        handle(id);
    }

    /** 카드 안에서 보여줄 목록 — 페이지마다 이 함수가 내용을 만든다 (틀은 BrowserMenu) */
    LinearLayout pageBody(int page) {
        switch (page) {
            case BrowserMenu.PAGE_TOOLS:
                return toolsBody();
            case BrowserMenu.PAGE_VIDEO:
                return videoBody();
            case BrowserMenu.PAGE_PAGE:
                return pageSettingsBody();
            case BrowserMenu.PAGE_APP:
                return appBody();
            default:
                return SheetUi.body(a);
        }
    }

    /**
     * 도구 — 1.0.101에서 첫 화면의 노란 항목들(읽어주기·번역·AI 질문·자동 스크롤·데스크톱 사이트·글자 크기)과
     * 예전 '도구 설정'(번역 언어·AI 질문 설정·자동 스크롤 속도·읽기 설정)을 한 목록으로 모았다.
     */
    private LinearLayout toolsBody() {
        LinearLayout body = SheetUi.body(a);
        body.addView(SheetUi.section(a, "도구"));
        body.addView(toolRow(ToolsSheet.READ));
        body.addView(toolToggleRow(ToolsSheet.TRANSLATE));
        body.addView(toolToggleRow(ToolsSheet.ASK));
        body.addView(toolToggleRow(ToolsSheet.SCROLL));
        body.addView(menu.toggleRow(BrowserMenu.M_DESKTOP, R.drawable.ic_settings, "데스크톱 사이트",
                () -> Prefs.desktop(a.prefs), () -> Prefs.desktop(a.prefs) ? "PC 버전으로 보기 · 켜짐" : "휴대폰 버전으로 보기 · 꺼짐"));
        body.addView(SheetUi.row(a, R.drawable.ic_translate, "글자 크기", menu.textZoomSummary(), true,
                v -> pick(BrowserMenu.M_TEXT)));
        body.addView(SheetUi.section(a, "도구 설정"));
        body.addView(SheetUi.row(a, R.drawable.ic_translate, "번역 언어", "색을 칠할 언어 · 색 고르기", true,
                v -> pick(BrowserMenu.M_TR_LANG)));
        body.addView(SheetUi.row(a, R.drawable.ic_ai, "AI 질문 설정", "붙일 말 · 밑줄 색", true,
                v -> pick(BrowserMenu.M_ASK_TAIL)));
        body.addView(SheetUi.row(a, R.drawable.ic_auto_scroll, "자동 스크롤 속도",
                AutoScroll.NAMES[a.autoScroll.speedIndex()], true, v -> pick(BrowserMenu.M_SCROLL_SPEED)));
        body.addView(SheetUi.row(a, R.drawable.ic_speaker, "읽기 설정", "속도 · 목소리", true,
                v -> pick(BrowserMenu.M_READ_SET)));
        body.setPadding(0, 0, 0, a.dp(6));
        return body;
    }

    /** 읽어주기 — 누르면 읽기 메뉴(그만 읽기·다시 읽기·설정)가 열리므로 팝업을 닫는다 */
    private View toolRow(int tool) {
        boolean on = a.tools.isOn(tool);
        return SheetUi.row(a, ToolsSheet.ICONS[tool], ToolsSheet.NAMES[tool],
                on ? "읽는 중" : "지금 페이지 읽기", false, v -> {
                    menu.hide();
                    a.tools.run(tool);
                });
    }

    /** 번역·AI 질문·자동 스크롤 — 카드 안에서 바로 켜고 끈다 (팝업을 닫지 않음) */
    private LinearLayout toolToggleRow(int tool) {
        Switch sw = SheetUi.toggle(a, a.tools.isOn(tool));
        LinearLayout[] holder = new LinearLayout[1];
        LinearLayout r = SheetUi.row(a, ToolsSheet.ICONS[tool], ToolsSheet.NAMES[tool],
                a.tools.isOn(tool) ? "켜짐" : "꺼짐", false, v -> {
                    a.tools.run(tool);
                    boolean on = a.tools.isOn(tool);
                    sw.setChecked(on);
                    TextView sum = SheetUi.summaryOf(holder[0]);
                    if (sum != null) sum.setText(on ? "켜짐" : "꺼짐");
                });
        holder[0] = r;
        r.addView(sw, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return r;
    }

    /** 영상 — 예전 2단 시트와 같은 항목, 이제 카드 안 목록 */
    private LinearLayout videoBody() {
        LinearLayout body = SheetUi.body(a);
        body.addView(SheetUi.section(a, "화면·소리"));
        body.addView(SheetUi.row(a, R.drawable.ic_palette, strip(a.videoFx.menuTitle()), null, true,
                v -> pick(BrowserMenu.M_FX)));
        // 2.0.61: 화질 필터 (80년대 비디오·필름… 고른 것을 끌 때까지 유지)
        body.addView(SheetUi.row(a, R.drawable.ic_filter, "화질 필터", a.videoFilter.name(), true,
                v -> pick(BrowserMenu.M_VIDEO_FILTER)));
        // 2.0.75: 음장 효과 + 이퀄라이저
        body.addView(SheetUi.row(a, R.drawable.ic_equalizer, "음장 효과",
                a.soundFx.isOn() ? a.soundFx.shortValue() : "원음", true, v -> pick(BrowserMenu.M_SOUND_FX)));
        body.addView(SheetUi.row(a, R.drawable.ic_speaker, strip(a.avSync.menuTitle()), null, true,
                v -> pick(BrowserMenu.M_AVSYNC)));
        body.addView(SheetUi.row(a, R.drawable.ic_play, "재생 속도", PlaybackSpeed.Pure.name(a.speed.current()), true,
                v -> {
                    menu.hide();
                    showSpeedChoices();
                }));
        body.addView(SheetUi.section(a, "재생"));
        body.addView(menu.toggleRow(BrowserMenu.M_BGPLAY, R.drawable.ic_play, "백그라운드 재생",
                () -> a.bgPlayOn, () -> a.bgPlayOn ? "켜짐 · 앱을 나가도 계속" : "꺼짐"));
        body.addView(menu.toggleRow(BrowserMenu.M_SHORTS, R.drawable.ic_play, "쇼츠 끝나면 다음 영상으로",
                () -> a.yt.shortsNextOn, () -> a.yt.shortsNextOn ? "켜짐" : "꺼짐"));
        body.addView(menu.toggleRow(BrowserMenu.M_YT_RESUME, R.drawable.ic_history, "유튜브 이어보기",
                () -> a.ytResume.isOn(), () -> a.ytResume.isOn() ? "보던 곳부터 · 켜짐" : "꺼짐"));
        body.addView(menu.toggleRow(BrowserMenu.M_YT_FIRST_RELOAD, R.drawable.ic_reload, "첫 영상 한 번 새로고침",
                () -> Prefs.ytFirstReload(a.prefs), () -> Prefs.ytFirstReload(a.prefs) ? "켜짐 · 앱 켜고 첫 유튜브 영상" : "꺼짐"));
        body.addView(menu.toggleRow(BrowserMenu.M_YT_AD_NOTICE, R.drawable.ic_settings, "광고 감지 알림",
                () -> Prefs.ytAdNotice(a.prefs), () -> Prefs.ytAdNotice(a.prefs) ? "켜짐 · 확인용" : "꺼짐"));
        // 2.0.80: 광고 새로고침 횟수 제한 — 기본 꺼짐(무제한), 무한 새로고침이 걱정될 때만 켜면 영상당 5번
        body.addView(menu.toggleRow(BrowserMenu.M_YT_AD_LIMIT, R.drawable.ic_reload, "광고 새로고침 횟수 제한",
                () -> Prefs.ytAdLimit(a.prefs),
                () -> Prefs.ytAdLimit(a.prefs) ? "켜짐 · 영상당 5회" : "꺼짐 · 무제한 (광고가 뜰 때마다)"));
        // 2.0.74: 영상 재생 중 CPU·RAM 작게 (기본 꺼짐)
        body.addView(menu.toggleRow(BrowserMenu.M_LOAD_METER, R.drawable.ic_meter, "부하 표시 (CPU·RAM)",
                a.loadMeter::isOn, () -> a.loadMeter.isOn() ? "켜짐 · 영상 재생 중에만" : "꺼짐"));
        body.addView(SheetUi.row(a, R.drawable.ic_settings, "유튜브 화질", ytqName(), true, v -> {
            menu.hide();
            showYtqChoices();
        }));
        body.setPadding(0, 0, 0, a.dp(6));
        return body;
    }

    /** 페이지 설정 — 이 페이지(바로가기·링크) + 보기. 광고 차단 토글은 첫 화면에 있어 여기 두지 않는다 */
    private LinearLayout pageSettingsBody() {
        LinearLayout body = SheetUi.body(a);
        boolean home = MainActivity.isHome(a.currentUrl);
        if (!home) {
            body.addView(SheetUi.section(a, "이 페이지"));
            body.addView(menu.bookmarkRow());
            body.addView(SheetUi.row(a, R.drawable.ic_share, "링크 공유", null, false,
                    v -> pick(BrowserMenu.M_SHARE)));
            body.addView(SheetUi.row(a, R.drawable.ic_copy, "링크 복사", null, false,
                    v -> pick(BrowserMenu.M_COPY)));
        }
        body.addView(SheetUi.section(a, "보기"));
        body.addView(menu.toggleRow(BrowserMenu.M_ZOOM, R.drawable.ic_fullscreen, "손가락으로 확대 항상 허용",
                () -> Prefs.forceZoom(a.prefs), () -> Prefs.forceZoom(a.prefs) ? "켜짐" : "꺼짐"));
        body.addView(menu.toggleRow(BrowserMenu.M_DESKTOP, R.drawable.ic_settings, "PC 버전으로 보기",
                () -> Prefs.desktop(a.prefs), () -> Prefs.desktop(a.prefs) ? "PC 버전 · 켜짐" : "휴대폰 버전 · 꺼짐"));
        // 2.0.66: 인스타그램 설정은 인스타그램을 볼 때만, 한 구역에 모아서 (사용자 요청)
        if (LinkRouter.isInstagram(a.currentUrl)) {
            body.addView(SheetUi.section(a, "인스타그램"));
            body.addView(menu.toggleRow(BrowserMenu.M_IG_FULL, R.drawable.ic_fullscreen, "영상 전체 보이기",
                    () -> a.igLayout.fullOn(), () -> a.igLayout.fullOn() ? "켜짐 · 위아래 안 자름" : "꺼짐 · 칸에 꽉 채우기"));
            body.addView(menu.toggleRow(BrowserMenu.M_IG_FIT, R.drawable.ic_settings, "펼쳐도 휴대폰 모양",
                    () -> a.igLayout.setting(), () -> a.igLayout.setting() ? "켜짐" : "꺼짐"));
            // 2.0.56: 인스타 돋보기 격자를 1:1 칸으로 (사진은 통째로 줄여 넣음)
            body.addView(menu.toggleRow(BrowserMenu.M_IG_EXPLORE, R.drawable.ic_search, "돋보기 1:1 칸",
                    () -> a.igLayout.exploreOn(), () -> a.igLayout.exploreOn() ? "켜짐 · 사진은 안 자르고 줄여서" : "꺼짐 · 인스타 원래 모양"));
        }
        body.setPadding(0, 0, 0, a.dp(6));
        return body;
    }

    /** 앱 설정 — 검색엔진 · 테마 · 방문기록 지우기 (테마·지우기는 첫 화면에서 여기로만 들어온다) */
    private LinearLayout appBody() {
        LinearLayout body = SheetUi.body(a);
        body.addView(SheetUi.section(a, "앱"));
        body.addView(SheetUi.row(a, R.drawable.ic_settings, "검색엔진", a.engineName(), true, v -> {
            menu.hide();
            showEngineChoices();
        }));
        body.addView(SheetUi.row(a, R.drawable.ic_settings, "테마", a.uiThemeName(), true, v -> {
            menu.hide();
            showThemeChoices();
        }));
        // 2.0.22: 일반 화면에서 아래로 스크롤하면 상·하단 바 숨기기 — 2.0.26부터 **기본 꺼짐(고정)**: 사용자가 원할 때만 켠다
        //   (앱을 통째로 두는 화면 설정이라 앱 설정에 둔다. 판단·동작은 FullscreenBar 안)
        body.addView(menu.toggleRow(BrowserMenu.M_BAR_HIDE, R.drawable.ic_fullscreen, "스크롤하면 위·아래 바 숨기기",
                () -> Prefs.barHideOnScroll(a.prefs),
                () -> Prefs.barHideOnScroll(a.prefs) ? "켜짐 · 아래로 스크롤하면 숨김" : "꺼짐 · 늘 보임"));
        // 2.0.26: ⛶ 전체 페이지에서도 위·아래 바 숨김 — 기본 켜짐. 끄면 ⛶에서도 막대가 자리를 차지한 채 고정된다
        body.addView(menu.toggleRow(BrowserMenu.M_IMM_BAR_HIDE, R.drawable.ic_fullscreen, "전체화면에서 위·아래 바 숨기기",
                () -> Prefs.immersiveBarHide(a.prefs),
                () -> Prefs.immersiveBarHide(a.prefs) ? "켜짐 · ⛶에서 스크롤하면 숨김" : "꺼짐 · ⛶에서도 늘 보임"));
        // 1.0.106: 🌙 상단 버튼과 같은 값을 쓰는 토글 (켜면 지금 페이지에 바로)
        // 1.0.110: 테마 연동이 켜져 있으면 요약에 그 사실을 같이 보여 준다 (수동 전환은 그대로)
        body.addView(menu.toggleRow(BrowserMenu.M_WEB_DARK, R.drawable.ic_dark_mode, "웹페이지 다크 모드",
                a.webDark::isOn, () -> (a.webDark.isOn() ? "켜짐" : "꺼짐")
                        + (Prefs.themeLinkWebDark(a.prefs) ? " · 테마 연동" : "")));
        body.addView(SheetUi.row(a, R.drawable.ic_history, "방문기록·쿠키 지우기", null, false,
                v -> pick(BrowserMenu.M_CLEAR)));
        // 2.0.55: 더보기 모양 — 켜면 첫 화면이 바둑판(MenuGrid), 끄면 이 목록 모양
        body.addView(menu.toggleRow(BrowserMenu.M_MENU_GRID, R.drawable.ic_menu, "더보기 바둑판 모양",
                menu::gridOn, () -> menu.gridOn() ? "켜짐 · 전체가 한눈에" : "꺼짐 · 목록 모양"));
        // 1.0.127: 맨 아래 자가 점검 — 홈 바로가기·핵심 스크립트·테마·전체화면·JS 가드·화면 맞춤을 폰에서 바로 확인
        body.addView(SheetUi.section(a, "점검"));
        body.addView(SheetUi.row(a, R.drawable.ic_check, "자가 점검",
                "여덟 가지 · 탭·확장·현재 페이지 진단", false,
                v -> pick(BrowserMenu.M_SELF_CHECK)));
        body.setPadding(0, 0, 0, a.dp(6));
        return body;
    }

    String ytqName() {
        int q = Prefs.ytQuality(a.prefs);
        for (int i = 0; i < YouTubeTools.YTQ_RANKS.length; i++) {
            if (YouTubeTools.YTQ_RANKS[i] == q) return YouTubeTools.YTQ_NAMES[i];
        }
        return YouTubeTools.YTQ_NAMES[0];
    }

    // ------------------------------------------------------------------ 고르기 카드 (둥근 카드 — 1.0.101)

    /**
     * 눈금 목록 고르기 — 아래 시트 대신 화면 가운데 둥근 카드.
     * 목록이 길면 카드 안에서 스크롤하고, 고르면 카드가 닫힌다.
     */
    private void showChoices(String title, String[] names, int checked, java.util.function.IntConsumer pick) {
        LinearLayout card = SheetUi.card(a, 24);
        card.addView(SheetUi.heading(a, title, 17));
        LinearLayout list = SheetUi.body(a);
        ScrollView sc = SheetUi.scroll(a, list);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = a.dp(12);
        card.addView(sc, slp);
        final Dialog[] holder = new Dialog[1];
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            list.addView(SheetUi.cardChoice(a, names[i], i == checked, v -> {
                if (holder[0] != null) holder[0].dismiss();
                pick.accept(idx);
            }));
        }
        Dialog d = SheetUi.cardDialog(a, card);
        holder[0] = d;
        d.setOnShowListener(x -> SheetUi.capCard(a, card, sc));
        track(d, card, sc);
        d.show();
    }

    void showSpeedChoices() {
        int cur = a.speed.current();
        showChoices("재생 속도", speedNames(), PlaybackSpeed.Pure.indexOf(cur),
                i -> handle(BrowserMenu.ID_SPEED + i));
    }

    private static String[] speedNames() {
        String[] out = new String[PlaybackSpeed.Pure.PCTS.length];
        for (int i = 0; i < out.length; i++) out[i] = PlaybackSpeed.Pure.name(PlaybackSpeed.Pure.PCTS[i]);
        return out;
    }

    void showYtqChoices() {
        int q = Prefs.ytQuality(a.prefs);
        int idx = 0;
        for (int i = 0; i < YouTubeTools.YTQ_RANKS.length; i++) if (YouTubeTools.YTQ_RANKS[i] == q) idx = i;
        showChoices("유튜브 화질", YouTubeTools.YTQ_NAMES, idx, i -> handle(400 + i));
    }

    void showEngineChoices() {
        int idx = 0;
        for (int i = 0; i < MainActivity.ENGINE_KEYS.length; i++) {
            if (MainActivity.ENGINE_KEYS[i].equals(a.engineKey())) idx = i;
        }
        showChoices("검색엔진", MainActivity.ENGINE_NAMES, idx, i -> handle(100 + i));
    }

    /**
     * 테마 고르기 — UiTheme 목록 (1.0.83: 색 6가지 제거 → 화이트·다크, 2.0.72: + 누아르).
     * 1.0.110: 그 아래 구분선 + **웹페이지 다크 모드 연동** 스위치 — 켜면 지금 테마에 맞춰 웹 다크 모드를
     * 바로 맞추고(`a.webDark.followTheme`), 그 뒤로 화이트·다크를 고를 때도 함께 바꾼다(handle).
     * 1.0.114: 반대 방향도 — 상단 🌙·앱 설정의 웹 다크 줄로 켜고 끌 때도 연동 중이면 앱 테마가 따라간다.
     */
    void showThemeChoices() {
        LinearLayout card = SheetUi.card(a, 24);
        card.addView(SheetUi.heading(a, "테마", 17));
        final Dialog[] holder = new Dialog[1];
        // 2.0.72: 테마 목록(UiTheme) 그대로 — 누아르를 골라도 화이트로 바뀌던 "다크가 아니면 화이트" 분기를 없앴다
        for (int i = 0; i < UiTheme.count(); i++) {
            final int idx = i;
            LinearLayout choice = SheetUi.cardChoice(a, UiTheme.name(i), i == a.uiTheme(), v -> {
                if (holder[0] != null) holder[0].dismiss();
                handle(BrowserMenu.ID_THEME + idx);
            });
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.topMargin = a.dp(2);
            card.addView(choice, clp);
        }
        // 구분선 + 연동 스위치 (1.0.110) — 카드 아래 고정, 목록이 아니라 카드에 다 한다
        View line = SheetUi.line(a);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1);
        llp.topMargin = a.dp(10);
        card.addView(line, llp);
        Switch sw = SheetUi.toggle(a, Prefs.themeLinkWebDark(a.prefs));
        LinearLayout linkRow = SheetUi.row(a, R.drawable.ic_dark_mode, "웹페이지 다크 모드 연동",
                "웹 다크(🌙)와 앱 테마를 함께 켜고 끕니다", false, v -> {
                    boolean on = !Prefs.themeLinkWebDark(a.prefs);
                    a.prefs.edit().putBoolean(Prefs.THEME_LINK_WEB_DARK, on).apply();
                    sw.setChecked(on);
                    if (on) a.webDark.followTheme(a.isNight());   // 켜는 순간 지금 테마에 맞춤
                    a.toast(on ? "테마와 웹 다크 모드를 연동했어요" : "웹 다크 모드를 테마와 따로 켜고 끌게요");
                });
        linkRow.addView(sw, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        card.addView(linkRow);
        // 2.0.73: 누아르 스티치(바느질 선) 켜기/끄기 — 다른 테마에서는 쓰지 않아 부제로 알린다
        Switch stitchSw = SheetUi.toggle(a, a.prefs.getBoolean(Prefs.NOIR_STITCH, true));
        LinearLayout stitchRow = SheetUi.row(a, R.drawable.ic_palette, "스티치 선",
                "누아르 테마의 가죽 바느질 선", false, v -> {
                    boolean on = !a.prefs.getBoolean(Prefs.NOIR_STITCH, true);
                    a.prefs.edit().putBoolean(Prefs.NOIR_STITCH, on).apply();
                    stitchSw.setChecked(on);
                    // 바·주소창은 바로 다시 칠하고, 카드 창은 다음에 열 때부터 (이 카드는 닫았다 열면 반영)
                    a.applyTheme();
                    a.toast(on ? "스티치 선을 넣었어요" : "스티치 선을 뺐어요");
                });
        stitchRow.addView(stitchSw, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        card.addView(stitchRow);
        Dialog d = SheetUi.cardDialog(a, card);
        holder[0] = d;
        track(d);
        d.show();
    }

    /** 글자 크기 — 이 사이트만 / 모든 사이트 기본 (카드 안 두 칸 + ✓) */
    private void showTextZoomChoices() {
        boolean home = MainActivity.isHome(a.currentUrl);
        menuUrl = a.currentUrl;
        int global = Prefs.textZoom(a.prefs);
        String site = home ? null : a.siteZoom.siteName(menuUrl);
        int cur = site == null ? global : a.siteZoom.zoomFor(menuUrl);

        LinearLayout card = SheetUi.card(a, 24);
        card.addView(SheetUi.heading(a, "글자 크기: " + cur + "%", 17));
        LinearLayout list = SheetUi.body(a);
        ScrollView sc = SheetUi.scroll(a, list);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = a.dp(8);
        card.addView(sc, slp);

        final Dialog[] holder = new Dialog[1];
        if (site != null) {
            list.addView(SheetUi.section(a, "이 사이트만 (" + site + ")", 0));
            siteChoices = choices(cur);
            for (int i = 0; i < siteChoices.length; i++) {
                final int idx = i;
                list.addView(SheetUi.cardChoice(a, siteChoices[i] + "%", siteChoices[i] == cur, v -> {
                    if (holder[0] != null) holder[0].dismiss();
                    handle(BrowserMenu.ID_TZ_SITE + idx);
                }));
            }
            if (a.siteZoom.hasOwn(menuUrl)) {
                list.addView(SheetUi.cardChoice(a, "이 사이트 설정 지우기 — 기본 " + global + "% 따르기",
                        false, v -> {
                            if (holder[0] != null) holder[0].dismiss();
                            handle(BrowserMenu.ID_TZ_CLEAR);
                        }));
            }
        }
        list.addView(SheetUi.section(a, "모든 사이트 기본", 0));
        allChoices = choices(global);
        for (int i = 0; i < allChoices.length; i++) {
            final int idx = i;
            String label = allChoices[i] + "%" + (allChoices[i] == 100 ? " (처음 값)" : "");
            list.addView(SheetUi.cardChoice(a, label, allChoices[i] == global, v -> {
                if (holder[0] != null) holder[0].dismiss();
                handle(BrowserMenu.ID_TZ_ALL + idx);
            }));
        }
        Dialog d = SheetUi.cardDialog(a, card);
        holder[0] = d;
        d.setOnShowListener(x -> SheetUi.capCard(a, card, sc));
        track(d, card, sc);
        d.show();
    }

    /** "✨ 화질 개선 …" 처럼 앞에 붙은 이모지를 뗀 글자 */
    static String strip(String s) {
        if (s == null) return "";
        int i = 0;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (Character.isLetterOrDigit(c) || c == '(') break;
            i++;
        }
        String out = s.substring(i).trim();
        return out.isEmpty() ? s : out;
    }

    /** BrowserMenu.TEXT_ZOOMS + (목록에 없으면) 지금 값, 작은 순 */
    private static int[] choices(int cur) {
        for (int z : BrowserMenu.TEXT_ZOOMS) if (z == cur) return BrowserMenu.TEXT_ZOOMS;
        int[] r = new int[BrowserMenu.TEXT_ZOOMS.length + 1];
        int j = 0;
        boolean put = false;
        for (int z : BrowserMenu.TEXT_ZOOMS) {
            if (!put && cur < z) {
                r[j++] = cur;
                put = true;
            }
            r[j++] = z;
        }
        if (!put) r[j] = cur;
        return r;
    }

    private static String cutWarn(int z) {
        return z > 100 ? " (일부 사이트에서 글자가 잘릴 수 있어요)" : "";
    }

    /** 글자 크기를 눌렀을 때. 처리했으면 true */
    private boolean onTextZoomItem(int id) {
        if (id >= BrowserMenu.ID_TZ_SITE && id < BrowserMenu.ID_TZ_SITE + siteChoices.length) {
            int z = siteChoices[id - BrowserMenu.ID_TZ_SITE];
            String site = a.siteZoom.siteName(menuUrl);
            if (site == null) return true;
            a.siteZoom.setSite(menuUrl, z);
            a.toast(site + " 글자 크기 " + z + "%" + cutWarn(z));
            return true;
        }
        if (id >= BrowserMenu.ID_TZ_ALL && id < BrowserMenu.ID_TZ_ALL + allChoices.length) {
            int z = allChoices[id - BrowserMenu.ID_TZ_ALL];
            a.siteZoom.setGlobal(z, a.currentUrl);
            String own = a.siteZoom.hasOwn(a.currentUrl)
                    ? "\n(" + a.siteZoom.siteName(a.currentUrl) + ": 따로 정한 " + a.siteZoom.zoomFor(a.currentUrl) + "% 그대로)" : "";
            a.toast("모든 사이트 기본 글자 크기 " + z + "%" + cutWarn(z) + own);
            return true;
        }
        if (id == BrowserMenu.ID_TZ_CLEAR) {
            String key = a.siteZoom.clearSite(menuUrl);
            if (key != null) a.toast(key + " 설정을 지웠어요 (기본 " + Prefs.textZoom(a.prefs) + "% 따름)");
            return true;
        }
        return id == BrowserMenu.ID_TZ_HDR1 || id == BrowserMenu.ID_TZ_HDR2;
    }

    // ------------------------------------------------------------------ 항목 처리

    boolean handle(int id) {
        String url = a.web.getUrl();
        if (id >= 100 && id < 100 + MainActivity.ENGINE_KEYS.length) {
            a.prefs.edit().putString(Prefs.ENGINE, MainActivity.ENGINE_KEYS[id - 100]).apply();
            a.toast("검색엔진: " + MainActivity.ENGINE_NAMES[id - 100]);
            if (MainActivity.isHome(a.currentUrl)) a.web.reload();
            return true;
        }
        if (id >= BrowserMenu.ID_TZ_SITE && id <= BrowserMenu.ID_TZ_HDR2) return onTextZoomItem(id);
        if (id == BrowserMenu.H_YTQ || id == BrowserMenu.H_ENGINE || id == BrowserMenu.H_SPEED || id == BrowserMenu.H_VERSION) return true;
        if (id >= BrowserMenu.ID_SPEED && id < BrowserMenu.ID_SPEED + PlaybackSpeed.Pure.PCTS.length) {
            a.speed.set(PlaybackSpeed.Pure.PCTS[id - BrowserMenu.ID_SPEED]);
            return true;
        }
        if (id >= 400 && id < 400 + YouTubeTools.YTQ_RANKS.length) {
            int r = YouTubeTools.YTQ_RANKS[id - 400];
            a.prefs.edit().putInt(Prefs.YT_QUALITY, r).apply();
            a.yt.injectShortsNext();
            a.web.evaluateJavascript("window.__mybQ=" + r + ";if(window.__mybQfix)__mybQfix();", null);
            a.toast(r == 0 ? "유튜브가 화질을 알아서 정해요"
                    : "유튜브 영상을 " + YouTubeTools.YTQ_NAMES[id - 400] + "로 틀어요 (다음 영상부터 적용될 수 있어요)");
            return true;
        }
        if (BrowserMenu.themeOf(id) >= 0) {
            int t = BrowserMenu.themeOf(id);
            // 2.0.72: 어두운 바탕 테마(다크·누아르)면 웹 다크도 켠다 — 누아르도 다크와 똑같이 연동된다
            boolean night = UiTheme.night(t);
            // 1.0.110: 테마 연동이 켜져 있으면 웹 다크 모드도 고른 테마에 맞춘다. 화면을 다시 만들기(recreate)
            // 전에 저장해야 새 화면이 그 값으로 시작하고, 같은 테마를 골라 다시 만들지 않을 때는 지금 페이지에 바로 반영된다.
            a.webDark.followTheme(night);
            a.setUiTheme(t);
            return true;
        }
        switch (id) {
            case BrowserMenu.M_THEME:
                showThemeChoices();
                return true;
            case BrowserMenu.M_TEXT:
                showTextZoomChoices();
                return true;
            case BrowserMenu.M_TR_LANG:
                a.tools.settings(ToolsSheet.TRANSLATE);
                return true;
            case BrowserMenu.M_ASK_TAIL:
                a.tools.settings(ToolsSheet.ASK);
                return true;
            case BrowserMenu.M_SCROLL_SPEED:
                a.tools.settings(ToolsSheet.SCROLL);
                return true;
            case BrowserMenu.M_ADD_HOME:
                if (url != null) a.askAddDial(url, MainActivity.shortTitle(a.web.getTitle(), url));
                return true;
            case BrowserMenu.M_IG_FIT:
                a.igLayout.toggle();
                return true;
            case BrowserMenu.M_IG_FULL:   // 2.0.66 인스타 영상 전체 보이기
                a.igLayout.toggleFull();
                return true;
            case BrowserMenu.M_IG_EXPLORE:   // 2.0.56 인스타 돋보기 1:1 칸
                a.igLayout.toggleExplore();
                return true;
            case BrowserMenu.M_AVSYNC:
                a.avSync.showDialog();
                return true;
            case BrowserMenu.M_SOUND_FX:   // 2.0.75 음장 효과
                a.soundFx.showDialog();
                return true;
            case BrowserMenu.M_LOAD_METER:   // 2.0.74 부하 표시
                a.loadMeter.toggle();
                return true;
            case BrowserMenu.M_VIDEO_FILTER:   // 2.0.61
                a.videoFilter.showPicker(false);
                return true;
            case BrowserMenu.M_FX:
                a.videoFx.showDialog();
                return true;
            case BrowserMenu.M_READ_SET:
                a.reader.showTtsSettings();
                return true;
            case BrowserMenu.M_READ:
                a.reader.readPageAloud();
                return true;
            case BrowserMenu.M_IMMERSIVE:
                a.video.enterVideoMode();
                return true;
            case BrowserMenu.M_SHARE:
                if (url != null) a.share(url);
                return true;
            case BrowserMenu.M_COPY:
                if (url != null) a.copy(url);
                return true;
            case BrowserMenu.M_ADBLOCK:
                menu.toggleAdblock();
                return true;
            case BrowserMenu.M_ADBLOCK_EXPORT:   // 1.0.2 광고 데이터 추출 (클립보드 복사 + 파일 공유 카드)
                AdDebugExport.start(a);
                return true;
            case BrowserMenu.M_BGPLAY:
                a.bgPlayOn = !a.bgPlayOn;
                a.prefs.edit().putBoolean(Prefs.BG_PLAY, a.bgPlayOn).apply();
                if (!a.bgPlayOn) a.stopPlaybackService();
                a.toast(a.bgPlayOn ? "백그라운드 재생을 켰어요" : "백그라운드 재생을 껐어요");
                a.web.reload();
                return true;
            case BrowserMenu.M_BAR_HIDE: {   // 2.0.22 — 스크롤하면 위·아래 바 숨기기 (기본 켜짐)
                boolean on = !Prefs.barHideOnScroll(a.prefs);
                a.prefs.edit().putBoolean(Prefs.BAR_HIDE_SCROLL, on).apply();
                a.fullscreenBar.onPrefChanged();   // 끄면 지금 바로 원래 고정 상태로 (켜면 다음 스크롤부터)
                a.toast(on ? "아래로 스크롤하면 위·아래 바를 숨길게요" : "위·아래 바를 늘 보이게 할게요");
                return true;
            }
            case BrowserMenu.M_IMM_BAR_HIDE: {   // 2.0.26 — ⛶ 전체 페이지에서 위·아래 바 숨기기 (기본 켜짐)
                boolean on = !Prefs.immersiveBarHide(a.prefs);
                a.prefs.edit().putBoolean(Prefs.IMMERSIVE_BAR_HIDE, on).apply();
                a.fullscreenBar.onPrefChanged();   // 끄면 지금 바로 자리를 차지한 고정 막대로
                a.toast(on ? "전체화면에서 스크롤하면 위·아래 바를 숨길게요" : "전체화면에서도 위·아래 바를 늘 보이게 할게요");
                return true;
            }
            case BrowserMenu.M_WEB_DARK:   // 🌙 웹페이지 다크 모드 — 상단 버튼과 같은 값 (1.0.106)
                // 1.0.114: 연동 중이면 앱 테마도 함께 바뀌어 화면을 다시 만든다 — 카드를 먼저 닫는다
                if (a.webDark.willChangeTheme(!a.webDark.isOn())) menu.hide();
                a.webDark.set(!a.webDark.isOn(), true);
                return true;
            case BrowserMenu.M_SHORTS:
                a.yt.toggleShortsNext();
                return true;
            case BrowserMenu.M_YT_RESUME:
                a.ytResume.toggle();
                return true;
            case BrowserMenu.M_YT_FIRST_RELOAD: {
                boolean on = !Prefs.ytFirstReload(a.prefs);
                a.prefs.edit().putBoolean(Prefs.YT_FIRST_RELOAD, on).apply();
                a.toast(on ? "앱을 켜고 첫 유튜브 영상에서 한 번 새로고침해요" : "첫 영상 새로고침을 껐어요");
                return true;
            }
            case BrowserMenu.M_YT_AD_LIMIT: {   // 2.0.80 — 광고 새로고침 횟수 제한 (기본 꺼짐 = 무제한, 열린 탭에 바로)
                boolean on = !Prefs.ytAdLimit(a.prefs);
                a.prefs.edit().putBoolean(Prefs.YT_AD_LIMIT, on).apply();
                a.adblock.applyAdLimit();
                a.toast(on ? "광고 새로고침을 영상당 5회로 제한해요" : "광고 새로고침 횟수 제한을 껐어요 (무제한)");
                return true;
            }
            case BrowserMenu.M_MENU_GRID: {   // 2.0.55 — 더보기 모양 바둑판↔목록 (겉모습만, 항목·동작은 같다)
                boolean on = !Prefs.menuGrid(a.prefs);
                a.prefs.edit().putBoolean(Prefs.MENU_GRID, on).apply();
                menu.reopen();
                a.toast(on ? "더보기를 바둑판 모양으로 보여 드려요" : "더보기를 목록 모양으로 보여 드려요");
                return true;
            }
            case BrowserMenu.M_YT_AD_NOTICE: {
                boolean on = !Prefs.ytAdNotice(a.prefs);
                a.prefs.edit().putBoolean(Prefs.YT_AD_NOTICE, on).apply();
                a.toast(on ? "광고를 알아채면 잠깐 알려 드려요" : "광고 감지 알림을 껐어요");
                return true;
            }
            case BrowserMenu.M_ZOOM: {
                boolean z = !Prefs.forceZoom(a.prefs);
                a.prefs.edit().putBoolean(Prefs.FORCE_ZOOM, z).apply();
                a.toast(z ? "모든 사이트에서 손가락으로 확대할 수 있어요" : "사이트가 정한 대로 확대해요");
                a.web.reload();
                return true;
            }
            case BrowserMenu.M_DESKTOP:
                a.prefs.edit().putBoolean(Prefs.DESKTOP, !Prefs.desktop(a.prefs)).apply();
                a.webView.applyUserAgent();
                a.web.reload();
                return true;
            case BrowserMenu.M_SELF_CHECK:   // 1.0.127 자가 점검 — 결과 카드를 띄우고 닫기는 MenuDialogs가 함께 맡는다
                track(SelfCheck.show(a));
                return true;
            case BrowserMenu.M_CLEAR: {
                Dialog d = SheetUi.confirm(a, "방문기록·쿠키 지우기",
                        "로그인 상태도 모두 풀려요. 홈 바로가기(폴더 포함)와 설정은 그대로예요.",
                        "지우기", true, () -> {
                            a.web.clearCache(true);
                            a.web.clearHistory();
                            CookieManager.getInstance().removeAllCookies(null);
                            WebStorage.getInstance().deleteAllData();
                            a.toast("지웠어요");
                            a.bars.goHome();
                        });
                track(d);
                d.show();
                return true;
            }
            default:
                return false;
        }
    }
}
