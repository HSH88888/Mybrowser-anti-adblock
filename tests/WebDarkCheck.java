package com.hsh.mybrowser;

/**
 * 웹페이지 다크 모드 방식 고르기 확인 (WebDarkMode.Pure) — 어느 경우에 웹뷰 알고리즘 다크를 켜고,
 * 어느 경우에 CSS 필터(web_dark.js)를 넣는지. 둘을 같이 쓰면 이중으로 어두워지므로 겹치면 안 된다.
 * 안드로이드 없이 돎. 실행: bash tools/check_compile.sh
 */
public class WebDarkCheck {
    static int pass, fail;

    static void eq(String name, Object want, Object got) {
        boolean ok = want == null ? got == null : want.equals(got);
        if (ok) pass++;
        else fail++;
        System.out.println((ok ? "  PASS " : "  FAIL ") + name + (ok ? "" : "  → 기대 " + want + ", 실제 " + got));
    }

    public static void main(String[] args) {
        System.out.println("웹페이지 다크 모드 (1.0.106 · WebDarkMode.Pure)");

        // 끄면 둘 다 없음
        eq("꺼짐 · 다크 · 33+ → 아무것도 안 켬",
                false, WebDarkMode.Pure.nativeDark(false, true, true));
        eq("꺼짐 · 다크 · 33+ → CSS도 없음",
                false, WebDarkMode.Pure.cssFilter(false, true, true));
        eq("꺼짐 · 화이트 · 옛 웹뷰 → CSS도 없음",
                false, WebDarkMode.Pure.cssFilter(false, false, false));

        // 앱 다크 + 안드로이드 13(API 33)+ = 알고리즘 다크만 (사진·영상 왜곡 없음)
        eq("켬 · 다크 · 33+ → 알고리즘 다크",
                true, WebDarkMode.Pure.nativeDark(true, true, true));
        eq("켬 · 다크 · 33+ → CSS 필터는 안 넣음 (이중으로 어두워지지 않게)",
                false, WebDarkMode.Pure.cssFilter(true, true, true));

        // 앱 화이트이거나 API < 33 = CSS 필터 (알고리즘 다크는 다크 테마에서만 동작)
        eq("켬 · 화이트 · 33+ → CSS 필터",
                true, WebDarkMode.Pure.cssFilter(true, false, true));
        eq("켬 · 화이트 · 33+ → 알고리즘 다크는 안 켬",
                false, WebDarkMode.Pure.nativeDark(true, false, true));
        eq("켬 · 다크 · 33 미만 → CSS 필터",
                true, WebDarkMode.Pure.cssFilter(true, true, false));
        eq("켬 · 화이트 · 33 미만 → CSS 필터",
                true, WebDarkMode.Pure.cssFilter(true, false, false));

        // 홈 화면은 자체 테마라 CSS를 넣지 않는다
        eq("켬 · 화이트 · 홈 → CSS 안 넣음",
                false, WebDarkMode.Pure.cssForPage(true, false, true, true));
        eq("켬 · 화이트 · 웹페이지 → CSS 넣음",
                true, WebDarkMode.Pure.cssForPage(true, false, true, false));

        // 알고리즘 다크가 있는 버전 상수 (안드로이드 13 = API 33)
        eq("알고리즘 다크 기준 = API 33", 33, WebDarkMode.ALGORITHMIC_SDK);

        // 1.0.110 테마 연동 — 연동이 켜져 있을 때만 테마에 맞춰 바꾸고, 꺼져 있으면 지금 값을 그대로 둔다
        eq("연동 켬 · 테마 다크 · 웹 다크 꺼짐 → 켜야 함",
                true, WebDarkMode.Pure.changes(true, true, false));
        eq("연동 켬 · 테마 화이트 · 웹 다크 켜짐 → 꺼야 함",
                true, WebDarkMode.Pure.changes(true, false, true));
        eq("연동 켬 · 이미 같은 값(다크·켜짐) → 건드리지 않음",
                false, WebDarkMode.Pure.changes(true, true, true));
        eq("연동 켬 · 이미 같은 값(화이트·꺼짐) → 건드리지 않음",
                false, WebDarkMode.Pure.changes(true, false, false));
        eq("연동 꺼짐 · 테마 다크 · 웹 다크 꺼짐 → 수동 상태 그대로 (안 바꿈)",
                false, WebDarkMode.Pure.changes(false, true, false));
        eq("연동 꺼짐 · 테마 화이트 · 웹 다크 켜짐 → 수동 상태 그대로 (안 바꿈)",
                false, WebDarkMode.Pure.changes(false, false, true));

        // 1.0.114 양방향 — 웹 다크를 켜고 끌 때(🌙·앱 설정) 앱 테마도 함께 (테마 → 웹 다크의 반대 방향)
        eq("1.0.114 연동 켬 · 웹 다크 켬 · 테마 화이트 → 앱을 다크로",
                true, WebDarkMode.Pure.themeFollow(true, true, false));
        eq("1.0.114 연동 켬 · 웹 다크 끔 · 테마 다크 → 앱을 화이트로",
                true, WebDarkMode.Pure.themeFollow(true, false, true));
        eq("1.0.114 연동 켬 · 이미 같은 값(켬·다크) → 테마는 그대로 (불필요한 recreate 없음)",
                false, WebDarkMode.Pure.themeFollow(true, true, true));
        eq("1.0.114 연동 켬 · 이미 같은 값(끔·화이트) → 테마는 그대로",
                false, WebDarkMode.Pure.themeFollow(true, false, false));
        eq("1.0.114 연동 꺼짐 · 웹 다크 켬 · 테마 화이트 → 웹 다크만 바뀜 (테마 그대로)",
                false, WebDarkMode.Pure.themeFollow(false, true, false));
        eq("1.0.114 연동 꺼짐 · 웹 다크 끔 · 테마 다크 → 웹 다크만 바뀜 (테마 그대로)",
                false, WebDarkMode.Pure.themeFollow(false, false, true));
        // 두 방향은 같은 규칙을 반대에서 본 것 — 어느 쪽이든 '연동 켬 + 값이 다름'일 때만 참
        eq("1.0.114 두 방향이 서로 맞음 (changes ↔ themeFollow)",
                WebDarkMode.Pure.changes(true, false, true), WebDarkMode.Pure.themeFollow(true, true, false));

        System.out.println(pass + "/" + (pass + fail) + " 통과");
        if (fail > 0) System.exit(1);
    }
}
