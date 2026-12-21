package com.hsh.mybrowser;

/**
 * 홈(assets 화면)에서의 길게 누르기 판단 — 순수 로직이라 안드로이드 없이 확인한다 (`tests/HomePressCheck.java`).
 *
 * <p>홈의 바로가기 타일은 꾹 눌러 끌어 옮기는 화면이다. 웹뷰가 길게 누르기에 자기 메뉴
 * (구글 렌즈로 검색·이미지 저장·이미지 주소 복사·이미지만 크게 보기)를 띄우면 끌기가 끊긴다.
 * 그래서 홈 화면에서는 웹뷰의 길게 누르기 메뉴를 아예 열지 않는다 (1.0.93).
 *
 * <p>기능 도우미가 아니다 — `features` 목록에 넣지 않는다.
 */
final class HomePress {

    private HomePress() {
    }

    /** assets 안의 화면(홈)인지 — 홈 판별은 `HomeUrl.isHome`이 맡는다 (1.0.130: 정확한 홈 주소 기준) */
    static boolean isAsset(String url) {
        return HomeUrl.isAsset(url);
    }

    /**
     * 지금 화면에서 길게 누르기 메뉴를 띄우지 않아야 하는지.
     *
     * <p>홈의 바로가기를 누른 직후에는 웹뷰의 주소(`pageUrl`)가 아직 홈이라도 `currentUrl`이
     * 이미 옮겨 가 있을 수 있어 둘 다 본다 (SNS 앱 자동 연결을 막을 때와 같은 이유).
     */
    static boolean hidesLongPressMenu(String pageUrl, String currentUrl) {
        return isAsset(pageUrl) || isAsset(currentUrl);
    }
}
