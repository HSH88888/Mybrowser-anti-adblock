package com.hsh.mybrowser;

import android.app.ActivityManager;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.system.Os;
import android.system.OsConstants;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

import java.io.BufferedReader;
import java.io.FileReader;

/**
 * 📊 부하 표시 (2.0.74, 사용자 요청 "음장 효과가 폰에 부하를 얼마나 주는지 알게 CPU·램을 작게") —
 * 더보기 › 영상 `부하 표시`를 켜 두면 <b>영상이 재생되는 동안에만</b> 화면 왼쪽 위에 작은 반투명 한 줄:
 * {@code CPU 12% · RAM 6.2/11.6GB · 앱 410MB · 끊김 0}.
 *
 * <ul>
 *   <li><b>CPU</b> = 이 앱 본체 프로세스가 쓴 CPU 시간 ÷ (지난 시간 × 코어 수). 휴대폰 전체 CPU는 안드로이드 8부터
 *       앱이 읽을 수 없고, 웹 페이지(렌더러) 프로세스도 다른 프로세스라 못 읽는다 — 그래서 아래 '끊김'을 같이 보인다.</li>
 *   <li><b>RAM</b> = 휴대폰 전체 사용/전체 (ActivityManager.MemoryInfo) · <b>앱</b> = 본체 프로세스 상주 메모리(/proc/self/statm).</li>
 *   <li><b>끊김</b> = 지난 1초 동안 페이지 영상이 버린 프레임 수(getVideoPlaybackQuality) — 페이지 쪽 부담(음장 효과 등)이 여기 보인다.</li>
 * </ul>
 * 1초에 한 번만 읽고, 멈춤·꺼짐·앱이 뒤로 가면 측정도 멈춘다(기본 꺼짐 — 켜지 않으면 아무것도 하지 않음).
 * 표시는 누를 수 없는 글자(터치는 아래로 그대로 지나감). 화면에 붙일 때는 rootView 맨 위에 <b>한 번만</b> addView
 * (이미 부모가 있으면 다시 붙이지 않는다 — 2.0.46 교훈).
 */
final class LoadMeter implements Feature {
    final MainActivity a;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private TextView label;
    private boolean running;
    private long lastWall, lastCpu;
    private int lastDropped = -1;
    private int droppedPerSec;
    /** 앱이 앞에 있는지 (onResume ~ onPause) — 뒤에 있는 동안(백그라운드 재생)은 재지 않는다 */
    private boolean resumed = true;

    LoadMeter(MainActivity a) {
        this.a = a;
    }

    // ------------------------------------------------------------------ 안드로이드 없이 도는 부분

    /** 계산·글자 (tests/LoadMeterCheck.java). ※ 안드로이드 클래스 넣지 말 것 */
    static final class Pure {
        private Pure() {
        }

        /** 갱신 간격 */
        static final long TICK_MS = 1000;

        /** 지금 보여야 하는지 — 켜짐 + 영상 재생 중 + 앱이 앞에 있음 */
        static boolean shown(boolean on, boolean playing, boolean resumed) {
            return on && playing && resumed;
        }

        /**
         * CPU 퍼센트 (휴대폰 전체 코어 대비, 0~100으로 자름).
         * @param cpuMs 지난 측정 뒤로 이 프로세스가 쓴 CPU 시간
         * @param wallMs 지난 측정 뒤로 흐른 시간
         */
        static int cpuPercent(long cpuMs, long wallMs, int cores) {
            if (wallMs <= 0 || cores <= 0 || cpuMs < 0) return 0;
            long p = Math.round(cpuMs * 100.0 / (wallMs * (double) cores));
            return (int) Math.max(0, Math.min(100, p));
        }

        /** 버린 프레임 증가분 — 처음(-1)이거나 영상이 바뀌어 값이 줄면 0 */
        static int droppedDelta(int before, int now) {
            if (before < 0 || now < before) return 0;
            return now - before;
        }

