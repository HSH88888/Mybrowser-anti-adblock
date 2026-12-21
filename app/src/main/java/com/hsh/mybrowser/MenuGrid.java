package com.hsh.mybrowser;

import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * 더보기 **바둑판 모양** (2.0.55, 사용자 요청 — 스크린샷 대신 그림으로 확인받은 모양).
 *
 * <p><b>겉모습만 바꾼다.</b> 칸마다 지금 목록 줄이 하던 일을 그대로 부른다 — `dialogs.pick(id)`·`dialogs.handle(id)`·
 * `a.tools.run(tool)`·고르기 카드. 그래서 기능·설정·메뉴 번호는 목록 모양과 똑같다(새 동작 없음).
 * 구역 제목 아래 칸을 늘어놓고, 켜진 기능은 칸에 강조색, 고른 값(1×·네이버·120%…)은 칸 아래 작은 글씨.
 * 켜고 끄는 칸은 누르면 카드를 연 채 그 자리에서 바뀌고, 고르기·창을 여는 칸은 카드를 닫고 연다(목록과 같음).
 *
 * <p>칸 수·카드 폭은 화면 폭으로 정한다(`MenuLayout.gridColumns`·`gridCardWidthDp`): 폴드 전면 4칸 · 펼침 세로 6칸 ·
 * 펼침 가로 8칸. 폴드를 접고 펴면 `BrowserMenu.onScreenChanged`가 카드를 닫으므로 다시 열 때 새로 잰다.
 * 머리(제목·공유)는 고정, 칸 영역만 위아래로 스크롤(BrowserMenu.render의 ScrollView). 스크롤하던 손가락은
 * ScrollView가 가로채므로 칸이 잘못 눌리지 않는다.
 *
 * <p>모양을 목록으로 되돌리기: 앱 설정 칸 `더보기 모양`(바둑판) 또는 목록의 `앱 설정 › 더보기 바둑판 모양` 스위치
 * (`Prefs.MENU_GRID`, 기본 켬). 기능(Feature)이 아님 — BrowserMenu가 쥐고 쓴다(MainActivity 0줄).
 */
final class MenuGrid {
    private final BrowserMenu menu;
    private final MainActivity a;
    /** 칸 높이 하나 (2.0.65) — 아이콘 + 이름 두 줄 + 값 한 줄이 들어가는 높이 */
    private static final int TILE_H_DP = 88;
    /** 지금 카드에 그린 칸들 — 하나를 누르면 모두 다시 칠한다(서로 영향을 주는 설정이 있어서) */
    private final List<Tile> tiles = new ArrayList<>();

    MenuGrid(BrowserMenu menu) {
        this.menu = menu;
        this.a = menu.a;
    }

    /** 칸 하나 — 켜짐(on)과 고른 값(value)은 누를 때마다 다시 읽는다 */
    private final class Tile {
        final int icon;
        final String label;
        final BooleanSupplier on;      // null = 켜고 끄는 칸이 아님
        final Supplier<String> value;  // null = 값 없음
        final Runnable action;
        final boolean keepOpen;        // true = 카드를 연 채 그 자리에서 (토글)
        LinearLayout view;
        ImageView iconView;
        TextView labelView, valueView;

        Tile(int icon, String label, BooleanSupplier on, Supplier<String> value, Runnable action, boolean keepOpen) {
            this.icon = icon;
            this.label = label;
            this.on = on;
            this.value = value;
            this.action = action;
            this.keepOpen = keepOpen;
        }

        /**
         * 누아르 칸 (2.0.72) — 꺼짐: 가는 테두리 네모(모서리 2dp) · 켜짐: 은백색으로 채운 면 + 검은 글자.
         * 칸 크기·아이콘·글자는 그대로, 바탕과 색만 다르다.
         */
        private void paintNoir(boolean lit) {
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(a.dp(2));
            g.setColor(lit ? a.accent() : 0x00000000);
            g.setStroke(Math.max(1, a.dp(1)), lit ? a.accent() : UiTheme.HAIR);
            view.setBackground(g);
            iconView.setColorFilter(lit ? a.onAccent() : a.color(R.color.on_surface_variant));
            labelView.setTextColor(lit ? a.onAccent() : a.color(R.color.on_surface));
        }

