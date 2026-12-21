package com.hsh.mybrowser;

import android.annotation.SuppressLint;
import android.os.Build;
import android.view.View;
import android.webkit.WebSettings;
import android.widget.ImageButton;

/**
 * 웹페이지 다크 모드 (1.0.106) — 상단 오른쪽 🌙 버튼 하나로 **보고 있는 웹페이지**만 어둡게/밝게.
 *
 * <ul>
 *   <li>켜짐 여부는 {@link Prefs#WEB_DARK}(기본 false)에 저장 — 앱을 다시 열어도 그대로.</li>
 *   <li>켜는 방법이 둘 (어느 쪽인지는 {@link Pure}가 정한다):
 *     <ul>
 *       <li>앱 테마가 다크이고 안드로이드 13(API 33)+ — 웹뷰의 **알고리즘 다크**
 *           (`WebSettings.setAlgorithmicDarkeningAllowed`). 사이트가 다크를 지원하든 안 하든
 *           Chromium이 흰 바탕·어두운 글자만 어둡게 바꾸고 사진·영상은 건드리지 않는다.</li>
 *       <li>그 밖(앱 테마가 화이트이거나 API &lt; 33) — `assets/js/web_dark.js`의 가벼운 CSS 필터
 *           (`invert(0.92) hue-rotate(180deg)` + 사진·영상은 되돌리기). 어두운 테마에서 알고리즘 다크를
 *           함께 켜면 이중으로 어두워지므로 두 방식은 **절대 같이 쓰지 않는다**.</li>
 *     </ul>
 *   </li>
 *   <li>홈 화면(`MainActivity.isHome`)에는 넣지 않는다 — 홈은 자체 테마(HTML)를 쓴다.</li>
 *   <li>버튼은 홈·주소창을 누른 동안 숨김 (⇊·⛶와 같은 규칙). 꺼짐 = 보조 회색, 켜짐 = 강조색(파랑).</li>
 *   <li>더보기 › 앱 설정의 `웹페이지 다크 모드` 줄도 같은 값(`set`)을 쓴다 — 두 입구가 같은 상태를 본다.</li>
 *   <li>1.0.110: 더보기 › 앱 설정 › 테마 카드의 `웹페이지 다크 모드 연동` 스위치(`Prefs.THEME_LINK_WEB_DARK`)를 켜면
 *       테마를 고를 때 이 값도 함께 바뀐다(`followTheme`) — 켜는 순간에도 지금 테마에 맞춘다.
 *       연동이 꺼져 있으면 위의 두 입구(수동 전환)를 건드리지 않는다.</li>
 *   <li>1.0.114: 연동이 켜져 있으면 **반대 방향도** 된다 — 상단 🌙 버튼이나 앱 설정의 토글로 웹 다크를
 *       켜고 끌 때(`set`) 앱 테마도 그 값에 맞춰 다크/화이트로 바뀐다(`followAppTheme`).
 *       지금 테마와 다를 때만 `setUiTheme`을 부르고, `recreate()`가 `RELOAD_URL`로 보던 페이지를 이어 연다.
 *       연동이 꺼져 있으면 🌙은 지금처럼 웹 다크만 바꾼다.</li>
 * </ul>
 *
 * <p>연결: MainActivity 맨 위 필드 한 줄 + `features` 한 줄 + BrowserBars의 상단 줄 한 줄. 그 밖의 파일은 건드리지 않는다.
 */
final class WebDarkMode implements Feature {
    final MainActivity a;

    WebDarkMode(MainActivity a) {
        this.a = a;
    }

    /** 알고리즘 다크가 있는 안드로이드 버전 (API 33 = 안드로이드 13) */
    static final int ALGORITHMIC_SDK = 33;

    /**
     * 어느 방식으로 어둡게 할지 — 안드로이드 없이 도는 판단이라 테스트(tests/WebDarkCheck.java)가 그대로 부른다.
     * ※ 안드로이드 클래스를 넣지 말 것 (CLAUDE.md 함정: ClassFormatError)
     */
    static final class Pure {
        private Pure() {
        }

        /** 웹뷰의 알고리즘 다크를 켜야 하는가 — 켰고 · 앱이 다크이고 · API 33+일 때만 */
        static boolean nativeDark(boolean on, boolean night, boolean newWebView) {
            return on && night && newWebView;
        }

        /** CSS 필터를 넣어야 하는가 — 켰는데 알고리즘 다크를 쓸 수 없을 때 (화이트 테마이거나 API &lt; 33) */
        static boolean cssFilter(boolean on, boolean night, boolean newWebView) {
            return on && !nativeDark(on, night, newWebView);
        }

