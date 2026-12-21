package com.hsh.mybrowser;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.TextView;

/**
 * 테마(화이트·다크)와 시스템 바 — 고른 테마로 화면 색을 다시 칠하고(applyTheme),
 * 상태바·내비게이션 바 밑까지 쓰는 화면(edge-to-edge)에 맞춰 여백을 잡는다(layoutForInsets).
 *
 * <p><b>1.0.129 — 시스템 바는 이 파일의 {@link #syncSystemBars()} 한 곳만 켜고 끈다.</b>
 * 예전에는 `VideoControls.hideBars`·`rehideBars`·`PlaybackSpeed`·`setLightNavBar`가 각자
 * `insetsController.hide()/show()`를 불러, 폴드 펼침·회전·알림창 복귀 때 서로 덮어쓰며 시스템 바가 남거나
 * 스와이프로 잠깐 내려온 내비게이션 바에 하단 막대가 반쯤 가렸다. 이제
 * ① 표시/숨김은 `syncSystemBars()` 하나 ② insets 리스너가 **전체화면인데 시스템 바가 보이면 다시 잠그고**
 * ③ `MainActivity.onWindowFocusChanged`가 포커스 복귀 때 다시 맞춘다.
 *
 * <p><b>2.0.23 — 재잠금은 insets 콜백 안이 아니라 다음 프레임에.</b> 1.0.129는 콜백 안에서 곧바로
 * `hide()`를 불렀는데, 안드로이드 15/16(삼성 One UI 8, 폴드8)에서는 **insets를 처리하는 도중의
 * `WindowInsetsController.hide()`를 윈도우 매니저가 무시하는 경우가 있다** — ⛶ 전체 페이지인데
 * 상태바 아이콘과 3버튼 내비게이션이 그대로 남아 페이지 위에 겹쳤다(사용자 녹화 45700).
 * 이제 리스너는 `postRelock()`으로 **다음 프레임**에 미루고, 한 박자 늦게 다시 띄우는 기기를 위해
 * 120ms 뒤 한 번 더 부른다(일반 화면 복귀·바가 숨은 것을 확인하면 `cancelRelock()`).
 *
 * <p>기능 도우미가 아니다 (Feature 알림을 받지 않음 — MainActivity가 직접 부름).
 * 테마 값을 고르고 화면을 다시 만드는 일은 Activity라서 MainActivity(setUiTheme)에 있다.
 */
final class ThemeHelper {

    final MainActivity a;

    ThemeHelper(MainActivity a) {
        this.a = a;
    }

    /**
     * 내비게이션 바 자리(px) — 전체화면에서 떠 있는 하단 막대가 그 위로 올라오게 (1.0.108).
     * **2.0.25:** 지금 보이는 높이만 쓴다(`FullscreenBar.Pure.navReserve`). 1.0.129는 `getInsetsIgnoringVisibility`
     * (보였을 때의 높이)까지 잡아 두어 스와이프로 바가 내려와도 안 가리게 했지만, 시스템 바가 숨은 `⛶`에서도
     * 늘 그 높이만큼 띄워 **하단 바 밑에 큰 여백**이 생겼다(사용자 녹화 45726). 내비게이션 바가 실제로 내려오면
     * insets가 바뀌어 그때 그만큼 올라간다.
     */
    int navBarInset = 0;

    /**
     * insets 리스너가 시스템 바가 풀린 것을 봤을 때 다시 잠그는 예약 (2.0.23).
     * 콜백 안에서 바로 `hide()`를 부르면 One UI(안드로이드 15/16)가 무시하므로 **다음 프레임**으로 미룬다.
     */
    private final Runnable relockBars = this::relockNow;
    /** 재잠금을 예약한 시각 — 같은 인셋 통과에서 되풀이 예약하지 않는다 */
    private long relockAt = 0L;
    /** 한 박자 늦게 다시 띄우는 기기용 두 번째 재잠금 (ms) */
    static final int RELOCK_AGAIN_MS = 120;
    /** 이 간격 안에서 들어온 인셋 통과는 예약을 다시 걸지 않는다 (ms) */
    static final int RELOCK_GAP_MS = 32;