        /** "6.2/11.6GB" — 바이트 */
        static String gb(long used, long total) {
            return String.format(java.util.Locale.ROOT, "%.1f/%.1fGB", used / 1073741824.0, total / 1073741824.0);
        }

        /** 한 줄 글자 — 모르는 값(음수)은 빼고 */
        static String line(int cpu, long ramUsed, long ramTotal, long appBytes, int dropped) {
            StringBuilder sb = new StringBuilder();
            sb.append("CPU ").append(cpu).append('%');
            if (ramTotal > 0 && ramUsed >= 0) sb.append(" · RAM ").append(gb(ramUsed, ramTotal));
            if (appBytes > 0) sb.append(" · 앱 ").append(Math.round(appBytes / 1048576.0)).append("MB");
            if (dropped >= 0) sb.append(" · 끊김 ").append(dropped);
            return sb.toString();
        }

        /** "41 2" 같은 statm 한 줄에서 상주 페이지 수 (둘째 값), 못 읽으면 -1 */
        static long residentPages(String statm) {
            if (statm == null) return -1;
            String[] p = statm.trim().split("\\s+");
            if (p.length < 2) return -1;
            try {
                return Long.parseLong(p[1]);
            } catch (NumberFormatException e) {
                return -1;
            }
        }

        /** 페이지 영상들의 버린 프레임 합을 돌려주는 짧은 식 (evaluateJavascript, 문자열 HTML 없음) */
        static final String DROPPED_JS = "(function(){var d=0;try{var vs=document.querySelectorAll('video');"
                + "for(var i=0;i<vs.length;i++){var v=vs[i];if(v.getVideoPlaybackQuality){"
                + "d+=v.getVideoPlaybackQuality().droppedVideoFrames||0;}}}catch(e){}return d;})()";
    }

    // ------------------------------------------------------------------ 켜기·끄기

    boolean isOn() {
        return a.prefs.getBoolean(Prefs.LOAD_METER, false);
    }

    void toggle() {
        boolean on = !isOn();
        a.prefs.edit().putBoolean(Prefs.LOAD_METER, on).apply();
        a.toast(on ? "영상이 재생되는 동안 CPU·RAM을 작게 보여 줄게요" : "부하 표시를 껐어요");
        update();
    }

    // ------------------------------------------------------------------ 알림

    @Override
    public void onMediaState(boolean playing) {
        update();
    }

    @Override
    public void onResume() {
        resumed = true;
        update();
    }

    @Override
    public void onPause() {
        resumed = false;
        stop();
    }

    @Override
    public void onPageStarted(String url) {
        lastDropped = -1;   // 새 페이지 — 버린 프레임 수가 다시 0부터
        update();
    }

    @Override
    public void onVideoUiChanged() {
        if (label != null && label.getVisibility() == View.VISIBLE) {
            place();
            label.bringToFront();   // 진짜 전체화면 뷰가 위로 올라와도 보이게
        }
    }

    @Override
    public void onDestroy() {
        stop();
    }

    /** 켜짐·재생·앞에 있음에 맞춰 시작/멈춤 */
    private void update() {
        boolean want = Pure.shown(isOn(), a.mediaPlaying, resumed);
        if (want) start();
        else stop();
    }

    private void start() {
        if (running) return;
        running = true;
        ensureLabel();
        lastWall = SystemClock.elapsedRealtime();
        lastCpu = android.os.Process.getElapsedCpuTime();
        label.setText("CPU … · RAM …");
        label.setVisibility(View.VISIBLE);
        place();
        label.bringToFront();
        ui.postDelayed(tick, Pure.TICK_MS);
    }

