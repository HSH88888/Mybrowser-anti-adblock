package com.hsh.mybrowser;

import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

/**
 * 좌·우 가장자리 스와이프로 뒤로/앞으로 가기 (1.0.96 → 감지 폭 72dp, 1.0.98).
 *
 * <ul>
 *   <li>왼쪽 끝 <b>72dp</b> 안에서 시작해 <b>오른쪽으로</b> 밀면 뒤로(`web.canGoBack()`),
 *       오른쪽 끝 <b>72dp</b> 안에서 <b>왼쪽으로</b> 밀면 앞으로(`web.canGoForward()`).</li>
 *   <li>1.0.96은 24dp였는데, 갤럭시의 시스템 제스처 내비게이션이 화면 맨 끝 약 24dp를 먼저 가져가서
 *       앱에 터치가 거의 오지 않았다(사용자 신고 2026-11-21 "손가락 하나로 좌에서 우로 쓸어도 전페이지 이동이 안 되네").
 *       그래서 감지 폭을 72dp로 넓혀 시스템 영역 바로 안쪽(24~72dp)에서 밀어도 잡히게 했다.</li>
 *   <li>가로 이동이 세로의 1.5배보다 클 때만 가져간다(`dx > |dy| * 1.5`) — 페이지의 가로 스크롤·사진 넘기기와
 *       겹치지 않게. 12dp 넘게 움직이기 전에는 웹뷰가 그대로 쓴다(탭·세로 스크롤이 먼저).</li>
 *   <li>임계 거리 72dp를 넘겨 놓으면 이동 + 햅틱, 못 넘기면 취소. 손가락을 따라 반투명 둥근 뱃지(← / →)가 뜬다.</li>
 *   <li>홈 화면·뒤로/앞으로 갈 페이지가 없을 때는 아예 시작하지 않는다.</li>
 * </ul>
 *
 * <p><b>가로채는 자리</b>: 웹뷰 자신의 `dispatchTouchEvent`(`BrowserWebView.BgWebView`)가 {@link #onTouch}를 부른다.
 * 부모 ViewGroup의 onInterceptTouchEvent를 쓰지 않는 이유 — 웹뷰는 스크롤·확대를 시작할 때 스스로
 * `requestDisallowInterceptTouchEvent(true)`를 걸어 부모의 가로채기를 막을 수 있다.
 * 처음(DOWN)·아직 아닌 MOVE는 웹뷰에 그대로 넘기고(PASS), 스와이프로 판정된 순간부터 가져가며(GRAB → 그 뒤 TAKEN)
 * 가져갈 때 웹뷰에는 ACTION_CANCEL을 보내 스크롤·길게 누르기를 깔끔히 끊는다. DOWN부터 먹지 않으므로
 * 가장자리에 걸친 탭도 그대로 동작한다.
 *
 * <p>시스템 제스처 내비게이션 영역은 건드리지 않는다(제외 영역을 잡지 않음) — 그 영역의 터치는 원래 앱에
 * 오지 않고, 앱에 오는 터치만 이 스와이프로 쓴다. 앱 안에서는 BackInvokedCallback이 그대로 살아 있다.
 */
final class EdgeSwipe implements Feature {

    final MainActivity a;

    EdgeSwipe(MainActivity a) {
        this.a = a;
    }

    /** @return PASS 웹뷰에 그대로 · GRAB 지금부터 가져감(웹뷰에 취소를 보낼 차례) · TAKEN 계속 가져감 */
    static final int PASS = 0, GRAB = 1, TAKEN = 2;

    // ------------------------------------------------------------------ 안드로이드 없이 도는 부분

    /**
     * 가장자리·방향 판단 (tests/EdgeSwipeCheck.java가 일반 자바로 돌림).
     * ※ 안드로이드 클래스를 넣지 말 것 (CLAUDE.md 함정: ClassFormatError)
     */
    static final class Pure {
        private Pure() {
        }

        static final int NONE = 0, BACK = 1, FORWARD = 2;

        /** 가장자리 폭 (dp) — 시스템 제스처 영역(약 24dp)보다 넓게 잡아 그 안쪽에서 밀어도 잡히게 (1.0.98: 24 → 72) */
        static final int EDGE_DP = 72;
        /** 이만큼 넘겨 놓아야 이동 (dp) */
        static final int TRIGGER_DP = 72;
        /** 이만큼은 움직여야 스와이프로 봄 (dp) */
        static final int SLOP_DP = 12;
        /** 수평이 수직보다 이 배수보다 커야 가로챈다 */
        static final float RATIO = 1.5f;