        void paint() {
            boolean lit = on != null && on.getAsBoolean();
            if (a.noir()) {
                paintNoir(lit);
            } else {
                GradientDrawable g = new GradientDrawable();
                g.setCornerRadius(a.dp(14));
                g.setColor(lit ? a.accentSoft() : 0x00000000);
                g.setStroke(Math.max(1, a.dp(lit ? 1 : 0.6f)), lit ? a.accent() : a.color(R.color.outline));
                view.setBackground(g);
                int fg = lit ? a.accent() : a.color(R.color.on_surface);
                iconView.setColorFilter(lit ? a.accent() : a.color(R.color.on_surface_variant));
                labelView.setTextColor(fg);
            }
            if (valueView != null) {
                String v = value.get();
                valueView.setText(v == null ? "" : v);
                valueView.setVisibility(v == null || v.isEmpty() ? View.GONE : View.VISIBLE);
                if (a.noir()) valueView.setTextColor(lit ? a.onAccent() : a.color(R.color.on_surface_variant));
                else valueView.setTextColor(lit ? a.accent() : a.color(R.color.on_surface_variant));
            }
            view.setContentDescription(label + (on == null ? "" : lit ? " 켜짐" : " 꺼짐"));
        }
    }

    /** 칸을 누름 — 토글은 그 자리에서 다시 칠하고, 나머지는 목록과 같은 길로 (카드를 닫고) */
    private void tap(Tile t) {
        t.action.run();
        if (t.keepOpen) for (Tile x : tiles) x.paint();
    }

    // ------------------------------------------------------------------ 칸 만들기 도우미

    /** 켜고 끄는 칸 — 목록의 toggleRow와 같은 `dialogs.handle(id)` */
    private Tile toggle(int id, int icon, String label, BooleanSupplier on) {
        return new Tile(icon, label, on, null, () -> menu.dialogs.handle(id), true);
    }

    /** 고르기·창을 여는 칸 — 목록의 줄과 같은 `dialogs.pick(id)` (카드를 닫고 연다) */
    private Tile open(int id, int icon, String label, Supplier<String> value) {
        return new Tile(icon, label, null, value, () -> menu.dialogs.pick(id), false);
    }

    /** 고르기·창을 여는 칸인데 '켜짐'도 보여 줄 것 (2.0.65 — 화질 필터·색감 조절·싱크 조절 등, 사용자: "선택돼도 표시가 안 뜬다") */
    private Tile openOn(int id, int icon, String label, BooleanSupplier on, Supplier<String> value) {
        return new Tile(icon, label, on, value, () -> menu.dialogs.pick(id), false);
    }

    private Tile run(int icon, String label, Supplier<String> value, Runnable r) {
        return new Tile(icon, label, null, value, r, false);
    }

    /** 번역·AI 질문·자동 스크롤 — 목록의 toolToggleRow와 같은 `a.tools.run(tool)` */
    private Tile tool(int tool) {
        return new Tile(ToolsSheet.ICONS[tool], ToolsSheet.NAMES[tool], () -> a.tools.isOn(tool), null,
                () -> a.tools.run(tool), true);
    }

    // ------------------------------------------------------------------ 바둑판

