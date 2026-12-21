package com.hsh.mybrowser;

import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

/**
 * 상·하단 막대(상단 주소창·하단 7칸)를 스크롤에 따라 숨기는 일 — <b>⛶ 전체 페이지</b>와
 * <b>일반 화면(비전체화면)</b> 두 모드가 있고, <b>2.0.25부터 둘 다 같은 방식</b>이다:
 * <b>웹 화면 크기는 고정한 채 막대가 그 위에 떠서(덮고) 미끄러져 숨고 나타난다.</b>
 *
 * <h3>왜 덮기(오버레이)로 바꿨나 (2.0.25 — 사용자 녹화 45726)</h3>
 * 2.0.22~2.0.24의 일반 화면 숨김은 막대 자리를 <b>음수 마진으로 비워</b> 웹뷰 높이를 늘렸다 줄였다 했다.
 * 레이아웃을 전환마다 한 번씩 돌렸지만, 그 한 번이 웹뷰를 다시 그리고
 * 하단 막대가 화면 위쪽에서 튀어 내려오는 것처럼 보였고, 페이지 아래에 붙은 사이트 메뉴(인스타 하단 메뉴)가
 * 같이 들썩였다. 이제 <b>웹뷰 크기는 페이지를 여는 순간 한 번 정해지고 스크롤로는 절대 바뀌지 않는다</b> —
 * 막대만 translationY로 오르내리므로 떨림·튐이 구조적으로 없다. 대신 막대가 떠 있는 동안에는 페이지의
 * 위·아래 끝 44dp 정도를 덮는다(사용자 결정: "기본화면에서도 확대에서와 같이 덮는 것이 보기 좋겠어").
 *
 * <h3>세 가지 모드 (판단은 {@link Pure#mode} 한 곳)</h3>
 * <ul>
 *   <li><b>MODE_NONE</b> — 홈·assets 화면, 진짜 전체화면 영상, 영상 확대, 설정 끔.
 *       막대는 세로 `LinearLayout`의 <b>자리를 차지한 채</b> 늘 보이고 움직이지 않는다(예전 그대로).</li>
 *   <li><b>MODE_NORMAL</b> — 일반 웹페이지 + 설정 켜짐. 막대를 루트 `FrameLayout`의 <b>화면 위 층</b>으로 옮겨
 *       웹 화면을 덮게 하고, 26dp 데드존을 한 방향으로 넘었을 때 한 번 숨기거나 보인다. 자동 숨김은 없다.
 *       <b>2.0.26: `Prefs.BAR_HIDE_SCROLL` 기본값이 켜짐 → 꺼짐</b>이라 켜지 않은 사람은 MODE_NONE(고정)이다.</li>
 *   <li><b>MODE_IMMERSIVE</b> — `⛶` 전체 페이지. 같은 층에서 ⛶ 규칙(아래로 12dp = 숨김, 손가락 아래로 24dp = 보임,
 *       나와 있으면 <b>2초</b> 뒤 자동 숨김, 2.0.26에서 3초 → 2초)을 쓴다.
 *       `Prefs.IMMERSIVE_BAR_HIDE`를 끄면 ⛶에서도 MODE_NONE — 막대가 자리를 차지한 채 고정된다
 *       (시스템 바 숨김은 `ThemeHelper.syncSystemBars()`가 그대로 한다).</li>
 * </ul>
 *
 * <h3>일반 화면 규칙 (2.0.25 — 2.0.24의 규칙을 그대로, 구조만 덮기로)</h3>
 * <ul>
 *   <li>손가락이 한 방향으로 <b>데드존 {@link Pure#DEADZONE_DP}(26dp)</b> 넘게 움직였을 때만 보임 ↔ 숨김을
 *       <b>한 번</b>(`NORMAL_MS` 190ms, 감속 곡선) 바꾼다. 스크롤 이벤트도 같은 데드존으로 센다.</li>
 *   <li>가로 스와이프(`|dx| >= |dy|`, 12dp 이상)는 그 제스처 전체를 무시한다(인스타 사진 넘기기).</li>
 *   <li>페이지 맨 위(`scrollY <= 0`)로 올라오면 다시 보인다. 전환 중에는 새 전환을 받지 않는다.</li>
 *   <li>자동 숨김(2초)은 <b>`⛶`에서만</b>(`Pure.autoHideApplies`) — 일반 화면에서는 띄운 막대가 스스로 사라지지 않는다.</li>
 *   <li>홈·assets 화면 제외, 주소창 입력·더보기·AI/번역 창(`Pure.holdOpen`) 동안은 숨기지 않고 유지, 새 페이지는 보인 채로 시작.</li>
 *   <li>`더보기 › 앱 설정 › 스크롤하면 위·아래 바 숨기기`(`Prefs.BAR_HIDE_SCROLL`, <b>2.0.26부터 기본 꺼짐 = 고정</b>)를
 *       끄면 MODE_NONE — 예전처럼 자리를 차지한 고정 막대로 돌아간다.</li>
 * </ul>
 *
 * <h3>상태바·내비게이션 바를 지킨다 (2.0.24 → 2.0.25)</h3>
 * 일반 화면에서는 상태바·내비게이션 바가 보이므로, 페이지는 <b>상태바 아래(`sysTop`)에서 시작해 내비게이션 바 위에서</b>
 * 끝나고(`ThemeHelper.layoutForInsets`의 덮기 가지), 상단 막대는 숨을 때 <b>상태바 높이만큼만 덜 올라가</b> 그 띠 밑으로
 * 들어간다(`Pure.topHiddenY` = `−(막대높이 − 상태바높이)`). 그 띠는 화면 맨 위의 불투명한 `statusGuard`가 덮는다 —
 * 주소 알약이 시계·배터리 위로 비죽 나오지 않는다. 하단 막대는 <b>내비게이션 바 바로 위에 딱 붙어</b> 있고(아래 여백 =
 * `sysInsets[3]`), 그만큼만 내려가 화면 밖으로 사라진다.
 *
 * <h3>`⛶` 전체 페이지 (1.0.98 ~ , 규칙 그대로)</h3>
 * 스크롤 방향에 따라 둘 다 함께 부드럽게 내려가 숨고, 페이지를 위로 스크롤하면 함께 돌아온다.
 * 진입하면 숨은 채로 시작하고(1.0.99), 나와 있으면 2초 뒤 스스로 숨는다(1.0.112에서 3초 → 2.0.26에서 2초).
 * `⛶`을 끄면 원래 자리로 돌아간다.
 * 시스템 바 숨김은 `ThemeHelper.syncSystemBars()` 한 곳만 한다(1.0.129).
 *
 * <p>※ VideoControls는 이 파일을 직접 부르지 않는다 — `a.onVideoUiChanged()` 알림만 받는다 (CLAUDE.md '기능 연결').
 * 스크롤·터치는 웹뷰의 OnScrollChangeListener·dispatchTouchEvent로 받는다.
 */
