package com.hsh.mybrowser;

import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.GestureDetector;
import android.view.ScaleGestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebChromeClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.Locale;

/**
 * 영상 전체화면·몰입 모드, 화면비율·위치·확대 조절.
 *
 * <p><b>1.0.122 (사용자 제보 45578 — 유튜브 전체화면에서 시스템 바가 남고 앱 메뉴·제어창이 안 뜸):</b>
 * ① 전체화면 중에는 `ThemeHelper.setLightNavBar`가 시스템 바를 다시 띄우지 않는다(회전·폴드 → `applyTheme` →
 *   `systemBars().show()`가 원인이었다) ② `onResume`·`showCustomView`·`enterVideoMode`·`onScreenChanged` 뒤
 *   150ms·400ms에 시스템 바를 한 번 더 잠근다(`rehideBars`) ③ ⛶ 전체 페이지에서는 `topBar`·`bottomBar`의
 *   보임/숨김을 `FullscreenBar`가 전담하고, 여기서는 `fullPage()`가 아닐 때만 `GONE`으로 숨긴다
 *   ④ 제어창 터치 범위를 위쪽 **150dp**로 넓혔다(`Pure.TOUCH_TOP_DP`).
 *
 * <p><b>1.0.123 (사용자 요청 — 노란 네모 스크린샷 45583·45586·45589):</b> 제어창은 위쪽 **160dp** 안쪽이면서
 * **가로 18~78%**(`Pure.TOUCH_MID_FROM`~`TOUCH_MID_TO`, `Pure.inMiddleBand`)를 눌렀을 때만 뜬다 —
 * 유톺부 상단의 왼쪽 `YouTube` 로고·오른쪽 검색 아이콘을 누를 때 제어창이 끼어들지 않고,
 * 폴드 펼친 2열 화면처럼 영상이 왼쪽에 치우친 화면에서도 위쪽 띠가 다 들어온다.
 * `BrowserBars`의 루트 `dispatchTouchEvent`가 `ev.getX()`·`ev.getY()`·`getWidth()`를 넘긴다.
 *
 * <p><b>1.0.124 (사용자 제보·요청):</b> ① ⛶ 전체 페이지에서 유튜브 `⛶` 전체화면을 켰다가 줄이면 ⛶가 풀리고
 * 여백이 어그러지던 것 — `showCustomView`가 켜기 전 상태를 `returnToImmersive`에 기억하고
 * `exitFullscreen`이 `enterVideoMode()`로 되돌린다(아니면 `setLightNavBar`·`layoutForInsets`로 여백만 복구).
 * ② 제어창 2줄에 **화질 알약**(지금 해상도·고르기) — {@link VideoQuality}가 맡고 `showControls`가 글자를 맞춘다.
 *
 * <p><b>1.0.126 (사용자 요청):</b> 제어창 `나가기 ✕`이 진짜 전체화면(`customView != null`)에서 숨고 눌러도
 * 아무 일이 없었다(1.0.125까지는 `immersive`만 보고, 누르면 늘 `exitVideoMode()`였는데 진짜 전체화면에서는
 * `immersive`가 꺼져 있어 바로 return). 이제 **진짜 전체화면·⛶ 전체 페이지 모두에서 보이고**(`Pure.showExit`),
 * 누르면 뒤로 가기와 같은 {@link #onBack()} — 진짜 전체화면은 `exitFullscreen()`, ⛶는 `exitVideoMode()`.
 *
 * <p><b>1.0.128 (사용자 요청 — 녹화 45612):</b> 전체화면 진입이 화면만 크게 만들고 **영상에는 손대지 않는다**.
 * ① `enterVideoMode()`(⛶ 앱 전체 페이지)는 영상 크기·비율을 건드리지 않는다 ② `showCustomView()`·
 * `enterVideoMode()`는 저장해 둔 `aspectMode`(`꽉 채우기`·`4:3`·`16:9`·`늘리기`)를 자동으로 걸지 않고
 * **맞춤(0)에서 시작**한다({@link #resetAspectForEntry}). 저장값을 진입 때 그대로 걸어서 `aspect.js`가
 * `<video>`를 `100vw × 100vh`로 덮어 유튜브 상단 바와 겹치고 화면이 깨졌다. 비율은 제어창의 `비율` 버튼을
 * **직접 눌렀을 때만** 바뀐다({@link #setAspect} → {@link #applyAspect}) — 자동 적용 경로
 * <p><b>1.0.129 (사용자 요청 — 전체화면 시스템 바 오류의 구조 정리):</b> 시스템 바를 켜고 끄는 곳을
 * `ThemeHelper.syncSystemBars()` **하나**로 모았다. 예전에는 `hideBars`(여기)·`rehideBars`(여기)·
 * `PlaybackSpeed`·`ThemeHelper.setLightNavBar`가 각자 `insetsController.hide()/show()`를 불렀고,
 * 알림창을 내렸다 올리거나 폴드 펼침·테마 바꾸기 때 서로 덮어쓰며 바가 남았다. 이제 이 파일의 두 메서드도
 * 관문을 부르기만 하고, 전체화면인데 바가 보이면 insets 리스너·`onWindowFocusChanged`가 즉시 다시 잠근다.
 *
 * <p><b>1.0.130 (사용자 요청 — 묶음 업데이트):</b> ① `비율`·`배속` 알약도 화질처럼 **선택 목록**에서 한 번에 고른다
 * ({@link PillMenu} 하나를 셋이 같이 씀, 예전 순환 토글·길게 누르기 시스템 창은 없앰) ② 목록이 열려 있는 동안은
 * 3초 자동 숨김을 멈추고 닫히면 다시 센다({@link #holdListForList}·{@link #releaseListAfterList}) ③ 목록이 열려
 * 있으면 뒤로 가기가 전체화면·⛶를 닫지 않고 목록부터 닫는다({@link Pure#backStep}) ④ 유튜브 칩 줄
 * (`yt_bar.js`)을 없애면서 그 동안만 쓰던 `onVideoControlBar` 알림도 사라졌다.
 *
 * <p>이 파일이 시스템 바를 숨길 때 부르는 곳은 `enterImmersive()`(→ `hideBars()` → `a.theme.syncSystemBars()`)
 * 하나뿐이다 — 여기서 `WindowInsetsController`를 직접 만지지 말 것.
 */
final class VideoControls implements Feature {
    final MainActivity a;

    VideoControls(MainActivity a) {
        this.a = a;
        this.quality = new VideoQuality(a, this);
        this.levels = new FsLevels(a, this);
        this.lock = new FsLock(a, this);
        this.list = new PillMenu(a, this::holdListForList, this::releaseListAfterList);
    }

    /**
     * 제어창 위의 선택 목록 (1.0.130) — `비율`·`배속`·`화질` 알약이 모두 이 하나를 쓴다.
     * 한 번에 하나만 뜨고, 열려 있는 동안 제어창 3초 자동 숨김은 멈춘다.
     */
    final PillMenu list;

    /** 목록이 열려 있는 동안 true — 제어창 3초 숨김을 멈춘 상태 (뒤로 가기 판단에도 쓴다) */
    private boolean listHold = false;

    /**
     * 제어창 2줄의 화질 알약 (1.0.124, 사용자 요청 스크린샷 45572) — 지금 해상도 표시·고르기.
     * `MainActivity` 변경 0줄: 이 파일이 만들어 자기 제어창에 넣는다.
     */
    final VideoQuality quality;
    /** 제어창 동그란 🔊 소리·☀ 밝기 단추 (2.0.57) — 1줄 끝 또는 좁으면 아래 새 줄 */
    final FsLevels levels;
    /** 제어창 화면 잠금 열쇠 (2.0.58) — 1초 눌러 잠금·해제, 잠긴 동안 열쇠 말고 터치·뒤로 가기 막음 */
    final FsLock lock;
    /** 제어창 2줄 (−10초·배속·+10초·화질…) — 잠겼을 때 숨긴다 (2.0.58) */
    private LinearLayout row2;
    /** 제어창 셋째 줄 — `나가기 ✕` 혼자 (2.0.66). 소리·밝기 묶음이 새 줄로 갈 때는 이 줄 위에 끼운다 */
    private LinearLayout exitRow;
    /** 제어창 1줄 (비율·위치·회전·나가기) — 소리·밝기 단추를 끝에 붙일지 잴 때 (2.0.57) */
    private LinearLayout row1;