    /** 카드 안 내용 — 구역 제목 + 칸들 (BrowserMenu.render가 ScrollView에 넣는다) */
    LinearLayout build(boolean home, int cols) {
        tiles.clear();
        LinearLayout body = SheetUi.body(a);
        body.setPadding(a.dp(8), a.dp(2), a.dp(8), a.dp(8));

        // 2.0.66: 인스타그램 구역 — 인스타그램을 볼 때만 (사용자 요청: 인스타 전용 설정을 한곳에)
        // 2.0.67: 맨 위로 (맨 아래에 있어 못 찾았다 — 사용자)
        if (LinkRouter.isInstagram(a.currentUrl)) {
            List<Tile> ig = new ArrayList<>();
            ig.add(toggle(BrowserMenu.M_IG_FULL, R.drawable.ic_fullscreen, "영상 전체 보이기", () -> a.igLayout.fullOn()));
            ig.add(toggle(BrowserMenu.M_IG_FIT, R.drawable.ic_settings, "펼쳐도 휴대폰 모양", () -> a.igLayout.setting()));
            ig.add(toggle(BrowserMenu.M_IG_EXPLORE, R.drawable.ic_search, "돋보기 1:1", () -> a.igLayout.exploreOn()));
            section(body, "인스타그램", ig, cols);
        }

        List<Tile> often = new ArrayList<>();
        if (!home) often.add(open(BrowserMenu.M_IMMERSIVE, R.drawable.ic_fullscreen, "전체화면 보기", null));
        often.add(toggle(BrowserMenu.M_ADBLOCK, R.drawable.ic_shield, "광고 차단", () -> a.adblockOn));
        // 1.0.2 — 광고 차단 바로 옆에 '광고 데이터 추출' (광고가 뜨면 눌러 최근 요청·DOM을 보낸다)
        often.add(open(BrowserMenu.M_ADBLOCK_EXPORT, R.drawable.ic_shield, "광고 데이터 추출", null));
        often.add(toggle(BrowserMenu.M_BGPLAY, R.drawable.ic_play, "백그라운드 재생", () -> a.bgPlayOn));
        if (!home) often.add(open(BrowserMenu.M_SHARE, R.drawable.ic_share, "링크 공유", null));
        section(body, "자주 쓰는 것", often, cols);

        List<Tile> tools = new ArrayList<>();
        tools.add(new Tile(ToolsSheet.ICONS[ToolsSheet.READ], ToolsSheet.NAMES[ToolsSheet.READ],
                () -> a.tools.isOn(ToolsSheet.READ),   // 2.0.65: 읽는 중이면 켜짐 색
                () -> a.tools.isOn(ToolsSheet.READ) ? "읽는 중" : null, () -> {
                    menu.hide();
                    a.tools.run(ToolsSheet.READ);
                }, false));
        tools.add(tool(ToolsSheet.TRANSLATE));
        tools.add(tool(ToolsSheet.ASK));
        tools.add(tool(ToolsSheet.SCROLL));
        tools.add(run(R.drawable.ic_tools, "확장 기능", null, () -> {
            menu.hide();
            a.extensions.show();
        }));
        tools.add(open(BrowserMenu.M_TR_LANG, R.drawable.ic_translate, "번역 언어", null));
        tools.add(open(BrowserMenu.M_ASK_TAIL, R.drawable.ic_ai, "AI 질문 설정", null));
        tools.add(open(BrowserMenu.M_SCROLL_SPEED, R.drawable.ic_auto_scroll, "스크롤 속도",
                () -> AutoScroll.NAMES[a.autoScroll.speedIndex()]));
        tools.add(open(BrowserMenu.M_READ_SET, R.drawable.ic_speaker, "읽기 설정", null));
        section(body, "도구", tools, cols);

        List<Tile> video = new ArrayList<>();
        // 2.0.65: 1×가 아니면 켜짐 색 (값은 아래 작은 글씨)
        video.add(new Tile(R.drawable.ic_play, "재생 속도",
                () -> !"1×".equals(PlaybackSpeed.Pure.name(a.speed.current())),
                () -> PlaybackSpeed.Pure.name(a.speed.current()), () -> {
                    menu.hide();
                    menu.dialogs.showSpeedChoices();
                }, false));
        video.add(run(R.drawable.ic_settings, "유튜브 화질", menu.dialogs::ytqName, () -> {
            menu.hide();
            menu.dialogs.showYtqChoices();
        }));
        // 2.0.65: 이름은 짧게(칸 높이가 들쭉날쭉하던 것), 켜져 있으면 켜짐 색 + 값
        video.add(openOn(BrowserMenu.M_VIDEO_FILTER, R.drawable.ic_filter, "화질 필터",
                () -> a.videoFilter.current() > 0, () -> a.videoFilter.current() > 0 ? a.videoFilter.name() : null));
        video.add(openOn(BrowserMenu.M_FX, R.drawable.ic_palette, "색감 조절", a.videoFx::isOn, null));
        // 2.0.75: 음장 효과 + 이퀄라이저 (켜져 있으면 켜짐 색 + 이름)
        video.add(openOn(BrowserMenu.M_SOUND_FX, R.drawable.ic_equalizer, "음장 효과", a.soundFx::isOn, a.soundFx::shortValue));
        video.add(openOn(BrowserMenu.M_AVSYNC, R.drawable.ic_speaker, "싱크 조절", a.avSync::enabled, a.avSync::shortValue));
        video.add(toggle(BrowserMenu.M_YT_RESUME, R.drawable.ic_history, "이어보기", () -> a.ytResume.isOn()));
        video.add(toggle(BrowserMenu.M_SHORTS, R.drawable.ic_play, "쇼츠 넘김", () -> a.yt.shortsNextOn));
        video.add(toggle(BrowserMenu.M_YT_FIRST_RELOAD, R.drawable.ic_reload, "첫 영상 새로고침",
                () -> Prefs.ytFirstReload(a.prefs)));
        video.add(toggle(BrowserMenu.M_YT_AD_NOTICE, R.drawable.ic_settings, "광고 감지 알림",
                () -> Prefs.ytAdNotice(a.prefs)));
        // 2.0.74: 영상 재생 중 CPU·RAM 작게 (기본 꺼짐)
        video.add(toggle(BrowserMenu.M_LOAD_METER, R.drawable.ic_meter, "부하 표시", a.loadMeter::isOn));
        section(body, "영상", video, cols);

        List<Tile> page = new ArrayList<>();
        if (!home) {
            ShortcutFolderStore.Pure.Item it = a.shortcuts.store.find(a.currentUrl);
            boolean saved = it != null;
            page.add(new Tile(saved ? R.drawable.ic_star_on : R.drawable.ic_star, saved ? "바로가기 빼기" : "바로가기 담기",
                    () -> a.shortcuts.store.find(a.currentUrl) != null, null, () -> {
                        menu.hide();
                        a.shortcuts.toggleCurrent();
                    }, false));
            page.add(open(BrowserMenu.M_COPY, R.drawable.ic_copy, "링크 복사", null));
        }
        // 2.0.65: 값은 "120%"만, 100%가 아니면 켜짐 색
        page.add(openOn(BrowserMenu.M_TEXT, R.drawable.ic_translate, "글자 크기",
                () -> menu.textZoomPercent() != 100, () -> menu.textZoomPercent() + "%"));
        page.add(toggle(BrowserMenu.M_DESKTOP, R.drawable.ic_settings, "PC 버전", () -> Prefs.desktop(a.prefs)));
        page.add(toggle(BrowserMenu.M_ZOOM, R.drawable.ic_fullscreen, "손가락 확대", () -> Prefs.forceZoom(a.prefs)));
        section(body, "페이지", page, cols);


        List<Tile> app = new ArrayList<>();
        app.add(run(R.drawable.ic_search, "검색엔진", a::engineName, () -> {
            menu.hide();
            menu.dialogs.showEngineChoices();
        }));
        app.add(run(R.drawable.ic_settings, "테마", a::uiThemeName, () -> {
            menu.hide();
            menu.dialogs.showThemeChoices();
        }));
        app.add(toggle(BrowserMenu.M_WEB_DARK, R.drawable.ic_dark_mode, "웹 다크", a.webDark::isOn));
        app.add(toggle(BrowserMenu.M_BAR_HIDE, R.drawable.ic_fullscreen, "바 숨기기", () -> Prefs.barHideOnScroll(a.prefs)));
        app.add(toggle(BrowserMenu.M_IMM_BAR_HIDE, R.drawable.ic_fullscreen, "전체화면 바 숨기기",
                () -> Prefs.immersiveBarHide(a.prefs)));
        app.add(open(BrowserMenu.M_CLEAR, R.drawable.ic_history, "기록 지우기", null));
        app.add(open(BrowserMenu.M_SELF_CHECK, R.drawable.ic_check, "자가 점검", null));
        app.add(new Tile(R.drawable.ic_menu, "더보기 모양", null, () -> "바둑판",
                () -> menu.dialogs.handle(BrowserMenu.M_MENU_GRID), false));
        section(body, "앱 설정", app, cols);

        for (Tile t : tiles) t.paint();
        return body;
    }

