package com.hsh.mybrowser;

/**
 * 홈 화면인지 가리는 규칙 **한 곳** (1.0.130 — 코드 감사 정리).
 *
 * <p>예전에는 `MainActivity.isHome`이 `HomePress.isAsset`(`url.startsWith("file:///android_asset/")`)을
 * 그대로 썼다. 그래서 **assets 안의 아무 페이지나** 홈으로 판정됐다 — 지금은 `home.html` 하나뿐이라 드러나지
 * 않았지만, 설정·안내 같은 assets 화면이 하나 생기면 바로가기 응답·마이크/알림 차단·검색 결과 처리가
 * 그 화면에서도 홈처럼 동작하게 된다(느슨한 문자열 일치).
 *
 * <p>지금은 **정확히 홈 파일일 때만** 홈이다. `home.html` 뒤의 쿼리(`?…`)·앵커(`#…`)는 홈 화면 안에서의
 * 이동이므로 그대로 홈으로 본다(앱이 여는 주소는 늘 `home.html` 하나이고, 쿼리·앵커가 붙어도 같은 페이지다).
 * 주소는 대소문자까지 그대로 비교한다 — 안드로이드의 asset 경로는 대소문자를 가린다.
 *
 * <p>안드로이드 클래스를 쓰지 않는 순수 판단이라 `tests/HomeUrlCheck.java`가 안드로이드 없이 확인한다.
 * 기능 도우미가 아니다 — `features` 목록에 넣지 않는다.
 */
final class HomeUrl {

    private HomeUrl() {
    }

    /** 홈 화면 주소 (앱이 여는 유일한 홈) */
    static final String HOME = "file:///android_asset/home.html";

    /** 이 주소가 홈 화면인가 (정확히 `home.html`, 쿼리·앵커는 허용) */
    static boolean isHome(String url) {
        if (url == null) return false;
        String s = url.trim();
        if (s.isEmpty()) return false;
        int cut = s.length();
        int q = s.indexOf('?');
        int h = s.indexOf('#');
        if (q >= 0) cut = Math.min(cut, q);
        if (h >= 0) cut = Math.min(cut, h);
        return s.substring(0, cut).equals(HOME);
    }

    /**
     * assets 안의 화면인가 — **홈 판별이 아니다**. 웹뷰가 길게 누르기 메뉴를 띄우지 않을지만 볼 때 쓴다
     * (`HomePress.hidesLongPressMenu`). 홈 판별은 {@link #isHome(String)} 하나만 쓴다.
     */
    static boolean isAsset(String url) {
        return url != null && url.trim().startsWith("file:///android_asset/");
    }
}
