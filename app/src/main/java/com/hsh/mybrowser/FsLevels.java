package com.hsh.mybrowser;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * ⛶ 제어창의 동그란 **🔊 소리 · ☀ 밝기** 단추 (2.0.57, 사용자 요청 — 그림 45927, `나가기 ✕` 옆 동그라미 둘).
 *
 * <p>누르면 단추 바로 아래에 **세로 막대**가 내려와 손가락으로 올리고 내린다. 같은 단추를 다시 누르거나,
 * 마지막으로 만지고 2.5초가 지나면 닫힌다. 막대가 떠 있는 동안은 제어창 3초 자동 숨김을 멈추고
 * (`VideoControls.holdListForList` — 비율·배속 목록과 같은 길), 뒤로 가기는 막대부터 닫는다.
 * <ul>
 *   <li><b>소리</b> = 폰의 **미디어 볼륨** 그대로(`AudioManager.STREAM_MUSIC`, 볼륨 키와 같은 값). 시스템 볼륨 창은 띄우지 않는다
 *       (전체화면 위에 겹치므로 — 플래그 0).</li>
 *   <li><b>밝기</b> = **이 앱 창만**(`WindowManager.LayoutParams.screenBrightness`). 폰 전체 밝기 설정은 건드리지 않고 권한도 필요 없다.
 *       전체화면·⛶를 완전히 나가면 원래대로(`resetBrightness`, `VideoControls`의 나가기 두 곳).</li>
 * </ul>
 * 자리: 제어창 1줄 끝(`나가기 ✕` 옆). 폴드 전면(약 344dp)처럼 1줄에 안 들어가면 **아래 새 줄**로(`place`, 제어창이 뜰 때마다 다시 잰다).
 * 기능(Feature)이 아님 — `VideoControls`가 쥐고 쓴다(`VideoQuality`와 같은 방식, MainActivity 0줄).
 */
final class FsLevels {

    /** 계산만 (tests/FsLevelsCheck.java). ※ 안드로이드 클래스 넣지 말 것 */
    static final class Pure {
        private Pure() {
        }

        /** 밝기 최저값 — 0이면 화면이 꺼진 것처럼 보여 다시 찾기 어렵다 */
        static final float MIN_BRIGHT = 0.02f;
        static final int SOUND = 0, BRIGHT = 1;

        static float clamp01(float f) {
            if (!(f > 0f)) return 0f;   // NaN 포함
            return Math.min(1f, f);
        }

        /** 막대 위치(0~1) → 볼륨 단계 (0~max) */
        static int volIndex(float frac, int max) {
            if (max <= 0) return 0;
            return Math.round(clamp01(frac) * max);
        }

        /** 볼륨 단계 → 막대 위치 */
        static float volFrac(int idx, int max) {
            if (max <= 0) return 0f;
            return clamp01(idx / (float) max);
        }

        /** 막대 위치 → 창 밝기 (MIN_BRIGHT ~ 1) */
        static float brightness(float frac) {
            return Math.max(MIN_BRIGHT, clamp01(frac));
        }

        /** 처음 막대 위치 — 이 창에 이미 밝기를 걸었으면 그 값, 아니면 폰 밝기(0~systemMax) */
        static float startBrightness(float window, int system, int systemMax) {
            if (window >= 0f) return clamp01(window);
            if (systemMax <= 0 || system < 0) return 0.5f;
            return clamp01(system / (float) systemMax);
        }

        /** 1줄 끝에 둘 수 있나 — 줄 폭 + 단추 묶음 폭이 한계 안 */
        static boolean fitsRow(int rowW, int extraW, int limit) {
            return rowW + extraW <= limit;
        }

        static int percent(float frac) {
            return Math.round(clamp01(frac) * 100f);
        }
    }

    private static final int PANEL_W_DP = 56, PANEL_H_DP = 200, PANEL_MIN_H_DP = 120;
    private static final long CLOSE_MS = 2500;