final class FullscreenBar implements Feature {

    final MainActivity a;

    FullscreenBar(MainActivity a) {
        this.a = a;
    }

    /** 막대가 오르내리는 시간 (ms) — ⛶ 180 · 일반 화면 190 */
    static final int ANIM_MS = 180;
    static final int NORMAL_MS = 190;
    /** 애니메이션 한 걸음 (ms) */
    static final int STEP_MS = 16;
    /** 아직 재기 전에 쓰는 막대 높이 (dp) — 곧 실제 높이로 다시 잰다 */
    static final int TOP_FALLBACK_DP = 56;
    static final int BOTTOM_FALLBACK_DP = 56;

    // ------------------------------------------------------------------ 안드로이드 없이 도는 부분

    /**
     * 스크롤 방향·모드 판단 (tests/FullscreenBarCheck.java가 일반 자바로 돌림).
     * ※ 안드로이드 클래스를 넣지 말 것 (CLAUDE.md 함정: ClassFormatError)
     */
    static final class Pure {
        private Pure() {
        }

        /** 막대가 자리를 차지한 채 고정 (홈·전체화면 영상·영상 확대·설정 끔) */
        static final int MODE_NONE = 0;
        /** 일반 화면 — 화면 위에 떠서 덮고, 스크롤로 숨는다 (2.0.25) */
        static final int MODE_NORMAL = 1;
        /** `⛶` 전체 페이지 — 떠 있는 층에서 ⛶ 규칙(2초 자동 숨김 포함) (1.0.98 ~) */
        static final int MODE_IMMERSIVE = 2;

        /** 페이지를 위로(손가락을 아래로) 이만큼 넘게 스크롤하면 나타난다 (dp) — ⛶ 규칙 */
        static final int SHOW_UP_DP = 24;
        /** 페이지를 아래로(손가락을 위로) 이만큼 넘게 움직이면 내린다 (dp) — ⛶ 규칙 */
        static final int HIDE_DOWN_DP = 12;

        /**
         * 일반 화면에서 막대를 한 번에 숨기거나 보이는 **데드존** (dp, 2.0.24 · 사용자 요청 24~28dp 중 26dp).
         * 손가락이 한 방향으로 이만큼 넘게 움직였을 때만 전환한다 — 1px 추적은 약한 스크롤·쇼츠 댓글창에서
         * 바가 위아래로 난리 치는 원인이었다(녹화 45708·45701).
         */
        static final int DEADZONE_DP = 26;

        /** 가로 스와이프로 확정하는 최소 가로 이동 (dp) — 손가락이 살짝 비스듬한 것과 가른다 */
        static final int HORIZONTAL_DP = 12;

        /** 막대가 보이면 이만큼 뒤에 스스로 내린다 (1.0.112 3초 → 2.0.26 사용자 요청으로 2초 — ⛶에서만) */
        static final int AUTO_HIDE_MS = 2000;
        /** 조작 중이라 자동 숨김을 미룰 때, 이 간격으로 다시 본다 */
        static final int BUSY_POLL_MS = 500;

        /**
         * 지금 막대가 어느 모드여야 하는가 — <b>이 한 곳</b>만 판단한다 (2.0.25).
         * `immersive`(⛶)와 `customView`(진짜 전체화면 영상)·`lifted`(영상 확대)는 겹치지 않는다.
         * 2.0.26: `immersivePrefOn`(`Prefs.IMMERSIVE_BAR_HIDE`)을 끄면 ⛶라도 MODE_NONE(고정) — 시스템 바 숨김은 그대로다.
         */
        static int mode(boolean immersive, boolean customView, boolean lifted, boolean home,
                        boolean normalPrefOn, boolean immersivePrefOn) {
            if (immersiveActive(immersive, customView, lifted, immersivePrefOn)) return MODE_IMMERSIVE;
            if (normalActive(immersive, customView, lifted, home, normalPrefOn)) return MODE_NORMAL;
            return MODE_NONE;
        }

        /**
         * `⛶` 전체 페이지에서 막대들이 움직여야 하는 상태인지: ⛶ 전체 페이지일 때만.
         * 진짜 전체화면 영상(customView)·영상 확대(lifted)·일반 화면은 이 규칙을 쓰지 않는다.
         */
        static boolean active(boolean immersive, boolean customView, boolean lifted) {
            return immersive && !customView && !lifted;
        }

        /**
         * `⛶`에서 막대를 숨길지 (2.0.26) — ⛶ 전체 페이지이고 설정(`Prefs.IMMERSIVE_BAR_HIDE`, 기본 켜짐)이 켜져 있을 때.
         * 설정을 끄면 ⛶에서도 막대가 자리를 차지한 채 고정된다(화면을 덮지 않는다).
         */
        static boolean immersiveActive(boolean immersive, boolean customView, boolean lifted, boolean prefOn) {
            return active(immersive, customView, lifted) && prefOn;
        }

        /**
         * 일반 화면(비전체화면)에서 막대가 덮기(오버레이)로 움직이는 상태인지 (2.0.22 → 2.0.25 덮기).
         * ⛶·진짜 전체화면 영상·영상 확대는 제외, 홈·assets 화면도 제외, 앱 설정을 껐으면(`prefOn` false) 제외한다.
         */
        static boolean normalActive(boolean immersive, boolean customView, boolean lifted, boolean home, boolean prefOn) {
            return !immersive && !customView && !lifted && !home && prefOn;
        }

        /** 일반 화면: 페이지가 맨 위에 닿았는가 — 닿으면 막대를 보인다 (2.0.22) */
        static boolean atPageTop(int scrollY) {
            return scrollY <= 0;
        }

        /**
         * 가로 스와이프인가 (2.0.24) — 가로로 minPx 넘게 움직였고 `|dx| >= |dy|`면 수직 스크롤이 아니다
         * (인스타 사진 넘기기 등). 처음 1~2px의 비스듬함으로 제스처 전체를 버리지 않게 최소 가로 이동을 둔다.
         */
        static boolean horizontal(float dx, float dy, int minPx) {
            return Math.abs(dx) >= Math.max(1, minPx) && Math.abs(dx) >= Math.abs(dy);
        }

