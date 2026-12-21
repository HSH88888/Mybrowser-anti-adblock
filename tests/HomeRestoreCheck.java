package com.hsh.mybrowser;

/**
 * 앱을 다시 열 때 currentUrl 맞추기(HomeRestore) 확인 — 안드로이드 없이 돎 (1.0.113).
 * 실행: bash tools/check_compile.sh
 */
public class HomeRestoreCheck {
    static int pass, fail;

    static void eq(String name, Object want, Object got) {
        boolean ok = want == null ? got == null : want.equals(got);
        if (ok) pass++;
        else fail++;
        System.out.println((ok ? "  PASS " : "  FAIL ") + name + (ok ? "" : "  → 기대 " + want + ", 실제 " + got));
    }

    public static void main(String[] args) {
        System.out.println("앱 복원 시 홈 바로가기 빈 화면 막기 (1.0.113 · HomeRestore)");
        String home = "file:///android_asset/home.html";
        String web = "https://m.naver.com/";

        // 복원된 주소가 있으면 그것으로 currentUrl을 맞춘다 (홈이면 getDials가 바로가기를 돌려줌)
        eq("복원된 홈 주소를 채택", home, HomeRestore.adopt(home, ""));
        eq("복원된 웹 주소를 채택", web, HomeRestore.adopt(web, ""));
        eq("이미 알고 있던 주소는 유지", web, HomeRestore.adopt("", web));
        eq("빈 문자열이면 지금 값 유지", web, HomeRestore.adopt("   ", web));
        eq("null이면 지금 값 유지 (restoreState 직후 getUrl이 아직 빈 때)", "", HomeRestore.adopt(null, ""));
        eq("둘 다 null이면 그대로", null, HomeRestore.adopt(null, null));
        eq("앞뒤 공백은 떼어 냄", home, HomeRestore.adopt(" " + home + " ", ""));

        // RELOAD_URL로 다시 열 때 홈이면 goHome
        eq("RELOAD_URL이 홈이면 goHome", true, HomeRestore.reopenHome(home));
        eq("RELOAD_URL이 웹페이지면 loadUrl", false, HomeRestore.reopenHome(web));
        eq("RELOAD_URL이 비었으면 홈 아님", false, HomeRestore.reopenHome(""));

        // onPageFinished가 홈에 보내는 스크립트: refreshDials가 있을 때만, 진짜 타일이 없을 때만
        String js = HomeRestore.REDRAW_JS;
        eq("홈 다시 그리기 스크립트에 refreshDials 있음", true, js.contains("window.refreshDials"));
        eq("진짜 타일(.tile:not(.add))이 없을 때만 부름", true, js.contains("#grid .tile:not(.add)"));
        eq("홈 JS 함수 이름과 같음", true, js.contains("refreshDials();"));

        System.out.println(pass + "/" + (pass + fail) + " 통과");
        if (fail > 0) System.exit(1);
    }
}
