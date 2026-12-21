package com.hsh.mybrowser;

/**
 * 홈 화면 판별(HomeUrl) 확인 — 안드로이드 없이 돎 (1.0.130).
 * 실행: bash tools/check_compile.sh (컴파일 확인 뒤 이어서 실행됨)
 *
 * 확인하는 것: 정확히 `home.html`만 홈 / 쿼리·앵커는 같은 홈 / 이름이 비슷한 다른 asset·외부 주소는 홈 아님 /
 *             null·빈 값·공백 / 대소문자.
 */
public class HomeUrlCheck {
    static int pass, fail;

    static void eq(String name, Object want, Object got) {
        boolean ok = want == null ? got == null : want.equals(got);
        if (ok) pass++;
        else fail++;
        System.out.println((ok ? "  PASS " : "  FAIL ") + name + (ok ? "" : "  → 기대 " + want + ", 실제 " + got));
    }

    static final String HOME = "file:///android_asset/home.html";

    public static void main(String[] args) {
        System.out.println("홈 화면 판별 (HomeUrl) — 정확한 홈 주소 기준 (1.0.130)");

        // ---- 1) 홈
        eq("홈 주소", Boolean.TRUE, HomeUrl.isHome(HOME));
        eq("홈 + 쿼리", Boolean.TRUE, HomeUrl.isHome(HOME + "?v=1"));
        eq("홈 + 앵커", Boolean.TRUE, HomeUrl.isHome(HOME + "#grid"));
        eq("홈 + 쿼리 + 앵커", Boolean.TRUE, HomeUrl.isHome(HOME + "?v=1#grid"));
        eq("앞뒤 공백은 떼고 본다", Boolean.TRUE, HomeUrl.isHome("  " + HOME + "  "));

        // ---- 2) 홈이 아닌 것 (1.0.130 전에는 모두 '홈'으로 잘못 판정됐다 — 느슨한 startsWith)
        eq("다른 asset 페이지", Boolean.FALSE, HomeUrl.isHome("file:///android_asset/settings.html"));
        eq("asset 폴더의 스크립트", Boolean.FALSE, HomeUrl.isHome("file:///android_asset/js/aspect.js"));
        eq("이름이 비슷한 파일", Boolean.FALSE, HomeUrl.isHome("file:///android_asset/home.html.bak"));
        eq("이름이 비슷한 파일 2", Boolean.FALSE, HomeUrl.isHome("file:///android_asset/home2.html"));
        eq("홈 폴더 주소", Boolean.FALSE, HomeUrl.isHome("file:///android_asset/home.html/"));
        eq("다른 방식의 asset 주소", Boolean.FALSE, HomeUrl.isHome("file://android_asset/home.html"));
        eq("외부 사이트", Boolean.FALSE, HomeUrl.isHome("https://m.naver.com"));
        eq("주소의 일부로 들어간 경우", Boolean.FALSE, HomeUrl.isHome("https://example.com/?u=" + HOME));
        eq("file:// 안의 다른 폴더", Boolean.FALSE, HomeUrl.isHome("file:///sdcard/home.html"));

        // ---- 3) 비어 있는 값·대소문자
        eq("null", Boolean.FALSE, HomeUrl.isHome(null));
        eq("빈 문자열", Boolean.FALSE, HomeUrl.isHome(""));
        eq("공백만", Boolean.FALSE, HomeUrl.isHome("   "));
        eq("쿼리·앵커만", Boolean.FALSE, HomeUrl.isHome("?v=1"));
        eq("대소문자가 다르면 홈 아님 (asset 경로는 대소문자를 가린다)", Boolean.FALSE,
                HomeUrl.isHome("file:///android_asset/Home.html"));

        // ---- 4) isAsset은 느슨한 그대로 (길게 누르기 메뉴 판단용) — 홈 판별에 다시 쓰지 않는다
        eq("isAsset: 다른 asset 페이지도 참", Boolean.TRUE, HomeUrl.isAsset("file:///android_asset/settings.html"));
        eq("isAsset: 외부 사이트는 거짓", Boolean.FALSE, HomeUrl.isAsset("https://m.naver.com"));
        eq("isAsset: null", Boolean.FALSE, HomeUrl.isAsset(null));

        System.out.println(pass + "/" + (pass + fail) + " 통과");
        if (fail > 0) System.exit(1);
    }
}