        /**
         * 손가락이 한 방향으로 데드존을 넘었는지 (2.0.24) — 인자는 **손가락이 움직인 거리**(아래로 = 양수).
         * +1 = 아래로(페이지를 위로 스크롤 = 막대를 보인다), −1 = 위로(페이지를 아래로 = 막대를 숨긴다), 0 = 아직.
         * 스크롤 이벤트(dy 양수 = 페이지가 아래로)는 부호를 뒤집어 넘긴다 — 판단은 이 한 곳.
         */
        static int dragDir(float fingerDy, int deadPx) {
            int d = Math.max(1, deadPx);
            if (fingerDy >= d) return 1;
            if (fingerDy <= -d) return -1;
            return 0;
        }

        /**
         * 그 방향으로 지금 막대를 바꿔야 하는가 (2.0.24) — 이미 그 상태면 아무것도 하지 않는다.
         * 그래서 한 제스처·한 플링이 같은 전환을 되풀이하지 않는다.
         */
        static boolean shouldToggle(int dir, boolean shown) {
            if (dir > 0) return !shown;   // 손가락 아래로 = 보인다
            if (dir < 0) return shown;    // 손가락 위로 = 숨는다
            return false;
        }

        /** 자동 숨김(2초)은 ⛶ 전체 페이지에서만 — 일반 화면에서는 띄워 둔 막대가 스스로 사라지지 않는다 (2.0.22) */
        static boolean autoHideApplies(boolean immersive) {
            return immersive;
        }

        /**
         * 지금은 조작 중이라 자동 숨김을 미뤄야 하는가 (1.0.112) — 주소창 입력 중(`a.urlBar` 포커스),
         * 더보기 메뉴(`a.menu.isOpen()`), AI·번역 창(`a.translator.panelOpen()`)이 열려 있는 동안은
         * 2초가 지나도 내리지 않는다. 창이 닫히면 다음 확인에서 다시 세지 않고 바로 내린다.
         */
        static boolean holdOpen(boolean addressFocused, boolean menuOpen, boolean panelOpen) {
            return addressFocused || menuOpen || panelOpen;
        }

        /** 일반 화면에서 지금 스크롤로 숨겨도 되는가 — 조작 중(holdOpen)이면 숨기지 않고 유지한다 (2.0.22) */
        static boolean canHide(boolean addressFocused, boolean menuOpen, boolean panelOpen) {
            return !holdOpen(addressFocused, menuOpen, panelOpen);
        }

        /** 2초가 지났을 때 지금 내려도 되는가 — 보이고 있으면서 조작 중이 아닐 때만 */
        static boolean autoHideDue(boolean shown, boolean addressFocused, boolean menuOpen, boolean panelOpen) {
            return shown && !holdOpen(addressFocused, menuOpen, panelOpen);
        }

        /**
         * 상단 막대의 숨김 거리 (음수, px) — 2.0.25: <b>상태바 높이만큼만 덜 올라간다</b>.
         * 막대는 화면 맨 위(0)에서 시작하고 위쪽 여백이 상태바 높이(`sysTop`)라, `−(막대높이 − sysTop)`만큼
         * 올리면 알약의 아래 끝이 상태바 띠의 아래 선에 딱 닿는다 — 그 위는 불투명한 `statusGuard`가 덮으므로
         * 시계·배터리 위로 비죽 나오지 않는다. `⛶`(시스템 바 숨김)에서는 `sysTop = 0`이라 예전처럼 `−막대높이`.
         */
        static int topHiddenY(int barHeightPx, int sysTopPx) {
            return -Math.max(1, Math.max(0, barHeightPx) - Math.max(0, sysTopPx));
        }

        /**
         * 하단 막대의 숨김 거리 (양수, px) — 막대 높이만큼 내려 화면 밖으로.
         * 막대 높이에는 내비게이션 바 여백(일반 화면)이 들어 있어 그 여백까지 내려가야 완전히 사라진다.
         */
        static int bottomHiddenY(int barHeightPx) {
            return Math.max(1, barHeightPx);
        }

        /** 진행도(0 보임 ~ 1000 숨김)에서 막대가 움직일 거리 — 보임 0, 숨김 `hiddenY` 그대로 (2.0.25) */
        static int slideY(int progress1000, int hiddenY) {
            int q = Math.max(0, Math.min(1000, progress1000));
            return Math.round(hiddenY * (q / 1000f));
        }

        /**
         * 하단 막대가 화면 아래에서 <b>지금 보이는 높이</b>(px) — 0이면 다 내려가 화면 밖 (2.0.26).
         * 하단 툴바 바로 위에 붙는 확장 카드(유튜브 이중 자막)가 이만큼 비켜 앉는다
         * (`ExtensionHub.setBottomInset` → `window.__mybExtBottomPx`). 바가 숨으면 0 → 카드는 화면 맨 아래로.
         */
        static int bottomVisiblePx(int barHeightPx, int progress1000) {
            int h = Math.max(0, barHeightPx);
            return Math.max(0, h - slideY(progress1000, bottomHiddenY(h)));
        }

        /**
         * 떠 있는 하단 막대가 비워 둘 내비게이션 바 자리(px) — 2.0.25에서 <b>지금 보이는 높이만</b> 쓴다.
         *
         * <p>1.0.129는 `getInsetsIgnoringVisibility`(보였을 때의 높이)까지 함께 잡아 두어 스와이프로
         * 내비게이션 바가 잠깐 내려와도 막대가 반쯤 가리지 않게 했지만, 시스템 바가 숨은 `⛶`에서도 늘 그 높이만큼
         * 띄워 <b>하단 바 밑에 큰 검은 여백</b>이 생겼다(사용자 녹화 45726). 이제 지금 높이만 쓴다 —
         * 스와이프로 내비게이션 바가 실제로 내려오면 insets가 바뀌어 그때 그만큼 올라간다.
         */
        static int navReserve(int visibleBottomPx) {
            return Math.max(0, visibleBottomPx);
        }

        /**
         * 손가락을 <b>아래로</b> downPx 넘게 끌었을 때만 나타낸다 (1.0.100 — 페이지를 위로 스크롤하는 제스처, ⛶).
         * 인자는 `y - downY`: 손가락이 내려놓은 자리보다 아래로 내려간 거리라, 위로 끌면 음수가 되어 걸러진다.
         * 탭·클릭·살짝 스치는 것은 안 된다. 페이지가 이미 맨 위라 스크롤할 곳이 없어도 동작하고,
         * 포커스 이동·레이아웃 흐들림(손가락 없음)은 걸러진다.
         */
        static boolean showOnGesture(boolean touching, float draggedDownPx, int downPx) {
            return touching && draggedDownPx >= Math.max(1, downPx);
        }

