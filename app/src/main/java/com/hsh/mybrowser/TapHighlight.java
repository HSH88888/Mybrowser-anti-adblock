package com.hsh.mybrowser;

/**
 * 사진으로 된 커뮤니티 글을 스크롤할 때 이미지·이미지 링크가 파랗게 번쩍이는 것을 없앤다 (2.0.25 — 사용자 요청).
 *
 * <p>웹뷰(크롬)는 누를 수 있는 것에 `-webkit-tap-highlight-color`로 기본 파란 표시를 칠한다. 사진 게시글은
 * 사진 한 장이 링크라서 스크롤하다 스치기만 해도 사진이 번쩍인다. `assets/js/tap_highlight.js`가
 * <b>이미지·이미지 링크에만</b> 그 색을 투명으로 바꿔 넣는다 — 전체 요소(`*`)가 아니라서 일반 글 링크의
 * 눌림 표시는 그대로 남는다.
 *
 * <p>기능 하나 = 파일 하나(Feature) — 홈(우리 화면)에는 넣지 않고, 페이지가 바뀔 때마다 앱이 넣어 준다.
 * 판단·스크립트는 `Js.TAP_HIGHLIGHT` 한 곳.
 */
final class TapHighlight implements Feature {
    final MainActivity a;

    TapHighlight(MainActivity a) {
        this.a = a;
    }

    /** 새 페이지마다 넣을 스타일 (홈 화면은 우리가 그린 화면이라 뺀다) */
    @Override
    public String pageScript(String url) {
        return MainActivity.isHome(url) ? "" : Js.TAP_HIGHLIGHT;
    }
}
