package com.hsh.mybrowser;

/**
 * 홈 길게 누르기 판단(HomePress) 확인 — 안드로이드 없이 돎.
 * 실행: bash tools/check_compile.sh
 */
public class HomePressCheck {
    static int pass, fail;

    static void eq(String name, Object want, Object got) {
        boolean ok = want == null ? got == null : want.equals(got);
        if (ok) pass++;
        else fail++;
        System.out.println((ok ? "  PASS " : "  FAIL ") + name + (ok ? "" : "  → 기대 " + want + ", 실제 " + got));
    }

    public static void main(String[] args) {
        System.out.println("홈에서 길게 누르기 메뉴 막기 (1.0.93 · HomePress)");
        String home = "file:///android_asset/home.html";
        eq("홈 화면은 assets 안", true, HomePress.isAsset(home));
        eq("웹 페이지는 아님", false, HomePress.isAsset("https://naver.com/"));
        eq("빈 값", false, HomePress.isAsset(""));
        eq("null", false, HomePress.isAsset(null));
        eq("비슷한 이름의 외부 주소는 아님", false, HomePress.isAsset("https://example.com/file:///android_asset/x"));

        eq("홈이면 메뉴를 띄우지 않음", true, HomePress.hidesLongPressMenu(home, home));
        eq("웹 페이지에서는 그대로 띄움", false, HomePress.hidesLongPressMenu("https://naver.com/", "https://naver.com/"));
        // 바로가기를 누른 직후: 웹뷰 주소는 아직 홈 — 그 화면에서는 메뉴를 막는다
        eq("주소는 홈 · 현재 주소는 웹 → 화면이 홈이므로 메뉴 막음", true,
                HomePress.hidesLongPressMenu(home, "https://github.com/"));
        // 반대(웹뷰 주소가 이미 웹 · currentUrl이 홈)도 홈으로 봄 — 홈에서 튀어나온 순간의 첫 페이지
        eq("주소는 웹 · 현재 주소는 홈 → 메뉴 막음", true,
                HomePress.hidesLongPressMenu("https://github.com/", home));
        eq("둘 다 모를 때(null)는 메뉴를 막지 않음", false, HomePress.hidesLongPressMenu(null, null));
        eq("홈 파일 이름이 달라도(assets) 홈", true,
                HomePress.hidesLongPressMenu("file:///android_asset/folder.html", null));

        System.out.println(pass + "/" + (pass + fail) + " 통과");
        if (fail > 0) System.exit(1);
    }
}
