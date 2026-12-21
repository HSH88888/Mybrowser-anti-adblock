package com.hsh.mybrowser;

/**
 * 유튜브 이어보기: 일반 영상(watch, 쇼츠 제외)의 재생 위치를 영상별로 기억해 다시 열면 그 자리부터.
 * - 실제 일은 assets/js/yt_resume.js (위치는 페이지 localStorage['mybYtResume']에 저장 — 앱 설정이 아님).
 * - 켜기/끄기만 Prefs.YT_RESUME (기본 켬). 유튜브 페이지마다 pageScript로 넣음.
 * - 메뉴: 점 3개 메뉴 → 🎬 영상 → '유튜브 이어보기' 체크 (BrowserMenu.M_YT_RESUME).
 */
final class YouTubeResume implements Feature {
    final MainActivity a;

    YouTubeResume(MainActivity a) {
        this.a = a;
    }

    boolean isOn() {
        return Prefs.ytResume(a.prefs);
    }

    @Override
    public String pageScript(String url) {
        return script(url);
    }

    /** 유튜브 페이지에 넣을 스크립트 (꺼져 있으면 빈 글) */
    String script(String url) {
        return isOn() && LinkRouter.isYouTube(url) ? Js.YT_RESUME + "__mybYtResume(true);" : "";
    }

    void toggle() {
        boolean on = !isOn();
        a.prefs.edit().putBoolean(Prefs.YT_RESUME, on).apply();
        if (a.web != null && LinkRouter.isYouTube(a.currentUrl)) {
            a.web.evaluateJavascript(on ? Js.YT_RESUME + "__mybYtResume(true);"
                    : "if(window.__mybYtResume)__mybYtResume(false);", null);
        }
        a.toast(on ? "유튜브 영상을 보던 곳부터 이어서 틀어요" : "유튜브 이어보기를 껐어요");
    }
}