        /** 페이지를 아래로 downPx 넘게 스크롤(dy > 0 — 손가락은 위로) = 읽는 중 → 내린다 (관성 스크롤에도 그대로 적용) */
        static boolean hideOnScroll(int dy, int downPx) {
            return dy >= Math.max(1, downPx);
        }

        /** 위로 끌다가 손가락을 떼지 않고 아래로 되돌릴 때, 가장 높이 올라간 자리(minY)를 새 기준점으로 삼는다 */
        static float anchorY(float prevAnchorY, float currentY) {
            return Math.min(prevAnchorY, currentY);
        }

        /**
         * 두 손가락(확대·축소)은 막대 제스처가 아니다 (1.0.122 — 웹뷰 dispatchTouchEvent가 모든 MOVE를 넘기므로
         * 손가락 수를 직접 본다). 두 손가락으로 확대할 때 아래로 끈 거리가 생겨도 막대는 내려오면 안 된다.
         */
        static boolean twoFingers(int pointerCount) {
            return pointerCount > 1;
        }
    }

    // ------------------------------------------------------------------ 상태

    /** 지금 모드 (`Pure.mode`) — 처음에는 흐름 모드(홈) */
    private int mode = Pure.MODE_NONE;
    /** 막대가 루트 FrameLayout의 화면 위 층에 떠 있는지 (= mode != MODE_NONE) */
    private boolean floating = false;
    /** 지금 막대가 보이는지 (두 모드 공통, 두 상태뿐) */
    private boolean shown = true;
    /** 전환 애니메이션이 도는 중인가 — 도는 동안에는 새 전환·스크롤 판단을 받지 않는다 */
    private boolean animating = false;
    /** 보임 진행도 0(보임) ~ 1(숨김) */
    private float p = 0f;
    private float fromP = 0f, toP = 0f;
    private long animStart = 0L;
    private final Runnable step = this::onStep;
    /** 숨김 거리 (px) — 지금 크기로 잰 값 (상단은 음수) */
    private int topHiddenPx = 0, bottomHiddenPx = 0;
    /** 스크롤 감시를 붙였는지 */
    private boolean listenerOn = false;
    /** sync()가 도는 중인지 — insets 콜백(layoutForInsets → onInsets)이 다시 sync를 부르지 않게 */
    private boolean inSync = false;

    /** 원래 자리로 되돌리기 위한 기억 (LayoutParams·자식 번호) */
    private int savedIndex = -1, topIndex = -1, progressIndex = -1;
    private ViewGroup.LayoutParams savedLp, topLp, progressLp;
    /** 폴드·상태바 여백으로 막대 높이가 바뀌면 숨김 거리를 다시 잰다 */
    private final View.OnLayoutChangeListener topLayout = (v, l, t, r, b, ol, ot, or, ob) -> remeasure();
    private final View.OnLayoutChangeListener bottomLayout = (v, l, t, r, b, ol, ot, or, ob) -> remeasure();
    /** 상태바 높이만큼의 불투명한 띠 — 상단 막대가 올라가는 도중에도 시계·배터리 위를 덮는다 (2.0.24) */
    private View statusGuard;

    // 손가락 (두 모드 공통)
    private boolean touching = false;
    /** 가장자리 스와이프(EdgeSwipe)가 이번 손가락을 가져갔는지 — 가져간 제스처는 MOVE에서 복구하지 않는다 */
    private boolean cancelledByEdge = false;
    /** 이번 제스처가 가로 스와이프인가 (2.0.24 — 한 번 정해지면 손을 뗄 때까지 수직으로 보지 않는다) */
    private boolean horizontal = false;
    /** 일반 화면 기준점 — 손가락을 내려놓은 x·y 그대로 (전환이 일어나면 거기서 다시 센다) */
    private float downX = 0f, downY = 0f;
    /** 스크롤 이벤트로 쌓은 이동(손가락 기준 부호) — 데드존을 넘으면 한 번 쓰고 0으로 돌린다 */
    private float scrollAcc = 0f;
    /** 이번 제스처에서 이미 자동 숨김을 다시 셌는지 (움직일 때마다 다시 세지 않게 — 1.0.112) */
    private boolean dragReset = false;

    // ------------------------------------------------------------------ 자동 숨김 2초 (⛶에서만)

    private final Runnable autoHide = this::onAutoHide;

    private void onAutoHide() {
        if (!floating || !shown || !Pure.autoHideApplies(mode == Pure.MODE_IMMERSIVE)) return;
        if (!Pure.autoHideDue(shown, addressFocused(), menuOpen(), panelOpen())) {
            a.ui.postDelayed(autoHide, Pure.BUSY_POLL_MS);   // 주소 입력·메뉴·AI/번역 창이 열려 있음 → 닫힐 때까지 미룬다
            return;
        }
        animateShown(false);
    }

    private boolean addressFocused() {
        return a.urlBar != null && a.urlBar.isFocused();
    }

    private boolean menuOpen() {
        return a.menu != null && a.menu.isOpen();
    }

    private boolean panelOpen() {
        return a.translator != null && a.translator.panelOpen();
    }

    /** 주소 입력·더보기·AI/번역 창이 열려 있는 동안 (숨기지 않고 유지) — 판단은 Pure.canHide 한 곳 */
    private boolean holdOpen() {
        return !Pure.canHide(addressFocused(), menuOpen(), panelOpen());
    }

    /**
     * 자동 숨김 시간을 처음부터 다시 센다 (막대를 만졌을 때·다시 위로 스크롤했을 때).
     * 자동 숨김은 **⛶ 전체 페이지에서만**이다(`Pure.autoHideApplies`). 일반 화면에서는 타이머를 걸지 않아
     * 위로 스크롤해 띄워 둔 막대가 스스로 사라지지 않는다.
     */
    private void resetAutoHide() {
        a.ui.removeCallbacks(autoHide);
        if (floating && shown && Pure.autoHideApplies(mode == Pure.MODE_IMMERSIVE)) {
            a.ui.postDelayed(autoHide, Pure.AUTO_HIDE_MS);
        }
    }

    private void stopAutoHide() {
        a.ui.removeCallbacks(autoHide);
    }