        /**
         * 이 페이지에 CSS 필터를 넣을지 — 홈 화면은 자체 테마라 넣지 않는다.
         * @param home 지금 페이지가 홈(assets)인지
         */
        static boolean cssForPage(boolean on, boolean night, boolean newWebView, boolean home) {
            return !home && cssFilter(on, night, newWebView);
        }

        /**
         * 테마 연동(`Prefs.THEME_LINK_WEB_DARK`)이 켜져 있을 때 웹 다크 모드를 이 테마에 맞춰 바꿔야 하는가 —
         * 연동이 꺼져 있으면 지금 값을 그대로 둔다(상단 🌙·앱 설정의 수동 전환을 테마가 덮어쓰지 않는다).
         * @param linked 연동 스위치가 켜져 있는지
         * @param night  맞출 테마가 다크인지
         * @param on     지금 웹페이지 다크 모드가 켜져 있는지
         */
        static boolean changes(boolean linked, boolean night, boolean on) {
            return linked && on != night;
        }

        /**
         * 반대 방향 (1.0.114) — 웹 다크를 `on`으로 바꿀 때 앱 테마도 함께 바꿔야 하는가.
         * `changes`와 같은 규칙을 반대에서 본 것(= 연동 중이고 지금 테마가 `on`과 다를 때).
         * 연동이 꺼져 있으면 🌙·앱 설정의 수동 전환은 웹 다크만 바꾼다.
         * @param linked 연동 스위치가 켜져 있는지
         * @param on     앞으로의 웹 다크 값 (맞출 앱 테마 = 이 값)
         * @param night  지금 앱 테마가 다크인지
         */
        static boolean themeFollow(boolean linked, boolean on, boolean night) {
            return linked && night != on;
        }
    }

    private ImageButton btn;

    /** 지금 켜져 있는지 (저장값) */
    boolean isOn() {
        return Prefs.webDark(a.prefs);
    }

    private static boolean newWebView() {
        return Build.VERSION.SDK_INT >= ALGORITHMIC_SDK;
    }

    // ------------------------------------------------------------------ 버튼

    /** 상단 줄 🌙 버튼 (BrowserBars.build가 알약 오른쪽, ⇊ 왼쪽에 넣는다) */
    ImageButton buildTopButton() {
        btn = a.iconButton(R.drawable.ic_dark_mode, a.color(R.color.on_surface_variant), v -> toggle());
        btn.setContentDescription("웹페이지 다크 모드");
        btn.setVisibility(View.GONE);
        updateButton();
        return btn;
    }

    /** 홈·주소창을 누른 동안 숨김 (⇊·⛶와 같은 규칙) · 꺼짐은 보조 회색, 켜짐은 강조색 */
    void updateButton() {
        if (btn == null) return;
        boolean hide = MainActivity.isHome(a.currentUrl) || (a.urlBar != null && a.urlBar.hasFocus());
        btn.setVisibility(hide ? View.GONE : View.VISIBLE);
        btn.setColorFilter(isOn() ? a.accent() : a.color(R.color.on_surface_variant));
    }

    // ------------------------------------------------------------------ 켜기·끄기

    void toggle() {
        set(!isOn(), true);
    }

    /**
     * 테마 카드에서 고른 테마에 맞춰 웹페이지 다크 모드를 함께 바꿔 준다 (1.0.110 — 테마 연동).
     * 연동이 꺼져 있거나 이미 그 값이면 아무것도 하지 않는다(수동 전환은 그대로 동작).
     *
     * @param night 맞출 테마가 다크인지 — **지금 화면이 아니라 방금 고른(또는 연동을 켠 순간의) 테마**.
     *              테마를 고르면 `setUiTheme`이 화면을 다시 만들기 전에 이 함수가 먼저 저장하므로
     *              새로 만들어진 화면이 그 값으로 시작한다.
     * @return 값을 바꿨는지 (안내에 쓸 수 있게)
     */
    boolean followTheme(boolean night) {
        if (!Pure.changes(Prefs.themeLinkWebDark(a.prefs), night, isOn())) return false;
        apply(night);   // 앱 테마는 부른 쪽이 이미 바꾼다(토스트도 그쪽이 한 번만) — 여기서는 건드리지 않는다
        return true;
    }