    private void stop() {
        running = false;
        ui.removeCallbacks(tick);
        if (label != null) label.setVisibility(View.GONE);
    }

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!running) return;
            measure();
            ui.postDelayed(this, Pure.TICK_MS);
        }
    };

    private void measure() {
        long now = SystemClock.elapsedRealtime();
        long cpu = android.os.Process.getElapsedCpuTime();
        int cores = Math.max(1, Runtime.getRuntime().availableProcessors());
        int pct = Pure.cpuPercent(cpu - lastCpu, now - lastWall, cores);
        lastWall = now;
        lastCpu = cpu;
        long used = -1, total = -1;
        try {
            ActivityManager am = (ActivityManager) a.getSystemService(MainActivity.ACTIVITY_SERVICE);
            if (am != null) {
                ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                am.getMemoryInfo(mi);
                total = mi.totalMem;
                used = mi.totalMem - mi.availMem;
            }
        } catch (RuntimeException ignored) {
            // 읽지 못하면 RAM 칸만 뺀다
        }
        long app = appResident();
        label.setText(Pure.line(pct, used, total, app, droppedPerSec));
        place();
        readDropped();
    }

    /** 본체 프로세스 상주 메모리 (바이트), 못 읽으면 -1 — /proc/self/statm은 가볍다(Debug.getPss처럼 느리지 않음) */
    private long appResident() {
        try (BufferedReader r = new BufferedReader(new FileReader("/proc/self/statm"))) {
            long pages = Pure.residentPages(r.readLine());
            if (pages < 0) return -1;
            return pages * Os.sysconf(OsConstants._SC_PAGESIZE);
        } catch (Exception e) {
            return -1;
        }
    }

    /** 페이지 영상의 버린 프레임 합을 읽어 다음 표시 때 1초 증가분으로 쓴다 */
    private void readDropped() {
        if (a.web == null) return;
        try {
            a.web.evaluateJavascript(Pure.DROPPED_JS, v -> {
                int n;
                try {
                    n = (int) Double.parseDouble(v == null ? "0" : v.replace("\"", ""));
                } catch (NumberFormatException e) {
                    n = 0;
                }
                droppedPerSec = Pure.droppedDelta(lastDropped, n);
                lastDropped = n;
            });
        } catch (RuntimeException ignored) {
            // 웹뷰가 막 바뀌는 중이면 이번 한 번 건너뜀
        }
    }

    // ------------------------------------------------------------------ 화면

    /** 글자 뷰 — 처음 한 번만 만들고 rootView에 붙인다 (이미 부모가 있으면 다시 붙이지 않음) */
    private void ensureLabel() {
        if (label == null) {
            label = new TextView(a);
            label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
            label.setTypeface(Typeface.MONOSPACE);
            label.setTextColor(0xFFFFFFFF);
            label.setShadowLayer(a.dp(2), 0, 0, 0xFF000000);
            label.setBackgroundColor(0x66000000);   // 영상 위 반투명 검정 (영상 위 글자 예외색)
            label.setPadding(a.dp(6), a.dp(2), a.dp(6), a.dp(2));
            label.setSingleLine(true);
            label.setClickable(false);
            label.setFocusable(false);
            label.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            label.setVisibility(View.GONE);
        }
        if (label.getParent() == null && a.rootView != null) {
            a.rootView.addView(label, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP | Gravity.START));
        }
    }

    /** 위치 — 영상 모드(전체화면·몰입)면 맨 위 구석, 아니면 상단 바 바로 아래 */
    private void place() {
        if (label == null) return;
        int y;
        if (a.video.videoUiActive() || a.topBar == null || a.topBar.getVisibility() != View.VISIBLE) {
            y = a.dp(8);
        } else {
            // 상단 바 아래 끝을 rootView 기준으로 (바가 다른 틀 안에 있어도 맞게)
            int[] bar = new int[2], root = new int[2];
            a.topBar.getLocationInWindow(bar);
            a.rootView.getLocationInWindow(root);
            y = bar[1] - root[1] + a.topBar.getHeight() + a.dp(4);
        }
        label.setTranslationX(a.dp(8));
        label.setTranslationY(y);
    }
}