    private final MainActivity a;
    private final VideoControls vc;
    private LinearLayout group;          // 동그란 단추 둘
    private View soundBtn, brightBtn;
    private LinearLayout panel;          // 세로 막대 카드 (a.overlay 위)
    private LevelBar bar;
    private TextView label;
    private int kind = -1;
    private boolean brightSet = false;
    private boolean placing = false;     // place 안에서 다시 place가 불리면 건너뜀 (2.0.59)   // 이 창에 밝기를 걸었나 (나갈 때 되돌릴지)
    private final Runnable autoClose = () -> close(true);

    FsLevels(MainActivity a, VideoControls vc) {
        this.a = a;
        this.vc = vc;
    }

    /** 단추 둘 + 끝에 붙일 것(화면 잠금 열쇠, 2.0.58) — 제어창을 만들 때 한 번 */
    View build(View tail) {
        group = new LinearLayout(a);
        group.setOrientation(LinearLayout.HORIZONTAL);
        group.setGravity(Gravity.CENTER_VERTICAL);
        soundBtn = circle(R.drawable.ic_speaker, "소리 조절");
        brightBtn = circle(R.drawable.ic_brightness, "밝기 조절");
        soundBtn.setOnClickListener(v -> toggle(Pure.SOUND, v));
        brightBtn.setOnClickListener(v -> toggle(Pure.BRIGHT, v));
        LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(a.dp(38), a.dp(38));
        l1.leftMargin = a.dp(3);
        l1.rightMargin = a.dp(3);
        group.addView(soundBtn, l1);
        LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(a.dp(38), a.dp(38));
        l2.leftMargin = a.dp(3);
        l2.rightMargin = a.dp(3);
        group.addView(brightBtn, l2);
        if (tail != null) {
            // 2.0.58: 밝기 오른쪽 = 화면 잠금 열쇠 (사용자 그림 45931). 같은 묶음이라 줄 나눔도 같이 따라간다
            LinearLayout.LayoutParams l3 = new LinearLayout.LayoutParams(a.dp(38), a.dp(38));
            l3.leftMargin = a.dp(3);
            l3.rightMargin = a.dp(3);
            group.addView(tail, l3);
        }
        return group;
    }

    /** 제어창 알약과 같은 바탕(반투명 검정 + 흰 테두리)의 동그라미 */
    private View circle(int icon, String desc) {
        ImageView b = new ImageView(a);
        b.setImageResource(icon);
        b.setColorFilter(Color.WHITE);
        b.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        b.setPadding(a.dp(9), a.dp(9), a.dp(9), a.dp(9));
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(0x99000000);
        bg.setStroke(a.dp(1), 0x66FFFFFF);
        b.setBackground(bg);
        b.setContentDescription(desc);
        b.setClickable(true);
        return b;
    }

    /**
     * 제어창이 뜰 때마다 자리를 정한다 — 1줄 끝에 들어가면 그 자리, 아니면 제어창 맨 아래 새 줄.
     * (다시 붙이기 전에 예전 부모에서 떼어 낸다 — 이미 부모가 있는 뷰를 addView하면 앱이 꺼진다, 2.0.46)
     */
    void place(LinearLayout row1, LinearLayout controls, boolean locked, View last) {
        if (group == null || placing) return;
        // 2.0.59: 다시 들어오지 않게 — 묶음을 떼면 손가락이 닿아 있던 열쇠에 '터치 취소'가 가고, 그 처리가 다시
        // showControls → place로 들어와 또 떼는 일이 끝없이 반복돼 앱이 꺼졌다(StackOverflowError, 2.0.58 잠금 순간)
        placing = true;
        try {
            // 2.0.58: 화면이 잠겼으면 열쇠만 — 소리·밝기는 숨기고, 두 줄이 숨은 제어창에 묶음만 따로 한 줄
            int vis = locked ? View.GONE : View.VISIBLE;
            soundBtn.setVisibility(vis);
            brightBtn.setVisibility(vis);
            ViewGroup target;
            int top = 0;
            if (locked) {
                close(false);
                target = controls;
            } else {
                int spec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED);
                row1.measure(spec, spec);
                group.measure(spec, spec);
                int rowW = row1.getMeasuredWidth();
                if (group.getParent() == row1) rowW -= group.getMeasuredWidth();   // 이미 1줄에 있으면 그 몫을 빼고 잰다
                int screen = a.rootView != null && a.rootView.getWidth() > 0
                        ? a.rootView.getWidth() : a.getResources().getDisplayMetrics().widthPixels;
                if (Pure.fitsRow(rowW, group.getMeasuredWidth(), screen - a.dp(16))) {
                    target = row1;
                } else {
                    target = controls;
                    top = a.dp(6);
                }
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = top;
            // 2.0.59: 이미 그 자리면 떼지 않는다 (여백만 맞춤) — 필요할 때만 옮긴다
            if (group.getParent() == target) {
                group.setLayoutParams(lp);
                return;
            }
            ViewParent old = group.getParent();
            if (old instanceof ViewGroup) ((ViewGroup) old).removeView(group);
            // 2.0.66: 새 줄로 갈 때는 `나가기` 줄(last) 바로 위에 — 나가기는 늘 맨 아래 혼자
            int at = target == controls && last != null && last.getParent() == controls
                    ? controls.indexOfChild(last) : -1;
            target.addView(group, at, lp);
        } finally {
            placing = false;
        }
    }