    /**
     * 켜기/끄기 — 수동 전환(상단 🌙 · 더보기 › 앱 설정 줄).
     * 저장하고 버튼·웹뷰 방식·지금 페이지를 한 번에 맞춘 뒤, 연동(1.0.114)이 켜져 있으면
     * **앱 테마도 `on`에 맞춰** 바꾼다(`followAppTheme`).
     * @param announce 토스트로 알릴지 (메뉴에서 눌렀을 때도 알림)
     */
    void set(boolean on, boolean announce) {
        apply(on);
        boolean themed = followAppTheme(on);
        // 테마까지 바뀌면 `setUiTheme`이 "… 테마로 바꿨어요"를 띄우므로 이 소식은 겹치지 않게 생략한다
        if (announce && !themed) {
            a.toast(on ? "웹페이지 다크 모드 켜짐" : "웹페이지 다크 모드 꺼짐");
        }
    }

    /** 저장 · 버튼 색 · 웹뷰 설정 · 지금 페이지 — 앱 테마는 건드리지 않는다 */
    private void apply(boolean on) {
        a.prefs.edit().putBoolean(Prefs.WEB_DARK, on).apply();
        updateButton();
        applySettings();
        applyPage();
    }

    /**
     * 이 전환이 앱 테마까지 바꾸는지 — 더보기 카드는 다시 만들기(recreate) 전에 닫아야 해서 미리 묻는다.
     */
    boolean willChangeTheme(boolean on) {
        return Pure.themeFollow(Prefs.themeLinkWebDark(a.prefs), on, a.isNight());
    }

    /**
     * 연동(1.0.114)이 켜져 있으면 앱 테마도 웹 다크 값에 맞춘다 — 테마 → 웹 다크(1.0.110)의 반대 방향.
     * `setUiTheme`이 `recreate()`하며 `RELOAD_URL`에 지금 주소를 저장하므로 보던 페이지가 그대로 남는다.
     * @return 테마를 바꿨는지 (부른 쪽이 토스트를 겹치지 않게)
     */
    private boolean followAppTheme(boolean on) {
        if (!willChangeTheme(on)) return false;
        // 2.0.72: 화이트↔다크 두 값만 고르지 않는다 — 누아르에서 켜면 누아르 그대로(willChangeTheme이 이미 false),
        // 끄면 화이트, 화이트에서 다시 켜면 마지막에 쓴 어두운 테마(누아르였으면 누아르)로 돌아간다
        a.setUiTheme(UiTheme.forWebDark(a.uiTheme(), on,
                a.prefs.getInt(Prefs.UI_THEME_NIGHT, UiTheme.DARK)));
        return true;
    }

    /**
     * 웹뷰 설정 — 다음에 읽는 페이지부터 적용된다. 앱 시작(applyTheme → onThemeChanged)과 테마를 바꿀 때 불린다.
     * 알고리즘 다크는 "다크 테마 + 켬"일 때만 허용 (화이트 테마에서는 CSS 필터가 맡는다).
     */
    @SuppressLint("NewApi")
    void applySettings() {
        if (a.web == null || !newWebView()) return;
        WebSettings s = a.web.getSettings();
        s.setAlgorithmicDarkeningAllowed(Pure.nativeDark(isOn(), a.isNight(), true));
    }

    /** 지금 보고 있는 페이지에 바로 반영 (페이지를 다시 읽지 않는다) */
    private void applyPage() {
        if (a.web == null) return;
        if (Pure.cssForPage(isOn(), a.isNight(), newWebView(), MainActivity.isHome(a.currentUrl))) {
            a.web.evaluateJavascript(Js.WEB_DARK + "__mybWebDark(true);", null);
        } else {
            a.web.evaluateJavascript("window.__mybWebDark&&__mybWebDark(false);", null);
        }
    }

    // ------------------------------------------------------------------ 알림

    /** 새 페이지를 다 읽음 — 켜져 있으면 그 페이지에도 CSS 필터를 넣는다 (켜지지 않았으면 아무것도 안 넣음) */
    @Override
    public String pageScript(String url) {
        if (!Pure.cssForPage(isOn(), a.isNight(), newWebView(), MainActivity.isHome(url))) return "";
        return Js.WEB_DARK + "__mybWebDark(true);";
    }

    /** 테마(화이트·다크)를 바꿈 — 방식(알고리즘 다크 ↔ CSS 필터)이 달라지므로 다시 맞춘다 */
    @Override
    public void onThemeChanged() {
        updateButton();
        applySettings();
        applyPage();
    }

    /** 주소가 바뀜 — 버튼 보임(홈 ↔ 웹페이지)을 다시 */
    @Override
    public void onUrlChanged(String url) {
        updateButton();
    }

    /** 폴드 펴기·접기·회전 — 상단 줄을 다시 배치하므로 버튼 상태도 다시 */
    @Override
    public void onScreenChanged() {
        updateButton();
    }
}