    TextView exitBtn;
    boolean immersive = false;
    /**
     * 유튜브 진짜 전체화면에 들어가기 전에 ⛶ 전체 페이지(몰입)로 보고 있었는가 (1.0.124 — 사용자 제보).
     * ⛶ 전체 페이지의 영상에서 유튜브 `⛶` 전체화면을 켰다가 줄이면, `showCustomView`가 먼저 `exitVideoMode()`로
     * ⛶를 풀어 버려 **전체 페이지로 돌아가지 못하고** `layoutForInsets()`도 안 불려 상태바가 `YouTube` 로고 위에
     * 겹치고 제어창이 먹통이 됐다. 켜기 전 상태를 기억해 두었다가 `exitFullscreen()`에서 `enterVideoMode()`로
     * 되돌린다 — 수동으로 `exitVideoMode()`를 부르는 곳은 이 값을 쓰지 않는다.
     */
    boolean returnToImmersive = false;
    /** ⛶ 전체 페이지에서 위쪽 주소창이 내려와 있는 높이(px) — 제어창을 그만큼 아래로 내려 겹치지 않게 한다 (FullscreenBar가 알려 줌) */
    int barShownPx = 0;
    /** 제어창의 기본 위쪽 여백 (px) — 두 줄 제어창이 주소창·상태바를 가리지 않을 만큼만 */
    static final int CONTROLS_TOP_DP = 44;

    /**
     * 전체화면 중 시스템 바를 다시 잠그는 간격 (ms) — 1.0.122 (제보 45578).
     * 안드로이드는 회전·폴드 펼침·앱 복귀 때 `hide()` 한 번 뒤에 상태바·태스크바를 한 박자 늦게 다시 띄우는
     * 기기가 있어, 150ms와 400ms에 한 번씩 더 숨긴다({@link #rehideBars}).
     */
    static final int REHIDE_MS = 150, REHIDE_AGAIN_MS = 400;

    FrameLayout fullscreen;

    View customView;
    LinearLayout fsControls;
    TextView aspectBtn;
    TextView posBtn;
    /** 10초 뒤로·앞으로 (video_seek.js). 영상 있을 때만 보임 */
    TextView seekBackBtn, seekFwdBtn;
    FrameLayout panLayer;
    boolean panning = false;
    float posX = 50f, posY = 50f, posZ = 1f;
    TextView zoomLabel;
    int aspectMode = 0;

    final Runnable hideControls = () -> {
        if (fsControls != null) {
            fsControls.animate().alpha(0f).setDuration(250).withEndAction(this::afterHideControls).start();
        }
    };

    /** 제어창이 다 사라졌을 때 (1.0.130: 유튜브 칩 줄이 없어져 알림은 하지 않는다) */
    private void afterHideControls() {
        if (fsControls != null && fsControls.getAlpha() == 0f) {
            fsControls.setVisibility(View.INVISIBLE);
        }
    }

    /**
     * 전체화면 영상 화면비율 (0 맞춤, 1 꽉 채우기, 2 4:3, 3 16:9, 4 늘리기)
     */
    static final String[] ASPECT_NAMES = {
            "맞춤 (원본 그대로)",
            "화면 꽉 채우기 (가장자리 잘림)",
            "4:3 (잘라서 맞춤)",
            "16:9 (잘라서 맞춤)",
            "늘려서 채우기 (모양 변형)"
    };
    static final String[] ASPECT_SHORT = {"맞춤", "꽉 채우기", "4:3", "16:9", "늘리기"};

    /**
     * 선택 목록에 쓰는 이름 (1.0.130) — 폴드 전면 344dp 카드(안쪽 약 240dp)에서도 한 줄에 들어가는 길이.
     * `ASPECT_NAMES`는 길어서 목록에서는 `…`로 잘리므로 짧은 꼬리를 붙여 뜻을 남긴다.
     */
    static final String[] ASPECT_LIST = {
            "맞춤 · 원본 그대로",
            "꽉 채우기 · 끝 잘림",
            "4:3 · 잘라 맞춤",
            "16:9 · 잘라 맞춤",
            "늘리기 · 모양 변형"
    };

    WebChromeClient.CustomViewCallback customCallback;

    @SuppressWarnings("deprecation")
    void enterImmersive() {
        hideBars();
        a.theme.layoutForInsets();
    }

    /**
     * 시스템 바 숨김을 조금 뒤에 두 번 더 건다 (1.0.122) — 진입·회전·복귀 직후 안드로이드가 한 박자 늦게
     * 다시 띄우는 상태바·태스크바를 덮는다. 그때 이미 전체화면이 아니면 아무것도 하지 않는다.
     * <b>1.0.129:</b> 이제 insets 리스너가 "전체화면인데 바가 보이면" 즉시 잠그므로 이 재확인은 안전망이다.
     * 실제 숨김은 여기서도 직접 하지 않고 `enterImmersive()` → `ThemeHelper.syncSystemBars()` 한 곳이 한다.
     */
    private void rehideBars() {
        a.ui.postDelayed(this::rehideNow, REHIDE_MS);
        a.ui.postDelayed(this::rehideNow, REHIDE_AGAIN_MS);
    }

    private void rehideNow() {
        if (videoUiActive()) enterImmersive();
    }

    /**
     * 시스템 바(상태바·내비게이션 바)를 숨긴다 — 실제 일은 `ThemeHelper.syncSystemBars()` 한 곳이 한다 (1.0.129).
     * 전체화면에 들어갈 때와, 전체 페이지에서 아래 창(AI·번역)을 닫아 시스템 바가 다시 내려온 뒤
     * (**Translate.restoreFullscreenBars**)에도 부른다 (1.0.108 — 실기기 제보 45521).
     * 화면 여백은 `ThemeHelper.layoutForInsets`가 insets를 보고 다시 잡는다.
     */
    void hideBars() {
        a.theme.syncSystemBars();
    }