    boolean isOpen() {
        return panel != null && panel.getParent() != null;
    }

    private void toggle(int k, View anchor) {
        if (isOpen() && kind == k) {
            close(true);
            return;
        }
        open(k, anchor);
    }

    private void open(int k, View anchor) {
        boolean wasOpen = isOpen();
        removePanel();
        kind = k;
        if (!wasOpen) vc.holdListForList();   // 막대가 떠 있는 동안 제어창 3초 숨김 멈춤
        buildPanel();
        FrameLayout ov = a.overlay;
        if (ov == null) return;

        int[] at = new int[2], base = new int[2];
        anchor.getLocationInWindow(at);
        ov.getLocationInWindow(base);
        int ovW = ov.getWidth() > 0 ? ov.getWidth() : a.getResources().getDisplayMetrics().widthPixels;
        int ovH = ov.getHeight() > 0 ? ov.getHeight() : a.getResources().getDisplayMetrics().heightPixels;
        int w = a.dp(PANEL_W_DP);
        int x = at[0] - base[0] + anchor.getWidth() / 2 - w / 2;
        x = Math.max(a.dp(8), Math.min(x, ovW - w - a.dp(8)));
        int y = at[1] - base[1] + anchor.getHeight() + a.dp(8);
        // 가로로 낮은 화면(폴드 전면 가로)에서도 막대가 화면 안에 들어가게 — 높이를 줄이고, 그래도 모자라면 위로 올린다
        int h = Math.min(a.dp(PANEL_H_DP), ovH - y - a.dp(12));
        if (h < a.dp(PANEL_MIN_H_DP)) {
            h = Math.min(a.dp(PANEL_MIN_H_DP), Math.max(a.dp(60), ovH - a.dp(24)));
            y = Math.max(a.dp(8), ovH - h - a.dp(12));
        }
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(w, h, Gravity.TOP | Gravity.START);
        lp.leftMargin = x;
        lp.topMargin = y;
        ov.addView(panel, lp);
        show(kind == Pure.SOUND ? soundFrac() : brightFrac());
        scheduleClose();
    }

    private void buildPanel() {
        panel = new LinearLayout(a);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setGravity(Gravity.CENTER_HORIZONTAL);
        panel.setPadding(a.dp(6), a.dp(8), a.dp(6), a.dp(10));
        panel.setClickable(true);   // 막대 둘레를 눌러도 아래 영상으로 내려가지 않게
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xCC000000);
        bg.setStroke(a.dp(1), 0x66FFFFFF);
        bg.setCornerRadius(a.dp(20));
        panel.setBackground(bg);

        label = new TextView(a);
        label.setTextColor(Color.WHITE);
        label.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        label.setTypeface(Typeface.DEFAULT_BOLD);
        label.setGravity(Gravity.CENTER);
        label.setMaxLines(2);   // "소리" + "60%" 두 줄
        panel.addView(label, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        bar = new LevelBar(a);
        bar.listener = this::onBar;
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(a.dp(30), 0, 1f);
        blp.topMargin = a.dp(6);
        panel.addView(bar, blp);
    }

