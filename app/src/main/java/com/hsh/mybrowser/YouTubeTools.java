package com.hsh.mybrowser;

import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.TextView;

/**
 * 유튜브 전용 기능: 쇼츠 자동 넘김, 화질 자동 선택, 새로고침 뒤 자동 음소거 해제(1.0.105)
 */
final class YouTubeTools implements Feature {
    final MainActivity a;

    YouTubeTools(MainActivity a) {
        this.a = a;
    }

    static final int[] YTQ_RANKS = {9, 7, 6, 5, 0};
    static final String[] YTQ_NAMES = {"최고 화질", "1440p까지", "1080p까지", "720p까지", "끄기 (유튜브 자동)"};

    boolean shortsNextOn = false;
    /** 주소창 옆 '🔁 반복 / ⏭ 자동' 버튼, 전체화면 제어창의 '자동 넘김' 버튼 (쇼츠에서만 보임) */
    TextView snTopBtn, snPill;

    TextView buildTopButton() {
        snTopBtn = new TextView(a);
        snTopBtn.setTextColor(a.color(R.color.on_surface_variant));
        snTopBtn.setTypeface(Typeface.DEFAULT_BOLD);
        snTopBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        snTopBtn.setGravity(Gravity.CENTER);
        snTopBtn.setPadding(a.dp(10), a.dp(7), a.dp(10), a.dp(7));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(a.color(R.color.surface_variant));
        bg.setStroke(a.dp(1), a.color(R.color.outline));
        bg.setCornerRadius(a.dp(18));
        snTopBtn.setBackground(bg);
        snTopBtn.setVisibility(View.GONE);
        snTopBtn.setOnClickListener(v -> toggleShortsNext());
        return snTopBtn;
    }

    TextView buildPill() {
        snPill = a.video.pill("자동 넘김: 끔");
        snPill.setOnClickListener(v -> {
            toggleShortsNext();
            a.video.showControls();
        });
        snPill.setVisibility(View.GONE);
        return snPill;
    }

    // ------------------------------------------------------------------ 쇼츠 자동 넘김

    static boolean isShortsUrl(String url) {
        if (url == null) return false;
        if (!LinkRouter.isYouTube(url)) return false;
        String path = Uri.parse(url).getPath();
        return path != null && path.startsWith("/shorts/");
    }

    /**
     * 새 페이지: 유튜브 영상·쇼츠 페이지에만 자동 음소거 해제를 넣는다(1.0.105).
     * ↻ 새로고침·광고 자동 새로고침 뒤 유튜브가 영상을 음소거로 틀면 첫 6초 동안 스스로 소리를 켜고,
     * 사용자가 직접 음소거 버튼을 누르면 그 뒤로는 안 건드린다 — 실제 일은 yt_unmute.js.
     * 다른 사이트(인스타그램·네이버 등)와 유튜브 홈·검색에는 넣지 않는다(페이지 안에서도 다시 확인).
     * 영상 페이지 판단은 광고 자동 새로고침과 같은 규칙 한 곳(AdBlock.ytVideoPage)을 쓴다.
     */
    @Override
    public String pageScript(String url) {
        return AdBlock.ytVideoPage(url) ? Js.YT_UNMUTE + "__mybYtUnmute(true);" : "";
    }

    /**
     * 유튜브는 주소만 바뀌는 SPA — 영상·쇼츠 페이지로 들어오면 음소거 해제를 켠다 (1.0.105).
     * 이미 켜져 있으면(같은 페이지에서 도는 중) 아무것도 안 넣는다 — 첫 6초 개입 창을 다시 열지 않게.
     */
    @Override
    public void onUrlChanged(String url) {
        // 1.0.5 — 첫 영상 1회 자동 새로고침을 없앴다. 순수 광고 차단만으로 어디까지 막히는지 보려는 것.
        if (a.web == null || !AdBlock.ytVideoPage(url)) return;
        a.web.evaluateJavascript("if(!window.__mybYtUnmute){" + Js.YT_UNMUTE + "__mybYtUnmute(true);}", null);
    }

    /** 새 페이지: 쇼츠 자동 넘김 다시 넣기 */
    @Override
    public void onPageFinished(String url) {
        injectShortsNext();
    }

    void injectShortsNext() {
        if (a.web == null) return;
        if (!LinkRouter.isYouTube(a.currentUrl)) return;
        a.web.evaluateJavascript("window.__mybQ=" + Prefs.ytQuality(a.prefs) + ";" + Js.YT_QUALITY
                + Js.SHORTS_NEXT + "window.__mybSN=" + shortsNextOn + ";", null);
    }

    void toggleShortsNext() {
        shortsNextOn = !shortsNextOn;
        a.prefs.edit().putBoolean(Prefs.SHORTS_NEXT, shortsNextOn).apply();
        injectShortsNext();
        updateShortsButtons();
        a.toast(shortsNextOn ? "쇼츠가 끝나면 다음 영상으로 넘어가요"
                : "자동 넘김을 껐어요 (한 영상만 반복)");
    }

    void updateShortsButtons() {
        boolean shorts = isShortsUrl(a.currentUrl);
        if (snTopBtn != null) {
            snTopBtn.setText(shortsNextOn ? "자동" : "반복");
            // 켜짐 = 옅은 강조색 바탕 + 강조색 글자·테두리 (1.0.83: 예전엔 어두운 테마 색 글자가
            // 남색 바탕 위에 거의 안 보였다 — 사용자 스크린샷). 테마는 화이트·다크 둘뿐이라 두 경우 모두 선명하다.
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(shortsNextOn ? a.accentSoft() : a.color(R.color.surface_variant));
            bg.setStroke(a.dp(1), shortsNextOn ? a.accent() : a.color(R.color.outline));
            bg.setCornerRadius(a.dp(18));
            snTopBtn.setBackground(bg);
            snTopBtn.setTextColor(shortsNextOn ? a.accent() : a.color(R.color.on_surface_variant));
            boolean show = shorts && !a.urlBar.hasFocus();
            snTopBtn.setVisibility(show ? View.VISIBLE : View.GONE);
        }
        if (snPill != null) {
            snPill.setText(shortsNextOn ? "자동 넘김: 켬" : "자동 넘김: 끔");
            snPill.setVisibility(shorts ? View.VISIBLE : View.GONE);
        }
    }
}
