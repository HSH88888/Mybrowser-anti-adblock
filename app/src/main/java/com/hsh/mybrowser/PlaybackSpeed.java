package com.hsh.mybrowser;

import android.app.AlertDialog;
import android.view.View;
import android.widget.TextView;

/**
 * 재생 속도(배속): 0.5 · 0.75 · 1 · 1.25 · 1.5 · 1.75 · 2 · 2.5 · 3배 (기본 1배).
 * - 고른 속도는 Prefs.PLAY_SPEED(%)에 저장 → 새 페이지마다 MainActivity.injectScripts가 script()를 넣음 (1배면 아무것도 안 넣음).
 *   페이지 쪽은 assets/js/video_speed.js: 새 영상(영상 요소·src가 바뀜)일 때만 우리 값을 걸고, 그 뒤 사용자가
 *   유튜브 메뉴로 바꾼 속도는 그대로 둠.
 * - 바꾸는 곳: ⛶ 제어창의 '1×' 버튼(buildPill — **누르면 목록**에서 한 번에, 1.0.130 — 1.0.129까지는 누를 때마다 다음 값·
 *   길게 누르면 시스템 창), 점 3개 메뉴 🎬 영상의 '재생 속도' 라디오.
 * - 1.0.130: 유튜브 영상 위 칩 줄(`yt_bar.js`)을 없애면서 그 1×(Bridge.setPlaySpeed)도 사라졌다.
 */
final class PlaybackSpeed implements Feature {
    final MainActivity a;

    PlaybackSpeed(MainActivity a) {
        this.a = a;
    }

    /** 제어창의 속도 버튼 (영상 있을 때만 보임 — VideoControls.updateVideoButtons) */
    TextView pill;

    // ------------------------------------------------------------------ 안드로이드 없이 도는 부분

    /**
     * 속도 목록·저장값 해석·글자 (tests/PlaybackSpeedCheck.java가 일반 자바로 돌림).
     * ※ 안드로이드 클래스를 넣지 말 것 (CLAUDE.md 함정: ClassFormatError)
     */
    static final class Pure {
        private Pure() {
        }

        /** 고를 수 있는 속도 (%) */
        static final int[] PCTS = {50, 75, 100, 125, 150, 175, 200, 250, 300};
        static final int DEFAULT = 100;

        /** 목록에 있는 값이면 그대로, 아니면(망가진 값) 1배 */
        static int normalize(int pct) {
            return indexOf(pct) >= 0 ? pct : DEFAULT;
        }

        static int indexOf(int pct) {
            for (int i = 0; i < PCTS.length; i++) if (PCTS[i] == pct) return i;
            return -1;
        }

        /** 버튼을 누를 때 다음 값 (3배 다음은 0.5배, 목록에 없는 값이면 1배 다음) */
        static int next(int pct) {
            int i = indexOf(normalize(pct));
            return PCTS[(i + 1) % PCTS.length];
        }

        /** 125 → "1.25", 100 → "1", 50 → "0.5" */
        static String num(int pct) {
            int whole = pct / 100, frac = pct % 100;
            if (frac == 0) return String.valueOf(whole);
            String f = frac % 10 == 0 ? String.valueOf(frac / 10) : (frac < 10 ? "0" + frac : String.valueOf(frac));
            return whole + "." + f;
        }

        /** 제어창 버튼 글 "1.5×" */
        static String pillText(int pct) {
            return num(pct) + "×";
        }

        /** 메뉴·토스트 글 "1.5배" */
        static String name(int pct) {
            return num(pct) + "배";
        }
    }

    // ------------------------------------------------------------------ 설정·적용

    int current() {
        return Prefs.playSpeed(a.prefs);
    }

    /** 새 페이지에 넣기 (홈 화면 제외) */
    @Override
    public String pageScript(String url) {
        return MainActivity.isHome(url) ? "" : script();
    }

    /** 새 페이지에 넣을 스크립트 (1배면 빈 글 — 아무것도 안 건드림) */
    String script() {
        int p = current();
        return p == Pure.DEFAULT ? "" : Js.VIDEO_SPEED + "__mybSpeed(" + Pure.num(p) + ");";
    }

    /** 사용자가 고름: 저장 + 지금 페이지 영상에 바로 + 토스트 */
    void set(int pct) {
        pct = Pure.normalize(pct);
        a.prefs.edit().putInt(Prefs.PLAY_SPEED, pct).apply();
        updatePill();
        if (a.web != null && !MainActivity.isHome(a.currentUrl)) {
            a.web.evaluateJavascript(Js.VIDEO_SPEED + "__mybSpeed(" + Pure.num(pct) + ",true);", null);
        }
        a.toast("재생 속도 " + Pure.name(pct));
    }

    /** 제어창 `1×` 알약 — 누르면 9단계 **목록**이 내려와 한 번에 고른다 (1.0.130, 목록은 VideoControls) */
    TextView buildPill() {
        pill = a.video.pill(Pure.pillText(current()));
        pill.setOnClickListener(v -> a.video.showSpeedList());
        pill.setVisibility(View.GONE);
        return pill;
    }

    void updatePill() {
        if (pill != null) pill.setText(Pure.pillText(current()));
    }

    void showDialog() {
        String[] names = new String[Pure.PCTS.length];
        for (int i = 0; i < names.length; i++) {
            names[i] = Pure.name(Pure.PCTS[i]) + (Pure.PCTS[i] == Pure.DEFAULT ? " (보통)" : "");
        }
        new AlertDialog.Builder(a)
                .setTitle("재생 속도")
                .setSingleChoiceItems(names, Pure.indexOf(current()), (d, which) -> {
                    set(Pure.PCTS[which]);
                    d.dismiss();
                    if (a.video.videoUiActive()) {
                        a.theme.syncSystemBars();     // 시스템 바는 ThemeHelper 한 곳에서 (1.0.129)
                        a.theme.layoutForInsets();
                        a.video.showControls();
                    }
                })
                .show();
    }
}