    private void onBar(float frac) {
        if (kind == Pure.SOUND) {
            AudioManager am = (AudioManager) a.getSystemService(Context.AUDIO_SERVICE);
            if (am != null) {
                int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                int idx = Pure.volIndex(frac, max);
                try {
                    am.setStreamVolume(AudioManager.STREAM_MUSIC, idx, 0);   // 0 = 시스템 볼륨 창을 띄우지 않음
                } catch (RuntimeException ignored) {
                    // 방해 금지 등으로 막히면 그대로 둔다 (막대만 움직이고 소리는 폰이 정한 대로)
                }
                show(Pure.volFrac(idx, max));
            }
        } else {
            WindowManager.LayoutParams lp = a.getWindow().getAttributes();
            lp.screenBrightness = Pure.brightness(frac);
            a.getWindow().setAttributes(lp);
            brightSet = true;
            show(Pure.brightness(frac));
        }
        scheduleClose();
    }

    private void show(float frac) {
        if (bar != null) bar.setValue(frac);
        if (label != null) label.setText((kind == Pure.SOUND ? "소리\n" : "밝기\n") + Pure.percent(frac) + "%");
    }

    private float soundFrac() {
        AudioManager am = (AudioManager) a.getSystemService(Context.AUDIO_SERVICE);
        if (am == null) return 0f;
        return Pure.volFrac(am.getStreamVolume(AudioManager.STREAM_MUSIC), am.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
    }

    private float brightFrac() {
        float win = a.getWindow().getAttributes().screenBrightness;
        int sys = -1;
        try {
            sys = Settings.System.getInt(a.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS);
        } catch (Settings.SettingNotFoundException ignored) {
            // 못 읽으면 가운데(50%)에서 시작
        }
        return Pure.startBrightness(win, sys, 255);
    }

    private void scheduleClose() {
        a.ui.removeCallbacks(autoClose);
        a.ui.postDelayed(autoClose, CLOSE_MS);
    }

    private void removePanel() {
        a.ui.removeCallbacks(autoClose);
        if (panel != null) {
            ViewParent p = panel.getParent();
            if (p instanceof ViewGroup) ((ViewGroup) p).removeView(panel);
        }
        panel = null;
        bar = null;
        label = null;
    }

    /** 막대를 닫는다 — release면 제어창 3초 타이머를 다시 센다(누르거나 뒤로 가기·시간이 다 됐을 때) */
    void close(boolean release) {
        boolean was = isOpen();
        removePanel();
        kind = -1;
        if (!was) return;
        if (release) vc.releaseListAfterList();
        else vc.dropHold();
    }

    /** 제어창을 통째로 숨길 때 (나가기·진입 정리) — 타이머를 다시 세지 않는다 */
    void closeQuietly() {
        close(false);
    }

    /** 전체화면·⛶를 완전히 나갔다 — 이 창에 건 밝기를 폰 밝기로 되돌린다 */
    void resetBrightness() {
        if (!brightSet) return;
        brightSet = false;
        WindowManager.LayoutParams lp = a.getWindow().getAttributes();
        lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
        a.getWindow().setAttributes(lp);
    }

    /** 세로 막대 — 아래가 0, 위가 1. 손가락을 대거나 끌면 그 높이로 */
    static final class LevelBar extends View {
        interface Listener {
            void onChange(float frac);
        }

        Listener listener;
        private float value = 0f;
        private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();

        LevelBar(Context c) {
            super(c);
            track.setColor(0x55FFFFFF);
            fill.setColor(Color.WHITE);
        }

        void setValue(float v) {
            value = Pure.clamp01(v);
            invalidate();
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), rad = w / 2f;
            r.set(0, 0, w, h);
            c.drawRoundRect(r, rad, rad, track);
            float top = h - h * value;
            if (value > 0f) {
                r.set(0, Math.min(top, h - w), w, h);   // 아주 작아도 동그란 끝이 보이게
                c.drawRoundRect(r, rad, rad, fill);
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            int act = e.getActionMasked();
            if (act == MotionEvent.ACTION_DOWN || act == MotionEvent.ACTION_MOVE) {
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                float h = Math.max(1, getHeight());
                float v = Pure.clamp01(1f - e.getY() / h);
                setValue(v);
                if (listener != null) listener.onChange(v);
                return true;
            }
            return act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL || super.onTouchEvent(e);
        }
    }
}