    /**
     * 진짜 전체화면 영상 시작 (BrowserWebView.Chrome.onShowCustomView).
     * <b>1.0.117:</b> 들어갈 때 제어창을 저절로 띄우지 않는다(사용자 요청 — 화면 위쪽을 눌러야 뜸).
     * <b>1.0.128:</b> 저장해 둔 비율은 걸지 않고 **맞춤(0)에서 시작**한다({@link #resetAspectForEntry}) —
     * 진입은 영상을 덮지 않고 화면만 크게 만든다.
     */
    void showCustomView(View view, WebChromeClient.CustomViewCallback callback) {
        if (customView != null) {
            callback.onCustomViewHidden();
            return;
        }
        // 1.0.124: ⛶ 전체 페이지에서 올라온 전체화면이면, 줄였을 때 그 ⛶로 되돌아가게 기억한다.
        // (기억은 exitVideoMode() 앞에서 — 그 안에서 immersive·lifted가 꺼지므로 순서가 바뀌면 못 돌아간다)
        if (immersive) {
            returnToImmersive = true;
            exitVideoMode();
        }
        customView = view;
        customCallback = callback;
        fullscreen.addView(view, 0, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        fullscreen.setVisibility(View.VISIBLE);
        enterImmersive();
        rehideBars();            // 전체화면 진입 직후 다시 내려오는 시스템 바를 덮는다 (1.0.122)
        hideControlsQuietly();   // ⛶에서 올라온 제어창이 영상 위에 남지 않게 (1.0.117)
        resetAspectForEntry();   // 저장한 비율은 걷어 내고 맞춤에서 시작 — 영상은 그대로 (1.0.128)
        a.onVideoUiChanged(); // 진짜 전체화면 중에는 자동 스크롤 멈춤, 유튜브 영상 위 버튼 줄 숨김 등
    }

    // ------------------------------------------------------------------ 알림 (Feature)

    /** 주소가 바뀌면 ⛶ 버튼 보이기/숨기기 (홈 화면만 숨김) */
    @Override
    public void onUrlChanged(String url) {
        updateFab();
    }

    /**
     * 재생이 시작되면 전체 페이지 모드 제어창에 영상 버튼이 생기게.
     * <b>1.0.117:</b> 재생이 시작돼도 제어창을 저절로 띄우지 않는다 — 제어창이 이미 떠 있을 때만
     * 버튼(비율·위치·10초·배속)을 채운다(`updateFab` 안). 뜨는 길은 화면 위쪽 100dp 터치뿐이다.
     */
    @Override
    public void onMediaState(boolean playing) {
        updateFab();
    }

    /**
     * 앱으로 다시 돌아오면 전체화면이면 시스템 바를 다시 숨긴다 (1.0.122 — 제보 45578).
     * 다른 앱에 다녀오거나 화면을 껐다 켜면 안드로이드가 상태바·태스크바를 띄운 채로 돌려주는데,
     * 예전에는 그 바가 영상 위에 그대로 남았다.
     */
    @Override
    public void onResume() {
        if (!videoUiActive()) return;
        enterImmersive();
        rehideBars();
    }

    /** 인스타그램 등 SNS: 영상 옆 회색 '영상 확대' 버튼 (video_zoom.js) */
    @Override
    public String pageScript(String url) {
        return LinkRouter.isSnsHost(url) ? Js.VIDEO_ZOOM : "";
    }

    /**
     * 뒤로 가기 단계 = **화면 모드** ({@link BackOrder#SCREEN}, 1.0.130) — 열린 창·목록(다른 기능의 `PANEL`)이
     * 먼저 닫히고, 그다음에야 이 모드가 빠져나간다. 1.0.129까지는 features 목록 첫머리라 창보다 먼저 끼어들었다.
     */
    @Override
    public int backStage() {
        return BackOrder.SCREEN;
    }

    /**
     * 뒤로 가기: **열린 목록 → 진짜 전체화면 → ⛶ 전체 페이지** 순서 ({@link Pure#backStep}, 1.0.130).
     * 1.0.126부터 진짜 전체화면·⛶ 전체 페이지 모두에서 이 순서 하나로 나간다(뒤로 가기·`나가기 ✕` 공통).
     */
    @Override
    public boolean onBack() {
        // 2.0.58: 화면 잠금 중에는 뒤로 가기도 막는다 (사용자: "열쇠 빼고 모두 막음")
        if (lock.locked()) {
            a.toast("화면이 잠겨 있어요 · 열쇠를 1초 누르면 풀려요");
            showControls();
            return true;
        }
        switch (Pure.backStep(listOpen(), customView != null, immersive)) {
            case Pure.BACK_LIST:
                if (levels.isOpen()) {   // 2.0.57: 소리·밝기 막대가 떠 있으면 그것부터
                    levels.close(true);
                    return true;
                }
                list.close();          // 목록부터 닫는다 (전체화면·⛶는 그대로 — 3초 타이머는 닫힐 때 다시)
                return true;
            case Pure.BACK_FULLSCREEN:
                exitFullscreen();
                return true;
            case Pure.BACK_IMMERSIVE:
                if (lifted && returnToFullPageAfterZoom) stopVideoZoom();
                else exitVideoMode();
                return true;
            default:
                return false;
        }
    }

    void exitFullscreen() {
        if (customView == null) return;
        // 2.0.60: 잠금은 열쇠로 풀 때까지 유지 — 다만 영상 화면이 아예 없어지면(⛶로 안 돌아가면) 열쇠도 없으니 푼다
        if (!returnToImmersive) lock.unlock();
        fullscreen.removeView(customView);
        fullscreen.setVisibility(View.GONE);
        customView = null;
        a.onVideoUiChanged(); // 자동 스크롤 이어서, 유튜브 영상 위 버튼 줄 다시 등
        if (customCallback != null) customCallback.onCustomViewHidden();
        customCallback = null;
        stopPan();
        hideVideoControls();
        clearAspect();
        lock.wantOrientation(ActivityInfo.SCREEN_ORIENTATION_FULL_USER);   // 2.0.57 매니페스트 기본(fullUser)으로 · 2.0.60 잠긴 동안은 고정 유지
        // 1.0.124 (사용자 제보): ⛶ 전체 페이지에서 올라온 전체화면을 줄이면 그 ⛶로 돌아간다.
        // 예전에는 여기서 immersive가 꺼진 채로 끝나 ⛶가 풀렸고, layoutForInsets()도 안 불려
        // 상태바가 YouTube 로고 위에 겹쳤다. 두 길 모두 여백은 layoutForInsets()가 다시 잡는다.
        if (returnToImmersive) {
            returnToImmersive = false;
            enterVideoMode();                 // enterImmersive() + rehideBars()까지 다시 건다
        } else {
            // 전체화면 중 회전·폴드 변화(onScreenChanged)가 4개 막대를 GONE으로 숨겼으므로 반드시 복구한다
            a.topBar.setVisibility(View.VISIBLE);
            a.progress.setVisibility(View.INVISIBLE);
            a.divider.setVisibility(View.VISIBLE);
            a.bottomBar.setVisibility(View.VISIBLE);
            a.theme.setLightNavBar();
            a.theme.layoutForInsets();
        }
        if (!videoUiActive()) levels.resetBrightness();   // 2.0.57: 영상 화면을 완전히 나가면 앱 밝기를 폰 밝기로
        updateFab();
    }

    // ------------------------------------------------------------------ 영상 몰입 모드 (주소창·메뉴 숨김)

    boolean videoUiActive() {
        return customView != null || immersive;
    }

    /**
     * ⛶ 앱 전체 페이지 — <b>주소창·하단 메뉴·시스템 바만 숨겨 화면을 크게</b> 만든다 (1.0.99).
     *
     * <p><b>1.0.128 (사용자 요청):</b> 영상 크기·비율은 건드리지 않는다. 예전에는 진입할 때
     * `applySavedAspect()`가 저장해 둔 `꽉 채우기`를 저절로 걸어 `aspect.js`가 `<video>`를 화면 전체로
     * 덮었고, 유튜브 상단 바가 그 위에 떠 화면이 겹쳤다(녹화 45612). 지금은 제어창 글자만 `맞춤`으로
     * 맞추고(`resetAspectForEntry`) 페이지에는 아무 스크립트도 보내지 않는다 — 비율은 `비율` 버튼을
     * 직접 눌렀을 때만(`setAspect`) 바뀐다.
     */
    void enterVideoMode() {
        if (videoUiActive()) return;
        immersive = true;
        a.onVideoUiChanged(); // 유튜브 영상 위 버튼 줄 숨김 (제어창 2줄과 겹치지 않게) 등 — ⛶ 전체 페이지면 여기서 FullscreenBar가 막대를 맡는다
        a.progress.setVisibility(View.GONE);
        a.divider.setVisibility(View.GONE);
        // 1.0.122 (제보 45578): ⛶ 전체 페이지(immersive)에서는 topBar·bottomBar의 보임/숨김을
        // **FullscreenBar가 전담**한다(`enter`가 INVISIBLE + translationY로 숨은 채로 시작).
        // 예전에는 여기서 다시 GONE으로 만들어, FullscreenBar가 손가락으로 막대를 내려도
        // GONE이 남아 레이아웃에서 빠지고 화면에 그려지지 않았다(앱 메뉴가 안 내려오던 원인).
        // 진짜 전체화면 영상·영상 확대(lifted)는 FullscreenBar가 나서지 않으므로 여기서 숨긴다.
        if (!fullPage()) {
            a.topBar.setVisibility(View.GONE);
            a.bottomBar.setVisibility(View.GONE);
        }
        enterImmersive();
        rehideBars();            // 폴드·회전에서 다시 내려오는 시스템 바를 덮는다 (1.0.122)
        // 영상이 있는지 아직 모르면 비율·위치 조절은 숨기고 시작 (글 페이지에서 잠깐 보였다 사라지지 않게)
        if (!(customView != null || lifted || a.mediaPlaying)) {
            for (View b : videoOnlyButtons()) b.setVisibility(View.GONE);
        }
        // 1.0.117: 들어갈 때 제어창은 띄우지 않는다 — 화면 위쪽 150dp(1.0.122)를 눌렀을 때만 (사용자 요청)
        hideControlsQuietly();
        resetAspectForEntry();   // 저장한 비율은 걷어 내고 맞춤에서 시작 — 영상은 그대로 (1.0.128)
        updateFab();
    }

    void exitVideoMode() {
        if (!immersive) return;
        immersive = false;
        lifted = false;
        returnToFullPageAfterZoom = false;
        a.onVideoUiChanged(); // 영상 확대로 멈췄던 자동 스크롤 이어서, 유튜브 영상 위 버튼 줄 다시 등
        stopPan();
        hideVideoControls();
        clearAspect();
        a.topBar.setVisibility(View.VISIBLE);
        a.progress.setVisibility(View.INVISIBLE);
        a.divider.setVisibility(View.VISIBLE);
        a.bottomBar.setVisibility(View.VISIBLE);
        lock.wantOrientation(ActivityInfo.SCREEN_ORIENTATION_FULL_USER);   // 2.0.57 매니페스트 기본(fullUser)으로 · 2.0.60 잠긴 동안은 고정 유지
        a.theme.setLightNavBar();
        if (!videoUiActive()) levels.resetBrightness();   // 2.0.57: 영상 화면을 완전히 나가면 앱 밝기를 폰 밝기로
        updateFab();
    }

    /** 제어창을 띄운다 — 1.0.117부터 진입 때는 부르지 않는다 (위쪽 터치·버튼을 눌렀을 때만) */
    void showVideoControls() {
        showControls();
    }

    /**
     * 전체화면에 들어갈 때 영상 모양을 <b>맞춤(0)</b> 으로 되돌려 놓고 시작한다 (1.0.128 — 사용자 요청).
     * `showCustomView`(유튜브 `⛶` 전체화면)·`enterVideoMode`(⛶ 앱 전체 페이지)가 부른다.
     *
     * <p><b>왜 없앴나:</b> 1.0.117~1.0.127은 진입할 때 저장해 둔 비율·위치(`Prefs.ASPECT`·`posX·posZ`)를
     * `applySavedAspect()`로 저절로 걸었다. 한 번 `꽉 채우기`를 골라 두면 ⛶·유튜브 전체화면에 들어갈 때마다
     * `aspect.js`가 `<video>`를 `100vw × 100vh`로 늘려 유튜브 상단 바(`▶ YouTube 🔍 ⋮`) 위까지 덮어 화면이
     * 겹치고 깨졌다(사용자 녹화 45612). 이제 **진입은 화면(막대·시스템 바)만 크게 만들고 영상에는 손대지 않는다** —
     * 비율·위치는 제어창에서 `비율`·`위치 조절`을 직접 눌렀을 때만 바뀐다({@link #setAspect} → {@link #applyAspect}).
     *
     * <p>저장값(`Prefs.ASPECT`)은 지우지 않는다. 제어창 글자만 `맞춤`으로 맞추고, 사용자가 `비율`을 누르면
     * 그때 `맞춤` 다음 값부터 골라 이 화면에 걸린다(`setAspect`가 그 값을 다시 저장). 페이지에 보내는 스크립트가
     * 없으므로 이 메서드는 영상을 덮지 않는다.
     */
    void resetAspectForEntry() {
        aspectMode = Pure.ENTRY_ASPECT;
        posX = 50f;
        posY = 50f;
        posZ = 1f;
        if (aspectBtn != null) aspectBtn.setText("비율: " + ASPECT_SHORT[aspectMode]);
        if (posBtn != null && !panning) posBtn.setText("위치 조절");
    }

    // ------------------------------------------------------------------ 영상이 있는지

    interface VideoAnswer {
        void on(boolean has);
    }

    /** 영상이 있는지: 재생 중·영상 확대·진짜 전체화면이면 바로 true, 아니면 화면에 보이는 video가 있는지 페이지에 물음 */
    void withVideo(VideoAnswer cb) {
        if (customView != null || lifted || a.mediaPlaying) {
            cb.on(true);
            return;
        }
        a.web.evaluateJavascript(Js.HAS_VIDEO, v -> cb.on("true".equals(v)));
    }

    /** 영상이 있을 때만 보이는 제어창 버튼: 비율·위치 조절·10초 뒤로·재생 속도·10초 앞으로 */
    View[] videoOnlyButtons() {
        return new View[]{aspectBtn, posBtn, seekBackBtn, a.speed.pill, seekFwdBtn, quality.pill};
    }

    /**
     * 제어창의 비율·위치 조절·10초 넘기기·재생 속도는 영상이 있을 때만 (뉴스·블로그 같은 글 페이지에서는 회전·나가기만).
     * 제어창이 뜰 때마다 다시 확인 → 나중에 영상이 재생되면 버튼이 생김. 위치 조절 중에 영상이 없어지면 끝냄.
     */
    void updateVideoButtons() {
        if (aspectBtn == null) return;
        withVideo(has -> {
            int vis = has ? View.VISIBLE : View.GONE;
            for (View b : videoOnlyButtons()) if (b != null) b.setVisibility(vis);
            if (!has && panning) stopPan();
        });
    }

    void hideVideoControls() {
        a.ui.removeCallbacks(hideControls);
        list.closeQuietly();          // 열려 있던 목록도 함께 (다시 띄우지 않는다 — 1.0.130)
        levels.closeQuietly();        // 소리·밝기 막대도 (2.0.57)
        fsControls.animate().cancel();
        fsControls.setVisibility(View.GONE);
    }

    /**
     * 제어창을 알리지 않고 조용히 숨긴다 (1.0.117) — ⛶ 전체 페이지에서 영상이 전체화면으로 올라갈 때
     * 떠 있던 제어창이 영상 위에 남지 않게, 진입하면서 정리한다(열려 있던 목록도 함께 닫는다).
     */
    private void hideControlsQuietly() {
        if (fsControls == null) return;
        a.ui.removeCallbacks(hideControls);
        list.closeQuietly();          // 열려 있던 목록도 조용히 (1.0.130)
        levels.closeQuietly();        // 소리·밝기 막대도 (2.0.57)
        fsControls.animate().cancel();
        fsControls.setVisibility(View.GONE);
        fsControls.setAlpha(1f);
    }

    /** 인스타그램 등에서 영상 옆 회색 확대 버튼으로 영상을 들어 올린 상태 (video_zoom.js) */
    boolean lifted = false;
    /** ⛶ 전체 페이지에서 영상 확대 버튼으로 들어온 경우 — 확대 종료 시 ⛶ 전체 페이지로 복귀 */
    boolean returnToFullPageAfterZoom = false;

    void startVideoZoom() {
        boolean wasFullPage = fullPage();
        if (wasFullPage) returnToFullPageAfterZoom = true;
        lifted = true;
        a.onVideoUiChanged(); // 영상 확대 중에는 자동 스크롤 멈춤 · FullscreenBar 해제
        if (videoUiActive()) {
            // ⛶ 전체 페이지에서 넘어온 경우 FullscreenBar.leave()가 다시 보이게 한 막대를 확실히 숨긴다
            a.topBar.setVisibility(View.GONE);
            a.progress.setVisibility(View.GONE);
            a.divider.setVisibility(View.GONE);
            a.bottomBar.setVisibility(View.GONE);
            enterImmersive();
            rehideBars();
            showVideoControls();
        } else {
            enterVideoMode();
        }
    }

    void stopVideoZoom() {
        if (!lifted) return;
        boolean restoreFullPage = returnToFullPageAfterZoom;
        returnToFullPageAfterZoom = false;
        // 2.0.60: ⛶ 전체 페이지로 돌아가면 잠금 유지, 일반 화면으로 나가면(영상 화면 없음) 푼다
        if (!(restoreFullPage && immersive)) lock.unlock();
        if (restoreFullPage && immersive) {
            lifted = false;
            stopPan();
            hideVideoControls();
            clearAspect();
            lock.wantOrientation(ActivityInfo.SCREEN_ORIENTATION_FULL_USER);   // 2.0.57 매니페스트 기본(fullUser)으로 · 2.0.60 잠긴 동안은 고정 유지
            a.onVideoUiChanged(); // FullscreenBar 다시 연결
            enterImmersive();
            rehideBars();
            updateFab();
        } else {
            exitVideoMode();
        }
    }

    /**
     * 화면을 누르면 제어창을 띄울지 — 판단은 {@link Pure#touchShowsControls} 한 곳 (1.0.117, 수정 1.0.123).
     *
     * <p>진짜 전체화면·영상 확대·⛶ 전체 페이지의 영상 재생 중에 <b>화면 위쪽 160dp</b>이면서
     * <b>가로 18~78%</b>를 눌렀을 때만 true — 유톺부 왼쪽 `YouTube` 로고·오른쪽 검색 아이콘을 누를 때
     * 제어창이 끼어들지 않게(1.0.123, 사용자 스크린샷 45583·45586·45589).
     * 들어갈 때(1.0.117부터)는 제어창을 저절로 띄우지 않으므로 이 길이 유일한 입구다(버튼을 누르면 3초를 다시 셈).
     * ⛶ 전체 페이지에서 영상이 재생 중이 아니면 위쪽을 눌러도 뜨지 않는다 — 그때는 FullscreenBar가
     * 페이지를 위로 스크롤한 제스처로만 막대를 내려 준다(1.0.99 그대로).
     */
    boolean touchShowsControls(float x, float y, int widthPx) {
        // 2.0.58: 잠겼으면 영상이 멈춰 있어도 상단부 터치로 제어창(열쇠)을 띄운다 — 풀 길이 늘 있어야 한다
        if (lock.locked()) return Pure.touchShowsControls(true, true, x, y, widthPx, a.dp(Pure.TOUCH_TOP_DP));
        // 인스타그램 ⛶ 전체 페이지에서는 전용 확대 버튼(video_zoom.js)을 쓰므로 상단 영상 제어창을 띄우지 않는다
        if (LinkRouter.isInstagram(a.currentUrl) && customView == null && !lifted) return false;
        return Pure.touchShowsControls(videoUiActive(), customView != null || lifted || a.mediaPlaying,
                x, y, widthPx, a.dp(Pure.TOUCH_TOP_DP));
    }

    /** ⛶ 전체 페이지 모드인지 (진짜 전체화면 영상·영상 확대는 아님) — FullscreenBar.Pure.active와 같은 규칙 */
    boolean fullPage() {
        return immersive && customView == null && !lifted;
    }

    /**
     * 폴드 펼치기·접기, 화면 회전 (1.0.117 — 사용자 제보).
     *
     * <p>폴드8 전면 화면에서 ⛶·진짜 전체화면으로 영상을 보다가 <b>폴드를 펴면</b> 안드로이드가 시스템 바
     * (상단 정보·내비게이션 바)를 다시 띄우고, 진짜 전체화면에서는 앱의 상단 막대·하단 7칸까지 다시 보였다.
     * 화면을 다시 만들지 않으므로(configChanges) 숨김을 직접 다시 걸어야 한다:
     * ① `enterImmersive()`를 바로, ② 폴드가 펴진 직후 시스템 바가 한 번 더 올라오는 기기가 있어
     * 150ms·400ms 뒤 한 번씩 더(`rehideBars`, 1.0.122에서 400ms 추가).
     * ③ 진짜 전체화면 영상·영상 확대는 앱 막대 4개를 GONE으로 다시 잠근다. ⛶ 전체 페이지는 FullscreenBar가
     * 막대를 화면 위 층으로 옮겨 스스로 숨기므로 여기서 GONE으로 만들지 않는다(그러면 막대가 되돌아오지 않는다).
     * 막대 높이가 바뀐 숨김 거리는 FullscreenBar.onScreenChanged → remeasure가 다시 잰다.
     */
    @Override
    public void onScreenChanged() {
        if (!videoUiActive()) return;
        enterImmersive();
        rehideBars();   // 폴드가 펴진 직후·회전 직후 한 박자 늦게 올라오는 시스템 바를 150ms·400ms에 덮는다 (1.0.122)
        if (customView != null || lifted) {
            a.topBar.setVisibility(View.GONE);
            a.progress.setVisibility(View.GONE);
            a.divider.setVisibility(View.GONE);
            a.bottomBar.setVisibility(View.GONE);
        }
    }

    /**
     * 주소창 옆 ⛶ 버튼: 전체 페이지가 아니면 들어가고, 들어가 있으면 **나간다** (1.0.99).
     * 예전에는 이 버튼이 전체 페이지 중에 GONE이라 나갈 곳이 뒤로 가기·나가기 ✕ 필뿐이었다.
     */
    void toggleVideoMode() {
        if (customView != null) return;   // 진짜 전체화면 영상 중에는 이 버튼이 보이지 않는다 (나가기 ✕·뒤로 가기)
        if (immersive) exitVideoMode();
        else enterVideoMode();
    }

    void updateFab() {
        if (a.fsFab == null) return;
        // 모든 화면에서 보여 줌 (홈 포함 — 1.0.80 시안의 상단 바). 주소창을 누른 동안만 접힌다.
        // 1.0.99: ⛶ 전체 페이지 중에도 그대로 보인다 — 상단 주소창이 내려왔을 때 이 버튼 하나로 바로 나갈 수 있게.
        a.fsFab.setVisibility(!a.urlBar.hasFocus() ? View.VISIBLE : View.GONE);
        // 지금 전체 페이지로 보는 중이면 강조색 + '전체화면 해제' (누르면 나간다)
        a.fsFab.setContentDescription(immersive ? "전체화면 해제" : "전체화면으로 보기");
        a.fsFab.setColorFilter(immersive ? a.accent() : a.color(R.color.on_surface_variant));
        // 전체 페이지 모드 중 영상이 재생되기 시작하면(onMediaState) 비율·위치 조절 버튼을 보이게
        if (videoUiActive() && fsControls != null && fsControls.getVisibility() == View.VISIBLE) updateVideoButtons();
    }

    // ------------------------------------------------------------------ 화면 구성

    /**
     * 웹 화면 위에 올라가는 두 층을 만든다: ① 진짜 전체화면 영상(fullscreen) ② 조절 버튼 층(overlay).
     * overlay 를 돌려줌 (MainActivity.overlay).
     */
    FrameLayout buildLayers(FrameLayout root) {
        // 2.0.54 — 전체화면 영상 틀도 백그라운드 재생 중엔 '아직 보이는 중'으로 알린다 (BgWebView와 같은 원리).
        //   진짜 전체화면은 웹뷰가 아니라 이 틀 안의 전체화면 창(customView)이 영상을 그린다. 앱을 나가면 그 창이
        //   '안 보임'을 받아 웹 엔진이 영상을 멈췄다 — 일반 화면에서 나가면 계속, 전체화면에서 나가면 멈춤(사용자 제보).
        //   백그라운드 재생이 켜져 있고 소리가 날 때만 속이므로, 그 밖에는 원래대로 멈춘다.
        fullscreen = new FrameLayout(a) {
            @Override
            public void dispatchWindowVisibilityChanged(int visibility) {
                if (visibility != View.VISIBLE && a.bgPlayOn && a.bgAudible()) {
                    super.dispatchWindowVisibilityChanged(View.VISIBLE);
                    return;
                }
                super.dispatchWindowVisibilityChanged(visibility);
            }
        };
        fullscreen.setBackgroundColor(Color.BLACK);
        fullscreen.setVisibility(View.GONE);
        root.addView(fullscreen, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        FrameLayout overlay = new FrameLayout(a);
        a.overlay = overlay;
        root.addView(overlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // 제어창: 상단 가운데에 두 줄 (유튜브 뒤로가기·검색·메뉴 사이 아래).
        // 폴드 접은 화면(폭 약 360dp)에서 넘치지 않게 나눔:
        //   1줄 = 비율 · 위치 조절 · 회전 · 나가기
        //   2줄 = −10초 · 1× · +10초 (영상 있을 때만) · 자동 넘김 (쇼츠만)
        fsControls = new LinearLayout(a);
        fsControls.setOrientation(LinearLayout.VERTICAL);
        fsControls.setGravity(Gravity.CENTER_HORIZONTAL);
        aspectBtn = pill("비율: 맞춤");
        // 1.0.130: 누르면 **선택 목록**이 내려온다 (예전에는 누를 때마다 다음 비율로 순환, 길게 누르면 시스템 창)
        aspectBtn.setOnClickListener(v -> openAspectList());
        posBtn = pill("위치 조절");
        posBtn.setOnClickListener(v -> {
            if (panning) stopPan();
            else if (Pure.posBlocked(a.avSync.current())) a.toast(Pure.POS_BLOCKED_MSG);   // 2.0.78: 영상 늦추기 중엔 막음
            else startPan();
        });
        TextView rotateBtn = pill("회전");
        rotateBtn.setOnClickListener(v -> {
            rotateScreen();
            showControls();
        });
        exitBtn = pill("나가기 ✕");
        // 1.0.126 (사용자 요청): 뒤로 가기와 같은 순서(onBack)로 나간다 — 진짜 전체화면(유튜브 ⛶ 전체화면)이면
        // 그 전체화면을 exitFullscreen()으로 닫고(⛶에서 올라왔으면 그 ⛶로 복귀), ⛶ 전체 페이지면 exitVideoMode().
        // 예전에는 늘 exitVideoMode()라 진짜 전체화면에서는 `if (!immersive) return;`에 걸려 아무 일도 없었다.
        exitBtn.setOnClickListener(v -> onBack());
        seekBackBtn = pill("−10초");
        seekBackBtn.setOnClickListener(v -> seek(-10));
        seekFwdBtn = pill("+10초");
        seekFwdBtn.setOnClickListener(v -> seek(10));
        // 줄마다 WRAP_CONTENT를 꼭 지정할 것: 세로 LinearLayout의 기본값은 MATCH_PARENT라
        // 1줄이 2줄 폭에 맞춰 강제로 줄어들어 맨 끝 '나가기'가 0폭으로 사라졌음 (#66까지)
        // 2.0.66: `나가기 ✕`는 1줄에서 빼 맨 아래 셋째 줄에 혼자 (사용자 — 다른 단추 사이에 끼어 잘못 누르기 쉬웠다)
        row1 = row(aspectBtn, posBtn, rotateBtn);
        fsControls.addView(row1, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        levels.build(lock.build());   // 2.0.57: 자리는 제어창이 뜰 때 levels.place가 정한다 (폭에 따라 1줄 끝 / 새 줄) · 2.0.58: 끝에 잠금 열쇠
        // 2줄 끝에 화질 알약(1.0.124) — 지금 해상도(1080p)나 '자동'처럼 5자 이하만 써서 폴드 전면 344dp에도 들어간다
        row2 = row(seekBackBtn, a.speed.buildPill(), seekFwdBtn, a.yt.buildPill(), quality.build());
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.leftMargin = a.dp(3);
        subLp.rightMargin = a.dp(3);
        // 2.0.61: 화질 필터 알약 (사용자 요청 — 제어창에서도 고르기)
        LinearLayout.LayoutParams fltLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fltLp.leftMargin = a.dp(3);
        fltLp.rightMargin = a.dp(3);
        row2.addView(a.videoFilter.buildPill(), fltLp);
        // 2.0.65: 색감 조절 알약 — 필터 옆 (사용자 요청)
        LinearLayout.LayoutParams fxLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fxLp.leftMargin = a.dp(3);
        fxLp.rightMargin = a.dp(3);
        row2.addView(a.videoFx.buildPill(), fxLp);
        // 2.0.75: 음장 효과 알약 — 색감 옆 (음장을 빼면 이 세 줄만 지움)
        LinearLayout.LayoutParams sfxLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sfxLp.setMargins(a.dp(3), 0, a.dp(3), 0);
        row2.addView(a.soundFx.buildPill(), sfxLp);
        row2.addView(a.extensions.buildFsPill(), subLp);
        LinearLayout.LayoutParams r2 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        r2.topMargin = a.dp(6);
        fsControls.addView(row2, r2);
        exitRow = row(exitBtn);
        LinearLayout.LayoutParams r3 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        r3.topMargin = a.dp(6);
        fsControls.addView(exitRow, r3);   // 2.0.66: 셋째 줄 = 나가기 혼자
        seekBackBtn.setVisibility(View.GONE);
        seekFwdBtn.setVisibility(View.GONE);
        fsControls.setVisibility(View.GONE);

        buildPanLayer();
        FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        cl.topMargin = a.dp(CONTROLS_TOP_DP);
        overlay.addView(fsControls, cl);
        return overlay;
    }

    /** 제어창 한 줄 (버튼 사이 6dp) */
    private LinearLayout row(View... items) {
        LinearLayout r = new LinearLayout(a);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        for (View it : items) {
            LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            pl.leftMargin = a.dp(3);
            pl.rightMargin = a.dp(3);
            r.addView(it, pl);
        }
        return r;
    }

    /** 화면의 영상을 초만큼 앞(+)·뒤(−)로 (video_seek.js, 0~길이 안으로) */
    void seek(int sec) {
        a.web.evaluateJavascript(Js.VIDEO_SEEK + "__mybSeek(" + sec + ")", null);
        showControls();
    }

    // ------------------------------------------------------------------ 전체화면 영상 조절

    TextView pill(String text) {
        TextView t = new TextView(a);
        t.setText(text);
        t.setTextColor(Color.WHITE);
        // 휴대폰 글자 크기를 크게 해 둬도 제어창이 화면 밖으로 넘치지 않게 최대 1.15배까지만 따름
        float fs = Math.min(a.getResources().getConfiguration().fontScale, 1.15f);
        t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13 * fs);
        t.setSingleLine(true); // 좁아져도 글자가 겹쳐 그려지지 않게 한 줄로
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(a.dp(12), a.dp(8), a.dp(12), a.dp(8));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0x99000000);
        bg.setStroke(a.dp(1), 0x66FFFFFF);
        bg.setCornerRadius(a.dp(20));
        t.setBackground(bg);
        return t;
    }

    /**
     * ⛶ 전체 페이지에서 위쪽 주소창이 내려와 있는 높이(px)를 알려 준다 — 제어창(비율·위치·회전·나가기 ✕)이
     * 주소창과 겹치지 않게 그만큼 아래로 내린다. 0이면 기본 높이(44dp)로 되돌린다.
     * (FullscreenBar가 보임/숨김·화면 크기 변화 때 부른다. 이 파일은 FullscreenBar를 직접 부르지 않는다.)
     */
    void setBarShownInFullscreen(int px) {
        barShownPx = Math.max(0, px);
        applyControlsOffset();
    }

    /** 제어창 위쪽 여백 = 기본 44dp + 내려와 있는 주소창 높이 (겹침 0) */
    private void applyControlsOffset() {
        if (fsControls == null) return;
        ViewGroup.LayoutParams lp = fsControls.getLayoutParams();
        if (!(lp instanceof FrameLayout.LayoutParams)) return;
        FrameLayout.LayoutParams fl = (FrameLayout.LayoutParams) lp;
        int want = a.dp(CONTROLS_TOP_DP) + barShownPx;
        if (fl.topMargin == want) return;
        fl.topMargin = want;
        fsControls.setLayoutParams(fl);
    }

    void showControls() {
        if (fsControls == null || !videoUiActive()) return;
        refreshControlLabels();
        quality.refresh();          // 화질 알약 글자 = 지금 실제 해상도 (1.0.124)
        a.extensions.refreshFsPill();
        applyControlsOffset();
        a.yt.updateShortsButtons();
        updateVideoButtons();
        // 2.0.58: 잠겼으면 두 줄을 숨기고 열쇠 하나만 (열쇠 말고는 눌리지 않게)
        boolean lk = lock.locked();
        row1.setVisibility(lk ? View.GONE : View.VISIBLE);
        row2.setVisibility(lk ? View.GONE : View.VISIBLE);
        // 나가기가 없는 화면(Pure.showExit 거짓)이면 빈 줄 여백도 남기지 않게 줄째 숨김
        exitRow.setVisibility(lk || exitBtn.getVisibility() != View.VISIBLE ? View.GONE : View.VISIBLE);
        levels.place(row1, fsControls, lk, exitRow);   // 2.0.57: 🔊·☀(·🔒) — 1줄 끝에 들어가면 그 자리, 아니면 아래 새 줄
        fsControls.animate().cancel();
        fsControls.setVisibility(View.VISIBLE);
        fsControls.setAlpha(1f);
        a.ui.removeCallbacks(hideControls);
        // 2.0.57: 소리·밝기 막대가 떠 있는 동안(listHold)은 다른 알약을 눌러도 3초 숨김을 걸지 않는다 — 막대가 닫힐 때 다시 센다
        if (!panning && !listHold) a.ui.postDelayed(hideControls, 3000);
    }

    /** 제어창 글자·버튼 상태를 지금 상태에 맞춘다 (1.0.117 — `showControls` 안으로 옮겨 위쪽 터치로 띄울 때도 맞게) */
    private void refreshControlLabels() {
        if (aspectBtn == null) return;
        aspectBtn.setText("비율: " + ASPECT_SHORT[aspectMode]);
        a.speed.updatePill();
        // 1.0.126: 진짜 전체화면(customView != null)에서도 보인다 — 1.0.125까지는 immersive(⛶ 전체 페이지)만 봐서
        // 유튜브 ⛶ 전체화면에서는 이 버튼이 숨었고, 나갈 길이 뒤로 가기와 (막대를 끌어 내린) ⛶뿐이었다.
        exitBtn.setVisibility(Pure.showExit(customView != null, immersive) ? View.VISIBLE : View.GONE);
        if (exitRow != null && !lock.locked()) exitRow.setVisibility(exitBtn.getVisibility());   // 2.0.66 셋째 줄째
    }

    void setAspect(int mode) {
        aspectMode = mode;
        a.prefs.edit().putInt(Prefs.ASPECT, mode).apply();
        aspectBtn.setText("비율: " + ASPECT_SHORT[mode]);
        applyAspect(mode);
    }

    /** 안드로이드 없이 확인하는 판단들 (`tests/VideoControlsCheck.java`) */
    static final class Pure {
        private Pure() {
        }

        /**
         * 전체화면에 들어갈 때 시작하는 비율 = <b>맞춤(0)</b> (1.0.128 — 사용자 요청).
         *
         * <p>저장해 둔 비율(`꽉 채우기`·`4:3`·`16:9`·`늘리기`)은 진입 때 걸지 않는다. 예전(1.0.117~1.0.127)에는
         * 진입할 때 저장값을 `applySavedAspect()`로 조용히 걸었는데, `꽉 채우기`가 걸리면 `aspect.js`가
         * `<video>`를 화면 전체로 덮어 유튜브 상단 바가 그 위에 떠 화면이 겹치고 깨졌다(사용자 녹화 45612).
         * 진입은 **화면만 크게**(`enterVideoMode`는 막대·시스템 바만 숨김) 하고, 영상 모양은 제어창의
         * `비율` 버튼을 직접 눌렀을 때만(`setAspect` → `applyAspect`) 바뀐다.
         *
         * <p>1.0.116의 자동 적용 범위(진짜 전체화면·영상 확대·유튜브 영상 페이지)는 이 값이 생기면서
         * 쓰이지 않는다 — 자동으로 거는 곳 자체가 없어졌다(자동 판단 `autoAspectOk`는 1.0.128에서 삭제).
         */
        static final int ENTRY_ASPECT = 0;

        /**
         * 싱크 조절이 영상을 늦추는 중(음수)이면 위치 조절을 막는다 (2.0.78, 사용자 요청) — 늦춘 프레임을 그리는
         * 캔버스가 영상 자리를 따라가는데, 위치 조절(끌기·확대)과 겹치면 오작동. 소리 늦추기(+)·0은 화면에 아무것도
         * 안 올리므로 그대로 쓸 수 있다.
         */
        static boolean posBlocked(int syncMs) {
            return syncMs < 0;
        }

        /** 위치가 기본(가운데·1배)인지 */
        static boolean posDefault(float x, float y, float z) {
            return Math.abs(x - 50f) < 0.01f && Math.abs(y - 50f) < 0.01f && Math.abs(z - 1f) < 0.01f;
        }

        static final String POS_BLOCKED_MSG = "싱크 조절 중에는 위치 조절을 할 수 없어요";

        /**
         * 제어창을 띄우는 터치 범위 — 화면 맨 위부터 이만큼 안쪽 (dp).
         * 1.0.117은 100dp, 1.0.122는 150dp였고, 1.0.123은 110dp로 줄였다가 사용자가 노란 네모로 표시한
         * 스크린샷(45583·45586·45589)을 보고 **160dp**로 맞췄다 — 유톺부 상단 툴바(로고·검색)는 가로 범위가 막고,
         * 세로는 영상 위쪽 띠 전체가 들어오게.
         */
        static final int TOUCH_TOP_DP = 160;

        /**
         * 제어창이 뜨는 가로 범위 — 화면 폭의 왼쪽 18%부터 78%까지 (1.0.123, 사용자 스크린샷).
         * 폴드 펼친 2열 화면에서는 영상이 왼쪽으로 치우쳐 있어 가운데 40%(0.30~0.70)는 너무 좁고 오른쪽으로 치우쳤다.
         * 왼쪽은 유톺부 `YouTube` 로고, 오른쪽은 검색·설정 아이콘을 비껴 가는 폭.
         */
        static final float TOUCH_MID_FROM = 0.18f, TOUCH_MID_TO = 0.78f;

        /**
         * 누른 자리가 화면 가로 `TOUCH_MID_FROM`와 `TOUCH_MID_TO` 사이인가 — 유톺부 상단의 왼쪽 로고·오른쪽
         * 검색 아이콘과 섞이지 않게 (1.0.123, 사용자 요청).
         * 아직 폭을 못 쟀으면(`widthPx <= 0`) 가로 제한을 두지 않는다(터치를 통째로 잃지 않게).
         */
        static boolean inMiddleBand(float x, int widthPx) {
            if (widthPx <= 0) return true;
            return x >= widthPx * TOUCH_MID_FROM && x <= widthPx * TOUCH_MID_TO;
        }

        /**
         * 화면을 눌렀을 때 제어창(비율·위치·회전·배속·나가기 ✕)을 띄울지 (1.0.117 — 사용자 요청).
         *
         * <p>영상 화면이 켜져 있고(`active` = ⛶ 전체 페이지·진짜 전체화면·영상 확대), 그 화면에 영상이 있고
         * (`hasVideo` = 진짜 전체화면·영상 확대·재생 중), 누른 자리가 <b>위쪽 `TOUCH_TOP_DP`(160dp) 안</b>이면서
         * <b>가로 18~78%</b> 안일 때만 true.
         * <ul>
         *   <li>진입할 때는 저절로 띄우지 않는다 — 사용자가 화면 위쪽을 눌렀을 때만 뜨고 3초 뒤 사라진다.</li>
         *   <li>1.0.117은 100dp, 1.0.122는 150dp였다 → 1.0.123은 160dp + 가로 18~78%로 정했다
         *       (유톺부 상단 로고·검색 아이콘 오터치 — 사용자 스크린샷 45583·45586·45589).</li>
         *   <li>⛶ 전체 페이지에서 영상이 재생 중이 아니면 false — 글 페이지에서 위쪽을 눌러도 뜨지 않는다
         *       (그때의 막대는 FullscreenBar가 스크롤 제스처로만 내려 준다, 1.0.99).</li>
         * </ul>
         */
        static boolean touchShowsControls(boolean active, boolean hasVideo, float x, float y, int widthPx,
                                          int topDpPx) {
            return active && hasVideo && y < Math.max(1, topDpPx) && inMiddleBand(x, widthPx);
        }

        /**
         * 제어창 오른쪽 끝 `나가기 ✕`를 보일지 (1.0.126 — 사용자 요청).
         *
         * <p>{@code fullscreen} = 진짜 전체화면(`customView != null`, 유튜브 `⛶` 전체화면),
         * {@code immersive} = ⛶ 전체 페이지. **둘 중 하나라도 켜져 있으면** 보인다 — 화면에 영상이 주인공인
         * 두 모드 모두에서 나갈 버튼이 있어야 한다.
         * 1.0.125까지는 `immersive`만 봐서, 유튜브 전체화면에서는 버튼이 사라져 나갈 길이 뒤로 가기와
         * (막대를 끌어 내린) ⛶뿐이었다. 보이는 조건은 {@code videoUiActive()}(전체화면 또는 ⛶)와 같은 값이다.
         */
        static boolean showExit(boolean fullscreen, boolean immersive) {
            return fullscreen || immersive;
        }

        /** 뒤로 가기 결과: 처리할 것이 없음 */
        static final int BACK_NONE = 0;
        /** 열린 목록을 먼저 닫는다 */
        static final int BACK_LIST = 1;
        /** 진짜 전체화면(유튜브 ⛶ 전체화면)을 닫는다 */
        static final int BACK_FULLSCREEN = 2;
        /** ⛶ 전체 페이지를 나간다 */
        static final int BACK_IMMERSIVE = 3;

        /**
         * 뒤로 가기 한 번에 무엇을 할지 (1.0.130 — 사용자 요청).
         * <ol>
         *   <li><b>열린 목록</b> — 제어창의 비율·배속·화질 목록이 떠 있으면 그것부터 닫는다. 예전에는
         *       목록이 떠 있어도 전체화면·⛶가 먼저 끼어들어, 목록을 닫으려던 뒤로 가기가 화면 모드를 껐다.</li>
         *   <li><b>진짜 전체화면</b> → {@code exitFullscreen()}</li>
         *   <li><b>⛶ 전체 페이지</b> → {@code exitVideoMode()}</li>
         * </ol>
         * 셋 다 아니면 {@link #BACK_NONE} — 주소창·웹 뒤로 가기·종료로 넘어간다(MainActivity.handleBack).
         */
        static int backStep(boolean listOpen, boolean fullscreen, boolean immersive) {
            if (listOpen) return BACK_LIST;
            if (fullscreen) return BACK_FULLSCREEN;
            if (immersive) return BACK_IMMERSIVE;
            return BACK_NONE;
        }
    }

    /** 앱이 끝날 때 열려 있던 목록을 정리 (창이 남아 터지는 것 방지) */
    @Override
    public void onDestroy() {
        a.ui.removeCallbacks(hideControls);
        list.closeQuietly();
    }

    /**
     * 전체화면을 나갈 때 영상 모양을 원래대로 (맞춤·가운데·1배). 진입 때 저장값을 걸지 않게 되면서(1.0.128)
     * 기억해 둔 위치와 비교할 일이 없어져 `posChanged()`는 없앴다.
     */
    void clearAspect() {
        // 영상 확대(video_zoom.js)로 들어 올린 영상도 제자리로
        a.web.evaluateJavascript(Js.ASPECT + "__mybPos(50,50,1);__mybAR(0);if(window.__mybLift)__mybLift(false);", null);
    }

    void buildPanLayer() {
        panLayer = new FrameLayout(a);
        panLayer.setBackgroundColor(0x22000000);
        panLayer.setVisibility(View.GONE);

        TextView hint = new TextView(a);
        hint.setText("한 손가락으로 끌어서 위치를 맞추고\n두 손가락을 벌리면 확대, 오므리면 축소해요\n두 번 탭하면 원래대로 돌아가요");
        hint.setTextColor(Color.WHITE);
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        hint.setGravity(Gravity.CENTER);
        hint.setShadowLayer(a.dp(3), 0, 0, Color.BLACK);
        panLayer.addView(hint, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        // 아래 줄: [−] 1.0배 [+]  [완료]
        LinearLayout zoomRow = new LinearLayout(a);
        zoomRow.setOrientation(LinearLayout.HORIZONTAL);
        zoomRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView minus = pill("−");
        minus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        minus.setPadding(a.dp(18), a.dp(6), a.dp(18), a.dp(6));
        minus.setOnClickListener(v -> setZoom(posZ - 0.25f));
        zoomLabel = pill("1.0배");
        zoomLabel.setOnClickListener(v -> setZoom(1f));
        TextView plus = pill("+");
        plus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        plus.setPadding(a.dp(18), a.dp(6), a.dp(18), a.dp(6));
        plus.setOnClickListener(v -> setZoom(posZ + 0.25f));
        TextView done = pill("완료");
        done.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        done.setPadding(a.dp(26), a.dp(10), a.dp(26), a.dp(10));
        done.setOnClickListener(v -> stopPan());
        LinearLayout.LayoutParams zl = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        zl.leftMargin = a.dp(4);
        zl.rightMargin = a.dp(4);
        zoomRow.addView(minus, zl);
        zoomRow.addView(zoomLabel, new LinearLayout.LayoutParams(zl));
        zoomRow.addView(plus, new LinearLayout.LayoutParams(zl));
        LinearLayout.LayoutParams dl2 = new LinearLayout.LayoutParams(zl);
        dl2.leftMargin = a.dp(18);
        zoomRow.addView(done, dl2);
        FrameLayout.LayoutParams dl = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        dl.bottomMargin = a.dp(40);
        panLayer.addView(zoomRow, dl);

        final ScaleGestureDetector sgd = new ScaleGestureDetector(a,
                new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                    @Override
                    public boolean onScale(ScaleGestureDetector d) {
                        hint.animate().alpha(0f).setDuration(200).start();
                        setZoom(posZ * d.getScaleFactor());
                        return true;
                    }
                });

        final GestureDetector gd = new GestureDetector(a, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent e) {
                hint.animate().alpha(0f).setDuration(200).start();
                return true;
            }

            @Override
            public boolean onScroll(MotionEvent e1, MotionEvent e2, float dx, float dy) {
                if (sgd.isInProgress()) return true;
                float w = Math.max(1, panLayer.getWidth());
                float h = Math.max(1, panLayer.getHeight());
                // 손가락을 오른쪽으로 끌면 영상도 오른쪽으로 움직여 왼쪽 부분이 보임
                // 확대했을수록 손가락 움직임에 맞춰 덜 움직이게
                float k = 160f / Math.max(0.5f, posZ);
                posX = clamp(posX + dx / w * k);
                posY = clamp(posY + dy / h * k);
                applyPos();
                return true;
            }

            @Override
            public boolean onDoubleTap(MotionEvent e) {
                posX = 50f;
                posY = 50f;
                posZ = 1f;
                updateZoomLabel();
                applyPos();
                a.toast("원래 크기·가운데로 맞췄어요");
                return true;
            }
        });
        panLayer.setOnTouchListener((v, e) -> {
            sgd.onTouchEvent(e);
            gd.onTouchEvent(e);
            return true;
        });
        // 영상 위, 버튼 아래에 놓음
        a.overlay.addView(panLayer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        panLayer.setTag(hint);
    }

    /** 배율 (0.25~4배, 1보다 작으면 축소). 완료 뒤에도 유지됨 */
    void setZoom(float z) {
        posZ = Math.max(0.25f, Math.min(4f, z));
        updateZoomLabel();
        applyPos();
    }

    static String zoomText(float z) {
        String t = String.format(Locale.ROOT, "%.2f", z);
        while (t.endsWith("0")) t = t.substring(0, t.length() - 1);
        if (t.endsWith(".")) t = t.substring(0, t.length() - 1);
        return t + "배";
    }

    void updateZoomLabel() {
        if (zoomLabel != null) zoomLabel.setText(zoomText(posZ));
    }

    static float clamp(float v) {
        return Math.max(0f, Math.min(100f, v));
    }

    void startPan() {
        panning = true;
        View hint = (View) panLayer.getTag();
        if (hint != null) hint.setAlpha(1f);
        panLayer.setVisibility(View.VISIBLE);
        posBtn.setText("완료");
        showControls();
    }

    void stopPan() {
        if (!panning) return;
        panning = false;
        panLayer.setVisibility(View.GONE);
        posBtn.setText(Math.abs(posZ - 1f) > 0.01f ? "위치 조절 · " + zoomText(posZ) : "위치 조절");
        showControls();
    }

    /**
     * 싱크가 영상을 늦추기 시작했다 (2.0.78) — 열려 있던 위치 조절을 닫고, 옮겨 둔 위치·확대를 원래대로(가운데·1배).
     * 비율은 그대로. 이미 기본이면 아무것도 안 보낸다(영상을 덮는 스크립트를 괜히 넣지 않게).
     */
    void resetPosForSync() {
        if (panning) stopPan();
        if (Pure.posDefault(posX, posY, posZ)) return;
        posX = 50f;
        posY = 50f;
        posZ = 1f;
        if (zoomLabel != null) zoomLabel.setText(zoomText(posZ));
        if (posBtn != null) posBtn.setText("위치 조절");
        if (a.web != null) applyPos();
    }

    void applyPos() {
        a.web.evaluateJavascript(Js.ASPECT + "__mybPos(" + posX + "," + posY + "," + posZ + ");", null);
    }

    void applyAspect(int mode) {
        a.web.evaluateJavascript(Js.ASPECT + "__mybPos(" + posX + "," + posY + "," + posZ + ");__mybAR(" + mode + ");", null);
    }

    // ------------------------------------------------------------------ 선택 목록 (1.0.130)

    /**
     * 목록이 열렸다 — 제어창 3초 자동 숨김 타이머를 멈춘다 (1.0.130).
     * 목록을 고르거나 닫으면 {@link #releaseListAfterList()}가 3초를 다시 센다.
     */
    void holdListForList() {
        listHold = true;
        a.ui.removeCallbacks(hideControls);
    }

    /** 목록이 닫혔다 — 3초 타이머를 다시 시작한다 (제어창이 이미 숨겨졌으면 showControls가 알아서 넘어감) */
    void releaseListAfterList() {
        listHold = false;
        showControls();
    }

    /** 제어창이 지금 보이는가 — 숨어 있으면 누른 손가락을 버튼에 주지 않으려고 (2.0.64, BrowserBars 루트) */
    boolean controlsShown() {
        return fsControls != null && fsControls.getVisibility() == View.VISIBLE && fsControls.getAlpha() > 0.5f;
    }

    /** 잠금이 바뀌었다 — 떠 있던 목록·막대·위치 조절을 닫고 제어창을 새 모양(열쇠만 / 전부)으로 (2.0.58) */
    void applyLock() {
        list.closeQuietly();
        levels.closeQuietly();
        if (panning) stopPan();
        if (videoUiActive() || lifted) showControls();
    }

    /** 화면 맨 바깥에서 손가락을 먼저 본다 — 잠겼으면 열쇠 말고는 여기서 먹는다 (BrowserBars 루트, 2.0.58) */
    boolean lockConsumes(MotionEvent ev) {
        return lock.consume(ev);
    }

    /** 소리·밝기 막대를 조용히 닫았다 — 3초 타이머는 다시 세지 않고 멈춤만 푼다 (2.0.57, FsLevels.closeQuietly) */
    void dropHold() {
        listHold = false;
    }

    /** 목록이 떠 있는가 — 뒤로 가기가 목록부터 닫을지 판단할 때만 쓴다 */
    boolean listOpen() {
        return listHold || list.open();
    }

    /** `비율` 알약 — 지금 값에 ✓를 붙인 목록에서 한 번에 고른다 (1.0.130) */
    void openAspectList() {
        list.show("화면 비율", "지금 " + ASPECT_SHORT[aspectMode], ASPECT_LIST, aspectMode, i -> {
            setAspect(i);
            enterImmersive();   // 고른 뒤에도 전체화면을 유지 (예전 고르기 창과 같음)
            showControls();
        });
    }

    /** `1×` 알약 — `PlaybackSpeed`가 부른다. 9단계를 목록에서 한 번에 고른다 (1.0.130) */
    void showSpeedList() {
        final int[] pcts = PlaybackSpeed.Pure.PCTS;
        String[] labels = new String[pcts.length];
        for (int i = 0; i < pcts.length; i++) {
            labels[i] = PlaybackSpeed.Pure.name(pcts[i])
                    + (pcts[i] == PlaybackSpeed.Pure.DEFAULT ? " (보통)" : "");
        }
        int now = a.speed.current();
        list.show("재생 속도", "지금 " + PlaybackSpeed.Pure.name(now), labels,
                PlaybackSpeed.Pure.indexOf(now), i -> {
                    a.speed.set(pcts[i]);
                    a.theme.syncSystemBars();     // 시스템 바는 ThemeHelper 한 곳에서 (1.0.129)
                    a.theme.layoutForInsets();
                    showControls();
                });
    }

    void rotateScreen() {
        boolean portrait = a.getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_PORTRAIT;
        a.setRequestedOrientation(portrait
                ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                : ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT);
    }
}