    /**
     * 테마(화이트·다크)에 맞춰 화면 색을 다시 읽는다. 바탕(상단·하단·구분선)은 중립 표면색,
     * 강조색은 두 테마 모두에서 잘 보이는 파랑 하나 — 메이저 브라우저와 같은 방식.
     */
    void applyTheme() {
        int c = a.accent();
        int surface = a.color(R.color.surface);
        int onSurface = a.color(R.color.on_surface);
        int variant = a.color(R.color.on_surface_variant);
        if (a.noir()) {
            // 2.0.72 누아르: 상단·하단 바는 가죽결 (뷰마다 Drawable 따로 — 같은 조각 그림을 나눠 씀)
            // 2.0.73: 상단 바 아래 끝 · 하단 바 위 끝에 가로 스티치 한 줄 (가죽 띠를 꿰맨 느낌, 스위치로 끔)
            a.topBar.setBackground(Leather.withStitch(a, Leather.background(a), Leather.STITCH_BOTTOM, 3, 0));
            a.bottomBar.setBackground(Leather.withStitch(a, Leather.background(a), Leather.STITCH_TOP, 3, 0));
            // 창 바탕도 누아르 검정 — 다시 만들 때 잠깐 비치는 다크 바탕(#12151B 푸른 기)이 보이지 않게
            a.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(surface));
        } else {
            a.topBar.setBackgroundColor(surface);
            a.bottomBar.setBackgroundColor(surface);
        }
        a.divider.setBackgroundColor(a.color(R.color.outline));
        a.bars.applyBarMode();   // 알약 바탕·테두리, 미니/일반/확장 모양 (강조색도 여기서)
        a.urlBar.setTextColor(onSurface);
        a.urlBar.setHintTextColor(variant);
        // 상태바는 투명: 상단바 색이 상태바 뒤까지 이어짐
        a.progress.setProgressTintList(ColorStateList.valueOf(c));
        a.progress.setProgressBackgroundTintList(ColorStateList.valueOf(a.color(R.color.progress_track)));
        a.backBtn.setColorFilter(variant);
        a.fwdBtn.setColorFilter(variant);
        a.homeBtn.setColorFilter(variant);
        a.moreBtn.setColorFilter(variant);
        a.reloadBtn.setColorFilter(variant);
        // ⛶ 색·설명 (전체 페이지로 보는 중이면 강조색 + '전체화면 해제') — 색을 여기서 따로 칠하지 않는다
        a.video.updateFab();
        a.searchIcon.setColorFilter(variant);
        for (TextView t : a.navLabels) t.setTextColor(variant);
        a.bars.repaintGo();
        a.bars.updateNav();
        a.bars.updateGo();
        setLightNavBar();
    }

    // ------------------------------------------------------------------ 시스템 바 (edge-to-edge)

    /**
     * 화면을 상태바·내비게이션 바 밑까지 쓰는 방식(안드로이드 15+ 필수)에 맞춰
     * 주소창은 상태바 아래로, 하단 메뉴는 내비게이션 바·키보드 위로 띄운다.
     */
    @SuppressWarnings("deprecation")
    void setupEdgeToEdge() {
        Window w = a.getWindow();
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 29) w.setNavigationBarContrastEnforced(false);
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            w.setAttributes(lp);
        }
        if (Build.VERSION.SDK_INT >= 30) w.setDecorFitsSystemWindows(false);
        a.rootView.setOnApplyWindowInsetsListener((v, insets) -> {
            boolean imeVisible = false;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets sys = insets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                // 2.0.25: 숨은 내비게이션 바의 높이(getInsetsIgnoringVisibility)는 더 이상 쓰지 않는다 —
                // 시스템 바가 숨은 ⛶에서도 그 높이만큼 띄워 하단 바 밑에 검은 여백이 생겼다(녹화 45726).
                // 지금 보이는 높이만 쓴다 — 바가 스와이프로 내려오면 insets가 바뀌어 그때 올라간다.
                android.graphics.Insets ime = insets.getInsets(WindowInsets.Type.ime());
                a.sysInsets = new int[]{sys.left, sys.top, sys.right, Math.max(sys.bottom, ime.bottom)};
                navBarInset = FullscreenBar.Pure.navReserve(sys.bottom);
                imeVisible = insets.isVisible(WindowInsets.Type.ime());
            } else {
                a.sysInsets = new int[]{insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                        insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom()};
                navBarInset = insets.getSystemWindowInsetBottom();
            }
            layoutForInsets();
            // 1.0.129 → 2.0.23: 전체화면인데 시스템 바가 보인다 = 안드로이드가 회전·폴드 펼침·포커스 복귀·스와이프로 다시 띄운 것.
            // **insets 콜백 안에서 그 자리에서 hide()를 부르면 안드로이드 15/16(삼성 One UI 8)이 무시하는 경우가 있다**
            // (녹화 45700 — ⛶ 전체 페이지인데 상태바 아이콘·3버튼 내비게이션이 그대로 남아 페이지 위에 겹쳤다).
            // 그래서 다음 프레임으로 미뤄 다시 잠근다(`postRelock`). 키보드(IME)가 올라와 있는 동안은 그 바를 건드리지 않는다.
            if (Build.VERSION.SDK_INT >= 30 && a.video != null && a.video.videoUiActive()) {
                if (imeVisible || !insets.isVisible(WindowInsets.Type.systemBars())) {
                    cancelRelock();   // 이미 숨었다 (또는 키보드가 올라와 있다) — 예약을 버린다
                } else {
                    postRelock();
                }
            }
            // 웹 화면에는 이미 여백을 줬으므로 더 전달하지 않음
            return Build.VERSION.SDK_INT >= 30 ? WindowInsets.CONSUMED : insets.consumeSystemWindowInsets();
        });
        a.rootView.requestApplyInsets();
    }

    void layoutForInsets() {
        if (a.mainView == null || a.topBar == null) return;
        if (a.video.videoUiActive()) {
            // 화면 전체를 쓴다 (시스템 바가 숨으므로 mainView 여백 0)
            a.mainView.setPadding(0, 0, 0, 0);
            // 1.0.108: 전체 페이지에서도 키보드·아래 창(AI·번역) 때문에 상단 상태바·하단 내비게이션 바가 잠깐 내려온다.
            // 떠 있는 두 막대가 그 밑에 깔리거나 반쯤 잘리지 않게 그만큼 여백을 주고,
            // 높이가 바뀐 만큼 FullscreenBar가 숨김 거리(translationY)를 다시 잰다 — 안 하면 어긋난 채 남는다.
            // 2.0.25: 하단 여백(navBarInset)은 **지금 보이는 내비게이션 바 높이**만 — 숨은 동안엔 바닥에 가깝게 둔다.
            a.topBar.setPadding(a.dp(8) + a.sysInsets[0], a.dp(6) + a.sysInsets[1], a.dp(6) + a.sysInsets[2], a.dp(6));
            if (a.bottomBar != null) a.bottomBar.setPadding(a.sysInsets[0], 0, a.sysInsets[2], navBarInset);
            a.fullscreenBar.onInsets();
            return;
        }
        if (a.fullscreenBar != null && a.fullscreenBar.overlayMode()) {
            // 2.0.25 덮기(오버레이) — 일반 화면에서도 막대가 웹 화면 위에 떠서 덮고 미끄러진다.
            // 웹 화면은 상태바 아래에서 시작해 내비게이션 바·키보드 위에서 끝나고,
            // 하단 막대는 키보드 높이(ime)가 아니라 실제 내비게이션 바 높이(navBarInset)만 여백으로 둬
            // 키보드가 올라올 때 하단 바가 화면 절반으로 부풀지 않게 한다. 가로 컷아웃·측면 바도 좌우 여백으로 피한다.
            a.mainView.setPadding(a.sysInsets[0], a.sysInsets[1], a.sysInsets[2], a.sysInsets[3]);
            a.topBar.setPadding(a.dp(8) + a.sysInsets[0], a.dp(6) + a.sysInsets[1], a.dp(6) + a.sysInsets[2], a.dp(6));
            if (a.bottomBar != null) a.bottomBar.setPadding(a.sysInsets[0], 0, a.sysInsets[2], navBarInset);
            a.fullscreenBar.onInsets();
            return;
        }
        a.mainView.setPadding(a.sysInsets[0], 0, a.sysInsets[2], a.sysInsets[3]);
        a.topBar.setPadding(a.dp(8), a.dp(6) + a.sysInsets[1], a.dp(6), a.dp(6));
        if (a.bottomBar != null) a.bottomBar.setPadding(0, 0, 0, 0);   // 전체화면에서 넣은 여백을 되돌림
        // 폴드·회전·insets 변화에서 막대 높이가 바뀌면 FullscreenBar가 숨김 거리를 다시 잰다.
        if (a.fullscreenBar != null) a.fullscreenBar.onInsets();
    }

    /**
     * 상태바·내비게이션 바를 켜거나 끄는 <b>단일 관문</b> (1.0.129).
     *
     * <p>전체화면(`video.videoUiActive()` = 진짜 전체화면·⛶ 전체 페이지·영상 확대)이면 숨기고
     * `BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE`로 스와이프해야만 잠깐 나오게 하며,
     * 아니면 보이고 테마에 맞춰 아이콘 밝기를 정한다(라이트 = 어두운 아이콘).
     *
     * <p>부르는 곳: `VideoControls`(진입·복귀·회전·재확인, `enterImmersive`·`hideBars` 경유),
     * `Translate.restoreFullscreenBars`(아래 창을 닫은 뒤), `exitVideoMode`·`exitFullscreen`·`applyTheme`,
     * insets 리스너가 예약한 재잠금(`postRelock` → 다음 프레임), `MainActivity.onWindowFocusChanged`(포커스 복귀).
     * 이 메서드 밖에서 `insetsController.hide()/show()`를 부르지 말 것 — 서로 덮어쓰며 바가 남던 원인이었다.
     */
    @SuppressWarnings("deprecation")
    void syncSystemBars() {
        Window w = a.getWindow();
        if (w == null) return;
        boolean full = a.video != null && a.video.videoUiActive();
        if (!full) cancelRelock();   // 일반 화면으로 돌아왔으면 예약된 재잠금은 버린다 (2.0.23)
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = w.getInsetsController();
            if (c == null) return;
            if (full) {
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                c.hide(WindowInsets.Type.systemBars());
            } else {
                c.show(WindowInsets.Type.systemBars());
                int mask = WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS;
                // 라이트: 바탕이 밝으니 아이콘은 어둡게 / 다크: 반대로
                int want = a.isNight() ? 0 : mask;
                c.setSystemBarsAppearance(want, mask);
            }
        } else if (full) {
            w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        } else {
            w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        }
    }

    /**
     * 전체화면인데 시스템 바가 다시 보일 때 다시 잠그는 **예약** (2.0.23).
     *
     * <p>insets 콜백 안에서 그 자리에서 `hide()`를 부르면 안드로이드 15/16(삼성 One UI 8, 폴드8)이
     * 무시하는 경우가 있어(녹화 45700 — ⛶ 전체 페이지인데 상태바 아이콘·3버튼 내비게이션이 그대로 남음)
     * ① 콜백을 빠져나온 **다음 프레임**에 한 번, ② 한 박자 늦게 다시 띄우는 기기를 위해 `RELOCK_AGAIN_MS` 뒤 한 번 더 부른다.
     * 같은 인셋 통과에서 되풀이 예약하지 않게 `RELOCK_GAP_MS`로 간격을 두고, 예약은 `removeCallbacks`로 하나만 남긴다.
     */
    private void postRelock() {
        long now = System.currentTimeMillis();
        if (now - relockAt < RELOCK_GAP_MS) return;
        relockAt = now;
        a.ui.removeCallbacks(relockBars);
        a.ui.post(relockBars);
        a.ui.postDelayed(relockBars, RELOCK_AGAIN_MS);
    }

    /** 예약된 재잠금 — 그 사이 일반 화면으로 돌아왔으면 아무것도 하지 않는다 */
    private void relockNow() {
        if (a.video == null || !a.video.videoUiActive()) {
            cancelRelock();
            return;
        }
        syncSystemBars();
    }

    /** 예약된 재잠금을 버린다 (일반 화면 복귀·시스템 바가 숨은 것을 확인했을 때) */
    private void cancelRelock() {
        a.ui.removeCallbacks(relockBars);
        relockAt = 0L;
    }

    /**
     * 상태바·내비게이션 바를 테마에 맞춰 다시 맞춘다 — 실제 일은 {@link #syncSystemBars()} 한 곳이 한다.
     * 이름은 예전 호출부(`BrowserBars`·`VideoControls.exitVideoMode`·`exitFullscreen`)를 위해 남겨 둔다(1.0.129).
     */
    void setLightNavBar() {
        syncSystemBars();
        layoutForInsets();
    }
}
