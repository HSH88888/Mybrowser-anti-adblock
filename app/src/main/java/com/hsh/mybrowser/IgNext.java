package com.hsh.mybrowser;

/**
 * 인스타그램 프로필 넘겨보기: 프로필에서 연 게시물을 위아래로 쓸어 다음/이전, ⇊ 켜면 자동으로 다음 게시물.
 * 실제 일은 전부 assets/js/ig_next.js (CLAUDE.md 함정 참고). 자바 쪽은 인스타그램 페이지에 넣기만.
 */
final class IgNext implements Feature {
    final MainActivity a;

    IgNext(MainActivity a) {
        this.a = a;
    }

    @Override
    public String pageScript(String url) {
        return LinkRouter.isInstagram(url) ? Js.IG_NEXT : "";
    }
}
