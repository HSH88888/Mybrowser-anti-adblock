package com.hsh.mybrowser;

import android.content.pm.ActivityInfo;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.widget.ImageView;

/**
 * ⛶ 제어창의 **화면 잠금 열쇠** (2.0.58, 사용자 요청 — 그림 45931, 밝기 단추 오른쪽).
 *
 * <p>사용자가 정한 규칙 그대로:
 * <ul>
 *   <li>열쇠를 <b>1초 이상</b> 누르면 잠김, 다시 1초 이상 누르면 풀림. 짧게 누르면 안내만.</li>
 *   <li>잠긴 동안 <b>화면 전체가 막힌다</b> — 영상·페이지·막대 스와이프·가장자리 스와이프 모두
 *       (`BrowserBars` 루트 `dispatchTouchEvent` → {@link #consume}). <b>열쇠만</b> 손가락이 닿는다.</li>
 *   <li>상단부(제어창 띠)를 누르면 제어창이 뜨는데 <b>열쇠 하나만</b> 보인다(`VideoControls.showControls`가 두 줄을 숨김).</li>
 *   <li>뒤로 가기도 막는다(`VideoControls.onBack` → 안내만). 폰의 볼륨 키·홈은 시스템 몫이라 그대로.</li>
 *   <li><b>열쇠로 풀 때까지 유지</b>(2.0.60, 사용자 요청 — 2.0.58의 "그 영상만"을 바꿈). 다음 영상·앱 나갔다 오기에도 그대로.
 *       단, 영상 화면이 아예 없어지면(유튜브가 전체화면을 닫고 ⛶로도 안 돌아갈 때) 열쇠를 띄울 곳이 없어 갇히므로 그때만 푼다.</li>
 *   <li><b>잠긴 동안 화면 회전도 막는다</b>(2.0.60) — 잠그는 순간 방향으로 `SCREEN_ORIENTATION_LOCKED`, 풀면 잠그기 전 값으로.
 *       잠긴 동안 다른 곳이 방향을 바꾸려 하면(`wantOrientation`) 고정은 두고 풀 때 쓸 값만 바꾼다.</li>
 * </ul>
 * 기능(Feature)이 아님 — `VideoControls`가 쥐고, 열쇠는 `FsLevels`의 동그라미 묶음 끝에 붙는다(같은 줄 나눔 규칙).
 */
final class FsLock {

    /** 계산만 (tests/FsLockCheck.java). ※ 안드로이드 클래스 넣지 말 것 */
    static final class Pure {
        private Pure() {
        }

        /** 잠그기·풀기에 필요한 누름 시간 (사용자: "1초 이상") */
        static final long HOLD_MS = 1000;

        /** 잠긴 동안 이 손가락을 막을까 — 열쇠 위에서 시작한 손가락만 통과 */
        static boolean blocks(boolean locked, boolean startedOnKey) {
            return locked && !startedOnKey;
        }

        /** 점(화면 좌표)이 상자 안인가 — 열쇠 누름 판정 */
        static boolean inside(float x, float y, int left, int top, int w, int h) {
            return w > 0 && h > 0 && x >= left && x < left + w && y >= top && y < top + h;
        }
    }

    private final MainActivity a;
    private final VideoControls vc;
    private ImageView key;
    private boolean locked = false;
    /** 잠그기 전 화면 방향 — 풀 때 되돌린다 (2.0.60) */
    private int savedOrientation = ActivityInfo.SCREEN_ORIENTATION_FULL_USER;
    private boolean fired;
    private boolean gestureOnKey;   // 잠긴 동안 지금 손가락이 열쇠에서 시작했나
    private final Runnable hold = this::onHold;

    FsLock(MainActivity a, VideoControls vc) {
        this.a = a;
        this.vc = vc;
    }

    boolean locked() {
        return locked;
    }