        /** 시작 지점이 어느 가장자리인지 → BACK(왼쪽) · FORWARD(오른쪽) · NONE(가운데) */
        static int edgeAt(float x, float width, int edgePx) {
            if (width <= 0 || edgePx <= 0) return NONE;
            if (x <= edgePx) return BACK;
            if (x >= width - edgePx) return FORWARD;
            return NONE;
        }

        /**
         * 이번 움직임을 스와이프로 볼지: 그 가장자리의 방향으로, 가로로 slopPx 이상 +
         * 세로 움직임의 1.5배보다 크게 움직였을 때.
         */
        static boolean isSwipe(int dir, float dx, float dy, int slopPx) {
            if (dir == NONE) return false;
            float ax = Math.abs(dx), ay = Math.abs(dy);
            if (ax < Math.max(1, slopPx)) return false;
            if (ax <= ay * RATIO) return false;
            return dir == BACK ? dx > 0 : dx < 0;
        }

        /** 세로로 더 많이 움직였거나 반대 방향으로 갔으면 후보를 버린다 (페이지 스크롤·사진 넘기기) */
        static boolean abandons(int dir, float dx, float dy, int slopPx) {
            if (dir == NONE) return true;
            float s = Math.max(1, slopPx);
            if (Math.abs(dy) > s && Math.abs(dy) > Math.abs(dx)) return true;
            return dir == BACK ? dx < -s : dx > s;
        }

        /** 놓을 때 이동할지 (임계 거리를 넘겼는지) */
        static boolean commits(int dir, float dx, int triggerPx) {
            if (dir == NONE) return false;
            float ax = Math.abs(dx);
            return ax >= Math.max(1, triggerPx) && (dir == BACK ? dx > 0 : dx < 0);
        }

        /** 뱃지 글자 — 왼쪽 가장자리는 뒤로(←), 오른쪽 가장자리는 앞으로(→) */
        static String badge(int dir) {
            return dir == BACK ? "←" : dir == FORWARD ? "→" : "";
        }

        /** 0~1 진행도 (뱃지 진하기·크기) */
        static float progress(float dx, int triggerPx) {
            if (triggerPx <= 0) return 1f;
            return Math.min(1f, Math.abs(dx) / triggerPx);
        }
    }

    // ------------------------------------------------------------------ 상태

    private int dir = Pure.NONE;
    private boolean swiping = false;
    private boolean grabbed = false;  // 웹뷰에 취소를 이미 보냈는지
    private boolean ready = false;    // 임계 거리를 넘겨 놓음 (햅틱·색을 한 번만)
    private float downX, downY;
    private float offX, offY;         // 웹뷰 왼쪽 위 → 루트 왼쪽 위 (스와이프 시작 때 한 번)
    private TextView badge;

    // ------------------------------------------------------------------ 웹뷰 터치 훅