    /** 구역 제목 + 칸을 cols개씩 한 줄로 (모자란 자리는 빈칸으로 채워 칸 폭을 맞춘다) */
    private void section(LinearLayout body, String title, List<Tile> list, int cols) {
        if (list.isEmpty()) return;
        body.addView(SheetUi.section(a, title));
        for (int i = 0; i < list.size(); i += cols) {
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int c = 0; c < cols; c++) {
                // 2.0.65: 모든 칸 같은 높이 (값 글씨·두 줄 이름 유무로 칸 크기가 달랐다 — 사용자)
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, a.dp(TILE_H_DP), 1f);
                lp.setMargins(a.dp(3), a.dp(3), a.dp(3), a.dp(3));
                if (i + c < list.size()) {
                    row.addView(tileView(list.get(i + c)), lp);
                } else {
                    row.addView(new View(a), lp);
                }
            }
            body.addView(row);
        }
    }

    private View tileView(Tile t) {
        LinearLayout v = new LinearLayout(a);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setGravity(Gravity.CENTER);
        v.setMinimumHeight(a.dp(TILE_H_DP));
        v.setPadding(a.dp(2), a.dp(8), a.dp(2), a.dp(8));
        v.setClickable(true);
        v.setFocusable(true);

        ImageView ic = new ImageView(a);
        ic.setImageResource(t.icon);
        ic.setScaleType(ImageView.ScaleType.FIT_CENTER);
        v.addView(ic, new LinearLayout.LayoutParams(a.dp(22), a.dp(22)));

        TextView lb = new TextView(a);
        lb.setText(t.label);
        lb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        lb.setGravity(Gravity.CENTER);
        lb.setMaxLines(2);
        lb.setEllipsize(TextUtils.TruncateAt.END);
        lb.setLineSpacing(0, 1.05f);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        llp.topMargin = a.dp(4);
        v.addView(lb, llp);

        TextView val = null;
        if (t.value != null) {
            val = new TextView(a);
            val.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            val.setGravity(Gravity.CENTER);
            val.setSingleLine(true);
            val.setEllipsize(TextUtils.TruncateAt.END);
            val.setTypeface(Typeface.DEFAULT);
            v.addView(val, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        t.view = v;
        t.iconView = ic;
        t.labelView = lb;
        t.valueView = val;
        v.setOnClickListener(x -> tap(t));
        tiles.add(t);
        return v;
    }
}