    /**
     * 막대와 그 안의 버튼을 만지면 자동 숨김 시간을 다시 센다 — 돌려주는 값은 false라 버튼·주소창이 평소대로 동작한다.
     * ViewGroup의 OnTouchListener는 자식이 손가락을 받으면 불리지 않으므로 자식까지 단다(막대는 얕다).
     */
    private void watchTouches(View v) {
        if (v == null) return;
        v.setOnTouchListener((x, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) resetAutoHide();
            return false;
        });
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) watchTouches(g.getChildAt(i));
        }
    }

    // ------------------------------------------------------------------ Feature 알림

    /**
     * 새 페이지를 읽을 때 스크롤 감시를 붙이고, 페이지 종류(홈 ↔ 웹)에 맞춰 모드를 다시 정한다.
     * 일반 화면은 새 페이지에서 막대를 보인 채로 시작한다 (⛶는 그대로 — 진입 규칙을 지킨다).
     */
    @Override
    public void onUrlChanged(String url) {
        attach();
        sync();
        if (mode == Pure.MODE_NORMAL && !shown) {
            animating = false;
            a.ui.removeCallbacks(step);
            shown = true;
            p = 0f;
            applyP();
        }
    }

    @Override
    public void onResume() {
        attach();
        sync();
        // 앱에 돌아오면 일반 화면 막대는 보여 준다 — 숨은 채로 돌아오면 주소도 못 바꾸고 나갈 길도 없어 보인다
        if (mode == Pure.MODE_NORMAL && !shown) {
            animating = false;
            a.ui.removeCallbacks(step);
            shown = true;
            p = 0f;
            applyP();
        }
    }

    @Override
    public void onDestroy() {
        stopAutoHide();
        a.ui.removeCallbacks(step);
    }

    /** 테마가 바뀌면 상태바 띠 색도 다시 칠한다 (2.0.24) */
    @Override
    public void onThemeChanged() {
        if (statusGuard != null) statusGuard.setBackgroundColor(a.color(R.color.surface));
    }

    /** ⛶ 들어갈 때/나올 때 (VideoControls가 부름) */
    @Override
    public void onVideoUiChanged() {
        sync();
        syncStatusGuard();
    }

    /** 폴드 펴기·접기·화면 회전 — 막대 높이가 바뀌므로 숨김 거리를 다시 잰다 */
    @Override
    public void onScreenChanged() {
        sync();
        syncStatusGuard();
    }

    /**
     * 시스템 바 여백이 바뀌면(`ThemeHelper.layoutForInsets`) 막대 높이·자리가 달라진다 — 다시 재서 지금 위치를 잡는다.
     * ⛶에서 키보드·아래 창(AI·번역)이 열리고 닫혀 상태바·내비게이션 바가 잠깐 다녀가도 어긋나지 않게 (실기기 제보 45521).
     */
    void onInsets() {
        if (inSync) {   // sync가 부른 layoutForInsets → 여기서 다시 sync를 부르면 끝없이 돈다
            remeasure();
            return;
        }
        sync();
        syncStatusGuard();
    }

    /** 앱 설정에서 이 기능을 껐다 켰을 때 — 끄면 즉시 원래 고정 상태로 돌린다 */
    void onPrefChanged() {
        sync();
    }

    /** 지금 막대가 웹 화면 위에 떠 있는(덮는) 상태인가 — ThemeHelper.layoutForInsets가 여백을 고를 때 본다 */
    boolean overlayMode() {
        return floating;
    }

    // ------------------------------------------------------------------ 모드 맞추기

    /**
     * 지금 상태(⛶·전체화면 영상·영상 확대·홈·설정)에 맞는 모드로 옮긴다 — 모드가 바뀔 때만 뷰 트리를 만진다.
     * 같은 모드면 크기만 다시 재서 지금 위치를 잡는다(폴드·insets 변화).
     */
    private void sync() {
        if (inSync) return;
        if (a.topBar == null || a.bottomBar == null || a.rootView == null || a.mainView == null) return;
        inSync = true;
        try {
            // 주소가 아직 없으면 홈으로 본다 (앱을 열자마자 홈을 여는 동안 덮기로 갔다 오지 않게)
            String url = a.currentUrl;
            boolean home = url == null || url.isEmpty()
                    || MainActivity.isHome(url) || HomeUrl.isAsset(url);
            int want = Pure.mode(a.video != null && a.video.immersive,
                    a.video != null && a.video.customView != null,
                    a.video != null && a.video.lifted,
                    home,
                    Prefs.barHideOnScroll(a.prefs),
                    Prefs.immersiveBarHide(a.prefs));
            if (want != mode || (want != Pure.MODE_NONE) != floating) {
                enterMode(want);
            } else if (floating) {
                remeasure();
            }
        } finally {
            inSync = false;
        }
    }

    /**
     * 모드를 바꾼다 — 막대를 화면 위 층으로 옮기거나(float) 원래 자리로 되돌린다(unfloat).
     * 여백은 `ThemeHelper.layoutForInsets`가 모드에 맞춰 잡고(덮기 = 상태바 아래·내비게이션 바 위),
     * 그 안에서 `onInsets`가 숨김 거리를 다시 잰다.
     */
    private void enterMode(int want) {
        a.ui.removeCallbacks(step);
        animating = false;
        if (want == Pure.MODE_NONE) {
            mode = Pure.MODE_NONE;
            if (floating) unfloat();
            shown = true;
            p = 0f;
            fromP = 0f;
            toP = 0f;
            stopAutoHide();
            resetFlow();
            pushExtBottom(0);   // 막대가 자리를 차지하면 웹 화면이 그 위에서 끝난다 — 확장 카드는 맨 아래 (2.0.26)
            // 막대가 더 이상 영상 위에 떠 있지 않다 — ⛶ 제어창 위 여백(2.0.25의 '주소창 높이만큼 내림')을 0으로 되돌린다.
            // (2.0.26에서 ⛶ 자동 숨김을 끄면 여기로 오는데, 0으로 안 되돌리면 제어창이 그만큼 내려간 채 남는다)
            if (a.video != null) a.video.setBarShownInFullscreen(0);
            a.theme.layoutForInsets();
            return;
        }
        mode = want;
        if (!floating) floatBars();
        // ⛶는 숨은 채로 시작한다 (1.0.99 — 사용자 요청). 일반 화면은 보인 채로 시작.
        shown = want != Pure.MODE_IMMERSIVE;
        p = shown ? 0f : 1f;
        fromP = p;
        toP = p;
        a.theme.layoutForInsets();
        applyP();
        if (shown) resetAutoHide(); else stopAutoHide();
    }

    /** 마지막 프레임의 위치·보임을 지금 값으로 (전환 중이면 그 진행도 그대로) */
    private void remeasure() {
        if (!floating) return;
        applyP();
    }

    // ------------------------------------------------------------------ 막대를 화면 위 층으로 / 원래 자리로

    /**
     * 막대 셋(상단 주소창·하단 7칸·진행 막대)을 세로 LinearLayout에서 루트 FrameLayout의 화면 위 층으로 옮긴다.
     * 위쪽은 `Gravity.TOP`, 아래쪽은 `Gravity.BOTTOM` — translationY로만 움직여 웹 화면 크기가 바뀌지 않는다.
     * 되돌릴 때를 위해 자식 번호와 LayoutParams를 기억한다(2.0.25).
     */
    private void floatBars() {
        View bottom = a.bottomBar, top = a.topBar;
        savedLp = bottom.getLayoutParams();
        savedIndex = a.mainView.indexOfChild(bottom);
        topLp = top.getLayoutParams();
        topIndex = a.mainView.indexOfChild(top);
        if (a.progress != null) {
            progressLp = a.progress.getLayoutParams();
            progressIndex = a.mainView.indexOfChild(a.progress);
        }
        a.mainView.removeView(bottom);
        a.mainView.removeView(top);
        if (a.progress != null) a.mainView.removeView(a.progress);
        a.rootView.addView(top, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP));
        a.rootView.addView(bottom, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));
        if (a.progress != null) {
            a.rootView.addView(a.progress, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, a.dp(2), Gravity.TOP));
        }
        // 페이지 위에 떠 있으므로 옅은 그림자 — 구분선 없이도 웹 화면과 나뉘어 보이게
        top.setElevation(a.dp(8));
        bottom.setElevation(a.dp(8));
        floating = true;
        top.addOnLayoutChangeListener(topLayout);
        bottom.addOnLayoutChangeListener(bottomLayout);
        watchTouches(top);   // 막대를 만지면 자동 숨김 시간을 다시 센다 (⛶ — 1.0.112)
        watchTouches(bottom);
        ensureStatusGuard();
        touching = false;
        downX = 0f;
        downY = 0f;
        dragReset = false;
        horizontal = false;
        scrollAcc = 0f;
    }

    /**
     * 막대 셋을 원래 자리(세로 LinearLayout)로 되돌린다 — 자리를 차지한 고정 막대(2.0.22 이전 모습).
     * 진행 막대는 보임 상태를 건드리지 않는다(페이지가 로딩 중일 때만 VISIBLE — BrowserWebView가 정한다).
     */
    private void unfloat() {
        floating = false;
        if (a.topBar != null) a.topBar.removeOnLayoutChangeListener(topLayout);
        if (a.bottomBar != null) a.bottomBar.removeOnLayoutChangeListener(bottomLayout);
        // 작은 인덱스(topBar → progress → bottomBar) 순으로 복원해야 bottomBar의 savedIndex가 childCount를 넘지 않는다
        restore(a.topBar, topIndex, topLp, true);
        if (a.progress != null) {
            a.progress.setAlpha(1f);
            restore(a.progress, progressIndex, progressLp, false);
        }
        restore(a.bottomBar, savedIndex, savedLp, true);
        touching = false;
        downY = 0f;
        dragReset = false;
        horizontal = false;
        scrollAcc = 0f;
        if (a.translator != null) a.translator.setBottomInset(0);
        if (a.reader != null) a.reader.setBottomInset(0);
    }

    /** 흐름 모드(자리 차지)의 모양으로 되돌린다 — translationY 0·그림자 0·구분선 보임 */
    private void resetFlow() {
        if (a.topBar != null) {
            a.topBar.setTranslationY(0);
            a.topBar.setVisibility(View.VISIBLE);
            a.topBar.setElevation(0);
        }
        if (a.bottomBar != null) {
            a.bottomBar.setTranslationY(0);
            a.bottomBar.setVisibility(View.VISIBLE);
            a.bottomBar.setElevation(0);
        }
        if (a.progress != null) {
            a.progress.setTranslationY(0);
            a.progress.setAlpha(1f);
        }
        if (a.divider != null) {
            a.divider.setAlpha(1f);
            a.divider.setVisibility(View.VISIBLE);
        }
    }

    /**
     * 막대 하나를 원래 자리(mainView의 index)로 되돌린다.
     * @param visible 되돌린 뒤 보이게 할지 (막대는 true, 진행 막대는 지금 상태 그대로 false)
     */
    private void restore(View bar, int index, ViewGroup.LayoutParams lp, boolean visible) {
        if (bar == null || a.mainView == null) return;
        bar.animate().cancel();
        bar.setTranslationY(0);
        bar.setElevation(0);
        if (visible) bar.setVisibility(View.VISIBLE);
        if (a.rootView != null) a.rootView.removeView(bar);
        if (a.mainView.indexOfChild(bar) < 0) {
            if (lp != null && index >= 0 && index <= a.mainView.getChildCount()) {
                a.mainView.addView(bar, index, lp);
            } else {
                a.mainView.addView(bar);
            }
        }
    }

    // ------------------------------------------------------------------ 보임 ↔ 숨김

    /** 지금 전환해도 되는가 — 조작 중(주소창·더보기·AI/번역 창)이거나 도는 중이면 아무것도 하지 않는다 */
    private boolean canToggle() {
        return floating && !animating && !holdOpen();
    }

    /**
     * 막대를 한 번에 숨기거나(show=false) 보인다(true) — 두 모드의 유일한 전환 입구.
     * 중간에서 멈추는 상태가 없고, 한 번에 하나만 돈다(도는 중이면 무시). 시간은 ⛶ 180ms·일반 190ms.
     */
    private void animateShown(boolean show) {
        if (!floating || a.topBar == null || a.bottomBar == null) return;
        if (animating || shown == show) return;
        shown = show;
        fromP = p;
        toP = show ? 0f : 1f;
        animStart = System.currentTimeMillis();
        animating = true;
        a.ui.removeCallbacks(step);
        onStep();   // 첫 걸음은 지금 바로 (같은 프레임에 움직이기 시작)
    }

    /** 애니메이션 한 걸음 — 남은 시간으로 진행도를 잇는다 (감속 곡선) */
    private void onStep() {
        if (!floating) {
            animating = false;
            return;
        }
        float t = Math.min(1f, (System.currentTimeMillis() - animStart) / (float) animMs());
        float e = 1f - (1f - t) * (1f - t);
        p = fromP + (toP - fromP) * e;
        applyP();
        if (t >= 1f) {
            p = toP;
            animating = false;
            applyP();
            scrollAcc = 0f;
            if (Pure.autoHideApplies(mode == Pure.MODE_IMMERSIVE)) {
                if (shown) resetAutoHide(); else stopAutoHide();
            }
            return;
        }
        a.ui.postDelayed(step, STEP_MS);
    }

    private int animMs() {
        return mode == Pure.MODE_IMMERSIVE ? ANIM_MS : NORMAL_MS;
    }

    /**
     * 막대 위치·보임을 지금 진행도로 맞춘다 — <b>translationY만</b> 만진다(레이아웃·웹뷰 크기 불변).
     * 숨김 거리는 `Pure.topHiddenY`(상태바 띠 밑으로) · `Pure.bottomHiddenY`(화면 아래로) 한 곳에서 계산하고,
     * 진행 막대는 상단 막대의 아래 끝을 따라가며 같이 옅어진다.
     */
    private void applyP() {
        if (!floating || a.topBar == null || a.bottomBar == null) return;
        int topH = barHeight(a.topBar, TOP_FALLBACK_DP);
        int bottomH = barHeight(a.bottomBar, BOTTOM_FALLBACK_DP);
        int sysTop = Math.max(0, a.sysInsets[1]);
        topHiddenPx = Pure.topHiddenY(topH, sysTop);
        bottomHiddenPx = Pure.bottomHiddenY(bottomH);
        int q = Math.round(Math.max(0f, Math.min(1f, p)) * 1000f);
        int tyTop = Pure.slideY(q, topHiddenPx);
        int tyBottom = Pure.slideY(q, bottomHiddenPx);
        a.topBar.setTranslationY(tyTop);
        a.bottomBar.setTranslationY(tyBottom);
        boolean vis = q < 1000;
        a.topBar.setVisibility(vis ? View.VISIBLE : View.INVISIBLE);   // 숨은 막대가 터치를 먹지 않게
        a.bottomBar.setVisibility(vis ? View.VISIBLE : View.INVISIBLE);
        if (a.progress != null && a.progress.getParent() == a.rootView) {
            a.progress.setTranslationY(topH + tyTop);   // 상단 막대의 아래 끝에 붙어 따라간다
            a.progress.setAlpha(1f - q / 1000f);
        }
        if (a.divider != null) a.divider.setAlpha(1f - q / 1000f);
        // ⛶의 제어창(비율·위치·나가기 ✕)이 내려온 주소창 아래로 비켜 앉는다
        if (mode == Pure.MODE_IMMERSIVE && a.video != null) {
            a.video.setBarShownInFullscreen(Math.round(-topHiddenPx * (1000 - q) / 1000f));
        }
        // AI·번역 창·읽어주기 줄의 아래 끝이 하단 7칸에 가리지 않게 그 높이만큼 비워 둔다 (2.0.25)
        int inset = mode == Pure.MODE_NORMAL ? bottomH : 0;
        if (a.translator != null) a.translator.setBottomInset(inset);
        if (a.reader != null) a.reader.setBottomInset(inset);
        // 확장(유튜브 이중 자막) 카드를 하단 툴바 바로 위에 붙인다 — 지금 보이는 높이만큼 (2.0.26)
        pushExtBottom(Pure.bottomVisiblePx(bottomH, q));
    }

    /**
     * 떠 있는 하단 툴바가 지금 웹 화면을 얼마나 덮고 있는지 확장에 알린다 (2.0.26).
     * 막대가 다 내려갔으면 0 → 유튜브 이중 자막 카드가 화면 맨 아래로 내려간다.
     * 판단은 `Pure.bottomVisiblePx` 한 곳, 전달은 `ExtensionHub`(값이 바뀔 때만 페이지에 넣는다).
     */
    private void pushExtBottom(int px) {
        if (a.extensions != null) a.extensions.setBottomInset(px);
    }

    // ------------------------------------------------------------------ 손가락·스크롤

    private void attach() {
        if (a.web != null && statusGuard == null) ensureStatusGuard();
        if (listenerOn || a.web == null) return;
        a.web.setOnScrollChangeListener((v, x, y, oldX, oldY) -> onScroll(y - oldY));
        // 1.0.122: 손가락은 `BrowserWebView.BgWebView.dispatchTouchEvent`가 onWebTouch로 넘긴다
        // (웹뷰의 OnTouchListener는 영상 SurfaceView 같은 자식이 손가락을 잡으면 MOVE가 안 왔다 — 제보 45578).
        listenerOn = true;
    }

    /**
     * 웹 화면의 손가락 — `BrowserWebView.BgWebView.dispatchTouchEvent`가 모든 사건을 넘긴다 (1.0.122).
     * ⛶는 아래로 24dp 끌면 나타내고, 일반 화면은 한 방향 26dp마다 한 번 보임 ↔ 숨김을 바꾼다.
     */
    void onWebTouch(MotionEvent e) {
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            touching = true;
            cancelledByEdge = false;
            horizontal = false;
            scrollAcc = 0f;
            downX = e.getX();
            downY = e.getY();
            dragReset = false;
            if (floating && shown) resetAutoHide();   // 나와 있는데 페이지를 다시 만지면 시간을 다시 센다 (1.0.112 · ⛶)
        } else if (action == MotionEvent.ACTION_POINTER_DOWN) {
            touching = false;
        } else if (action == MotionEvent.ACTION_MOVE) {
            if (Pure.twoFingers(e.getPointerCount())) {   // 확대·축소 손가락 — 막대 제스처 아님 (1.0.122)
                touching = false;
                return;
            }
            float y = e.getY();
            if (!touching && !cancelledByEdge) {
                // 플링·영상 레이어 등으로 ACTION_DOWN을 놓쳤어도 한 손가락 드래그를 복구한다
                touching = true;
                downX = e.getX();
                downY = y;
                dragReset = false;
                horizontal = false;
                scrollAcc = 0f;
            }
            if (touching) onDrag(e.getX(), y);
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            touching = false;
            cancelledByEdge = false;
            horizontal = false;
            scrollAcc = 0f;
        }
    }

    /**
     * 이번 손가락을 막대 제스처로 세지 않는다 (1.0.122) — 가장자리 스와이프(EdgeSwipe)가 손가락을 가져갔을 때
     * `BgWebView.dispatchTouchEvent`가 부른다. 그 뒤 MOVE가 막대를 잘못 내리지 않게 상태를 버린다.
     */
    void cancelTouch() {
        touching = false;
        cancelledByEdge = true;
        downX = 0f;
        downY = 0f;
        dragReset = false;
        horizontal = false;
        scrollAcc = 0f;
    }

    /** 손가락 움직임 판단 — ⛶는 아래로 24dp(보이기), 일반 화면은 데드존 26dp 한 방향(보이기·숨기기) */
    private void onDrag(float x, float y) {
        if (!floating) return;
        if (a.video != null && a.video.panning) return;   // 위치 조절 중에는 화면을 덮는 층이 따로 있다
        if (mode == Pure.MODE_IMMERSIVE) {
            // 위로 끌다가 손을 떼지 않고 아래로 되돌려도 24dp 넘으면 툴바가 나오게 기준점을 갱신한다
            downY = Pure.anchorY(downY, y);
            // y - downY > 0 = 손가락이 아래로 = 페이지를 위로 스크롤 (1.0.100에서 부호를 바로잡음)
            if (!Pure.showOnGesture(touching, y - downY, a.dp(Pure.SHOW_UP_DP))) return;
            if (shown) {   // 이미 나와 있으면 시간만 다시 센다 (1.0.112 — 위로 스크롤을 다시 올릴 때)
                if (!dragReset) {
                    dragReset = true;
                    resetAutoHide();
                }
                return;
            }
            animateShown(true);
            return;
        }
        // 일반 화면 (2.0.24 규칙 그대로) — 가로 스와이프는 이 제스처 전체를 무시
        if (horizontal) return;
        float dx = x - downX;
        float dy = y - downY;
        if (Pure.horizontal(dx, dy, a.dp(Pure.HORIZONTAL_DP))) {   // 인스타 사진 넘기기 등 — 수직 스크롤이 아니다
            horizontal = true;
            return;
        }
        if (!canToggle()) return;
        int dir = Pure.dragDir(dy, a.dp(Pure.DEADZONE_DP));
        if (dir == 0 || !Pure.shouldToggle(dir, shown)) return;
        downX = x;                    // 새 기준점 — 같은 제스처에서 또 26dp를 넘어야 다음 전환 (깜빡임 방지)
        downY = y;
        animateShown(dir > 0);
    }

    /**
     * 스크롤로 막대를 숨기고/다시 보인다.
     * <ul>
     *   <li>⛶ 전체 페이지 — 아래로 12dp 넘게 스크롤하면 숨는다(관성 포함). 올리는 일은 손가락(`onDrag`)만.</li>
     *   <li>일반 화면 — 손가락 기준으로 26dp 넘게 움직인 **한 번**만 전환하고(`Pure.dragDir`),
     *       페이지 맨 위에 닿으면 늘 보인다.</li>
     * </ul>
     */
    private void onScroll(int dy) {
        if (!floating || dy == 0) return;
        if (a.video != null && a.video.panning) return;
        if (!canToggle()) return;
        if (mode == Pure.MODE_IMMERSIVE) {
            if (!shown) return;   // ⛶에서 올리는 일은 손가락(onDrag)만 한다
            if (Pure.hideOnScroll(dy, a.dp(Pure.HIDE_DOWN_DP))) animateShown(false);
            return;
        }
        if (dy < 0 && Pure.atPageTop(a.web == null ? 0 : a.web.getScrollY())) {
            scrollAcc = 0f;
            if (!shown) animateShown(true);   // 페이지 맨 위까지 올라왔다 = 늘 보임
            return;
        }
        scrollAcc += -dy;                 // 손가락 기준 부호 (페이지를 아래로 = 손가락 위)
        int dir = Pure.dragDir(scrollAcc, a.dp(Pure.DEADZONE_DP));
        if (dir == 0) return;
        scrollAcc = 0f;
        if (Pure.shouldToggle(dir, shown)) animateShown(dir > 0);
    }

    // ------------------------------------------------------------------ 상태바 띠 (2.0.24)

    /**
     * 상태바 높이만큼의 불투명한 띠를 화면 맨 위에 둔다 (2.0.24 — 녹화 45718, 삼성 브라우저 방식).
     * 상단 막대가 올라가는 도중 주소 알약이 시계·배터리 위로 지나가도 이 띠가 그 위를 덮고,
     * 막대가 다 숨은 뒤에도 띠는 막대와 같은 표면색으로 남아 웹페이지 글자가 상태바 아이콘과 겹치지 않는다.
     * ⛶·진짜 전체화면(시스템 바를 숨기는 모드)에서는 띠를 치운다.
     */
    private void ensureStatusGuard() {
        if (statusGuard != null || a.rootView == null) return;
        statusGuard = new View(a);
        statusGuard.setBackgroundColor(a.color(R.color.surface));
        // topBar(8dp)보다 높은 elevation을 줘야 bringToFront와 무관하게 상태바 띠가 주소창 위를 확실히 덮는다
        statusGuard.setElevation(a.dp(9));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(0, a.sysInsets[1]), Gravity.TOP);
        a.rootView.addView(statusGuard, lp);
        syncStatusGuard();
    }

    /** 띠의 높이(상태바)와 보임을 지금 상태에 맞춘다 — 막대보다 위(나중 자식)에 두어 막대가 그 밑으로 들어간다 */
    private void syncStatusGuard() {
        if (statusGuard == null) return;
        int h = Math.max(0, a.sysInsets[1]);
        ViewGroup.LayoutParams lp = statusGuard.getLayoutParams();
        if (lp instanceof FrameLayout.LayoutParams && lp.height != h) {
            lp.height = h;
            statusGuard.setLayoutParams(lp);
        }
        boolean on = h > 0 && (a.video == null || !a.video.videoUiActive());
        statusGuard.setVisibility(on ? View.VISIBLE : View.GONE);
        if (on && floating) statusGuard.bringToFront();   // 상단 막대가 올라가도 시계·배터리 위를 덮는다
    }

    /** 막대 높이 (아직 화면에 놓이기 전이면 직접 재고, 그래도 0이면 fallbackDp) */
    private int barHeight(View bar, int fallbackDp) {
        if (bar == null) return a.dp(fallbackDp);
        int h = bar.getHeight();
        if (h <= 0) {
            int w = a.rootView != null && a.rootView.getWidth() > 0 ? a.rootView.getWidth() : a.dp(360);
            bar.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            h = bar.getMeasuredHeight();
        }
        return h > 0 ? h : a.dp(fallbackDp);
    }
}