    /**
     * `BgWebView.dispatchTouchEvent`가 부른다. 웹뷰에 넘길지(PASS)·가져갈지(GRAB·TAKEN)만 돌려준다.
     */
    int onTouch(MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                start(ev);
                return PASS;                       // DOWN은 웹뷰가 받아야 탭·스크롤이 산다
            case MotionEvent.ACTION_MOVE:
                return move(ev);
            case MotionEvent.ACTION_UP: {
                boolean took = swiping;
                if (swiping) finish(ev);
                reset();
                return took ? TAKEN : PASS;
            }
            case MotionEvent.ACTION_CANCEL: {
                boolean took = swiping;
                cancel();
                return took ? TAKEN : PASS;
            }
            default:
                return PASS;
        }
    }

    private void start(MotionEvent ev) {
        reset();
        if (a.web == null || a.web.getWidth() <= 0) return;
        if (MainActivity.isHome(a.currentUrl)) return;   // 홈 화면은 그대로
        int d = Pure.edgeAt(ev.getX(), a.web.getWidth(), a.dp(Pure.EDGE_DP));
        if (d == Pure.NONE) return;                       // 가운데에서 시작 — 페이지 몫
        if (d == Pure.BACK && !a.web.canGoBack()) return;
        if (d == Pure.FORWARD && !a.web.canGoForward()) return;
        dir = d;
        downX = ev.getX();
        downY = ev.getY();
        int[] web = new int[2], root = new int[2];
        a.web.getLocationOnScreen(web);
        a.rootView.getLocationOnScreen(root);
        offX = web[0] - root[0];
        offY = web[1] - root[1];
    }

    private int move(MotionEvent ev) {
        if (dir == Pure.NONE) return PASS;
        if (ev.getPointerCount() > 1) {   // 두 손가락(확대·축소)이면 가로채지 않는다
            if (swiping) {
                cancel();
                return TAKEN;
            }
            dir = Pure.NONE;
            return PASS;
        }
        float dx = ev.getX() - downX, dy = ev.getY() - downY;
        if (!swiping) {
            if (Pure.isSwipe(dir, dx, dy, a.dp(Pure.SLOP_DP))) {
                swiping = true;
                a.web.cancelLongPress();   // 길게 누르기 예약을 함께 끊는다 (취소와 두 그물)
                showBadge();
            } else if (Pure.abandons(dir, dx, dy, a.dp(Pure.SLOP_DP))) {
                dir = Pure.NONE;
                return PASS;
            } else {
                return PASS;               // 아직 웹뷰 것
            }
        }
        drawBadge(ev, dx);
        if (grabbed) return TAKEN;
        grabbed = true;
        return GRAB;                       // 웹뷰에는 취소를 보내고 여기서부터 우리가 받는다
    }

    private void finish(MotionEvent ev) {
        float dx = ev.getX() - downX;
        boolean go = Pure.commits(dir, dx, a.dp(Pure.TRIGGER_DP));
        hideBadge();
        if (!go) return;
        haptic(HapticFeedbackConstants.VIRTUAL_KEY);
        if (dir == Pure.BACK) {
            if (a.web.canGoBack()) a.web.goBack();
        } else if (dir == Pure.FORWARD) {
            if (a.web.canGoForward()) a.web.goForward();
        }
    }

    private void cancel() {
        hideBadge();
        reset();
    }

    private void reset() {
        dir = Pure.NONE;
        swiping = false;
        grabbed = false;
        ready = false;
    }

    /** 페이지가 바뀌면 남아 있는 뱃지를 지운다 */
    @Override
    public void onUrlChanged(String url) {
        cancel();
    }

    // ------------------------------------------------------------------ 손가락을 따라오는 뱃지

    private void showBadge() {
        if (badge == null) {
            badge = new TextView(a);
            badge.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 22);
            badge.setTypeface(Typeface.DEFAULT_BOLD);
            badge.setGravity(Gravity.CENTER);
            badge.setClickable(false);
            badge.setFocusable(false);
            badge.setElevation(a.dp(6));
            int s = a.dp(52);
            a.rootView.addView(badge, new FrameLayout.LayoutParams(s, s));
        }
        badge.animate().cancel();
        badge.bringToFront();
        ready = false;
        badge.setText(Pure.badge(dir));
        badge.setTextColor(Color.WHITE);
        badge.setBackground(oval(0x66000000));
        badge.setAlpha(0f);
        badge.setScaleX(0.75f);
        badge.setScaleY(0.75f);
        badge.setVisibility(View.VISIBLE);
    }

    private void drawBadge(MotionEvent ev, float dx) {
        if (badge == null) return;
        int s = a.dp(52);
        float x = offX + ev.getX() - s / 2f;
        float y = offY + ev.getY() - s / 2f;
        int w = a.rootView.getWidth(), h = a.rootView.getHeight();
        if (w > 0) x = Math.max(a.dp(4), Math.min(w - s - a.dp(4), x));
        if (h > 0) y = Math.max(a.dp(4), Math.min(h - s - a.dp(4), y));
        badge.setX(x);
        badge.setY(y);
        float p = Pure.progress(dx, a.dp(Pure.TRIGGER_DP));
        badge.setAlpha(0.35f + 0.65f * p);
        badge.setScaleX(0.75f + 0.35f * p);
        badge.setScaleY(0.75f + 0.35f * p);
        boolean nowReady = p >= 1f;
        if (nowReady != ready) {
            ready = nowReady;
            badge.setBackground(oval(nowReady ? (0xEE000000 | (a.accent() & 0x00FFFFFF)) : 0x66000000));
            badge.setTextColor(nowReady ? a.onAccent() : Color.WHITE);
            if (nowReady) haptic(HapticFeedbackConstants.CLOCK_TICK);
        }
    }

    private void hideBadge() {
        if (badge == null || badge.getVisibility() != View.VISIBLE) return;
        badge.animate().alpha(0f).setDuration(120).withEndAction(() -> {
            if (badge != null) badge.setVisibility(View.INVISIBLE);
        }).start();
    }

    private GradientDrawable oval(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        return g;
    }

    private void haptic(int kind) {
        a.rootView.performHapticFeedback(kind);
    }
}
