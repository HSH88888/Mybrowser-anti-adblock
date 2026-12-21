package com.hsh.mybrowser;

/**
 * 앱을 다시 열 때(상태 복원·`RELOAD_URL`로 다시 열기) 웹뷰 주소를 `currentUrl`에 먼저 맞추는 판단 (1.0.113).
 *
 * <p>홈 화면(`home.html`)은 첫 스크립트에서 `Bridge.getDials()`를 부르는데, 그 함수는
 * `MainActivity.isHome(a.currentUrl)`일 때만 바로가기를 돌려준다. 그런데 `web.restoreState`로 홈을 복원하거나
 * `RELOAD_URL`로 홈을 다시 열면 **웹뷰 쪽 페이지는 먼저 뜨는데 `currentUrl`은 아직 `""`**라
 * 바로가기가 전부 빈 배열(`[]`)로 그려졌다 — 앱을 다시 열면 홈이 텅 비어 보이던 문제.
 * 그래서 페이지를 열기 전에 복원된 주소로 `currentUrl`을 맞춘다 (`BrowserWebView.onPageFinished`의
 * `refreshDials` 재호출은 두 번째 그물).
 *
 * <p>안드로이드 클래스를 쓰지 않는 순수 판단이라 `tests/HomeRestoreCheck.java`가 안드로이드 없이 확인한다.
 * 기능 도우미가 아니다 — `features` 목록에 넣지 않는다.
 */
final class HomeRestore {

    private HomeRestore() {
    }

    /**
     * 홈 화면에 바로가기를 다시 그리라고 보내는 스크립트 (`BrowserWebView.onPageFinished`가 홈에서 부름).
     * 실제 타일이 하나도 없을 때만 부른다 — 이미 그려진 홈이면 다시 그리지 않아 편집·끌기 중 화면을 건드리지 않는다.
     * `#grid .tile:not(.add)` = `+ 추가`·`말로 추가` 칸을 뺀 진짜 바로가기 타일.
     */
    static final String REDRAW_JS =
            "if(window.refreshDials&&!document.querySelector('#grid .tile:not(.add)'))refreshDials();";

    /**
     * 복원된 웹뷰 주소가 쓸 만하면 그것을 `currentUrl`로 채택하고, 모르면(null·빈 값) 지금 값을 그대로 둔다.
     * (`web.restoreState` 직후 `getUrl()`이 아직 비어 있을 수 있어, 그때는 지금 값이 남는다)
     */
    static String adopt(String restored, String current) {
        if (restored == null) return current;
        String t = restored.trim();
        return t.isEmpty() ? current : t;
    }

    /** `RELOAD_URL`로 다시 열 주소가 홈인지 — 홈이면 `bars.goHome()`으로 연다 (1.0.130: 정확한 홈 주소) */
    static boolean reopenHome(String again) {
        return HomeUrl.isHome(again);
    }
}
