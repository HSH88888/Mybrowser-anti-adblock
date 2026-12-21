package com.hsh.mybrowser;

/**
 * 손가락 확대 항상 허용: 사이트가 막아 둔 확대(viewport user-scalable=no 등)를 풂 (assets/js/force_zoom.js).
 * 켜기/끄기는 점 3개 메뉴(BrowserMenu.M_ZOOM, Prefs.FORCE_ZOOM, 기본 켬).
 * 유튜브는 뺌 — 두 번 톡 = 앞뒤 이동과 겹칠 수 있어서.
 */
final class ForceZoom implements Feature {
    final MainActivity a;

    ForceZoom(MainActivity a) {
        this.a = a;
    }

    @Override
    public String pageScript(String url) {
        return Prefs.forceZoom(a.prefs) && !LinkRouter.isYouTube(url) ? Js.FORCE_ZOOM : "";
    }
}