    /** 열쇠 동그라미 (제어창을 만들 때 한 번) */
    View build() {
        key = new ImageView(a);
        key.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        key.setPadding(a.dp(9), a.dp(9), a.dp(9), a.dp(9));
        key.setClickable(true);
        key.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    fired = false;
                    a.ui.removeCallbacks(vc.hideControls);   // 누르는 동안 제어창이 사라지지 않게
                    a.ui.removeCallbacks(hold);
                    a.ui.postDelayed(hold, Pure.HOLD_MS);
                    v.setPressed(true);
                    return true;
                case MotionEvent.ACTION_UP:
                    a.ui.removeCallbacks(hold);
                    v.setPressed(false);
                    if (!fired) a.toast(locked ? "열쇠를 1초 길게 누르면 잠금이 풀려요" : "열쇠를 1초 길게 누르면 화면이 잠겨요");
                    a.ui.post(vc::showControls);   // 3초 숨김을 다시 센다 — 터치 처리 밖에서 (2.0.59)
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    // 2.0.59: 잠그는 순간 열쇠 묶음이 다른 줄로 옮겨지며 '터치 취소'가 온다. 여기서 바로 showControls를
                    // 부르면 다시 옮기기 → 또 취소 → … 끝없이 반복돼 앱이 꺼졌다(2.0.58 StackOverflowError) → 다음 차례로 미룬다
                    a.ui.removeCallbacks(hold);
                    v.setPressed(false);
                    a.ui.post(vc::showControls);
                    return true;
                default:
                    return true;
            }
        });
        paint();
        return key;
    }

    /** 1초가 됐다 — 잠그기 ↔ 풀기 */
    private void onHold() {
        fired = true;
        if (key != null) key.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        if (locked) {
            unlock();
            a.toast("잠금을 풀었어요");
        } else {
            locked = true;
            // 2.0.60: 잠근 동안 화면 회전도 막는다 — 지금 방향 그대로 고정
            savedOrientation = a.getRequestedOrientation();
            a.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LOCKED);
            paint();
            vc.applyLock();
            a.toast("화면을 잠갔어요 · 열쇠를 1초 누르면 풀려요");
        }
    }

    /** 잠금 풀기 — 열쇠·나가기·다음 영상. 안 잠겼으면 아무 일 없음 */
    void unlock() {
        a.ui.removeCallbacks(hold);
        if (!locked) return;
        locked = false;
        gestureOnKey = false;
        a.setRequestedOrientation(savedOrientation);   // 2.0.60: 잠그기 전 방향으로
        paint();
        vc.applyLock();
    }

    /**
     * 화면 방향을 바꾸고 싶다(전체화면 나가기 등) — 잠겨 있으면 고정은 그대로 두고 풀 때 쓸 값만 바꾼다 (2.0.60).
     * 안 잠겼으면 바로 바꾼다.
     */
    void wantOrientation(int o) {
        if (locked) savedOrientation = o;
        else a.setRequestedOrientation(o);
    }

    /** 잠긴 동안 열쇠는 강조색 바탕 + 닫힌 자물쇠, 풀리면 다른 단추와 같은 검정 + 열린 자물쇠 */
    private void paint() {
        if (key == null) return;
        key.setImageResource(locked ? R.drawable.ic_lock : R.drawable.ic_lock_open);
        key.setColorFilter(locked ? a.onAccent() : Color.WHITE);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(locked ? a.accent() : 0x99000000);
        bg.setStroke(a.dp(1), 0x66FFFFFF);
        key.setBackground(bg);
        key.setContentDescription(locked ? "화면 잠금 풀기 (1초 길게 누르기)" : "화면 잠그기 (1초 길게 누르기)");
    }

    /**
     * 화면 맨 바깥(`BrowserBars` 루트)에서 모든 손가락을 먼저 본다 — 잠겼으면 열쇠에서 시작한 손가락만 내려보내고
     * 나머지는 여기서 먹는다(true). 손가락이 시작할 때(DOWN) 한 번 정하고 끝날 때까지 그대로.
     */
    boolean consume(MotionEvent ev) {
        if (!locked) return false;
        // 2.0.60 안전망: 어떤 길로든 영상 화면이 없어졌는데 잠금이 남았으면(열쇠를 띄울 곳이 없음) 풀고 터치를 돌려준다
        if (!vc.videoUiActive()) {
            unlock();
            return false;
        }
        if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) gestureOnKey = onKey(ev.getRawX(), ev.getRawY());
        return Pure.blocks(true, gestureOnKey);
    }

    private boolean onKey(float x, float y) {
        if (key == null || !key.isShown() || vc.fsControls == null || vc.fsControls.getAlpha() < 0.5f) return false;
        int[] at = new int[2];
        key.getLocationOnScreen(at);
        int pad = a.dp(6);   // 손가락이 살짝 벗어나도 열쇠로
        return Pure.inside(x, y, at[0] - pad, at[1] - pad, key.getWidth() + pad * 2, key.getHeight() + pad * 2);
    }
}
