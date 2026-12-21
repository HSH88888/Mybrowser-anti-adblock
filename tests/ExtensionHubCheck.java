package com.hsh.mybrowser;

/** 독립 확장 허브(ExtensionHub.Pure) 확인 — 안드로이드 없이 JDK로 돎 */
public class ExtensionHubCheck {
    static int pass, fail;

    static void eq(String name, Object want, Object got) {
        boolean ok = want == null ? got == null : want.equals(got);
        if (ok) pass++;
        else fail++;
        System.out.println((ok ? "  PASS " : "  FAIL ") + name + (ok ? "" : "  → 기대 " + want + ", 실제 " + got));
    }

    public static void main(String[] args) {
        System.out.println("독립 확장 허브 (ExtensionHub.Pure)");

        eq("기본 확장 1개 등록", 1, ExtensionHub.Pure.ALL.length);
        eq("유튜브 이중 자막 기본 꺼짐", false, ExtensionHub.Pure.ALL[0].defaultOn);
        eq("유튜브 watch 매칭", true,
                ExtensionHub.Pure.matchesUrl(ExtensionHub.Pure.EXT_YT_LR, "https://m.youtube.com/watch?v=abc"));
        eq("유튜브 shorts 매칭", true,
                ExtensionHub.Pure.matchesUrl(ExtensionHub.Pure.EXT_YT_LR, "https://m.youtube.com/shorts/xyz"));
        eq("인스타그램은 비매칭", false,
                ExtensionHub.Pure.matchesUrl(ExtensionHub.Pure.EXT_YT_LR, "https://www.instagram.com/"));
        eq("teardown 함수 호출 형식", "if(window.__mybExtOff_yt_lr)window.__mybExtOff_yt_lr();",
                ExtensionHub.Pure.teardownJs(ExtensionHub.Pure.EXT_YT_LR));
        eq("켜진 확장 없음 요약", "꺼짐", ExtensionHub.Pure.summary(0, 1));
        eq("1개 켜짐 요약", "켜짐 · 1개", ExtensionHub.Pure.summary(1, 1));

        System.out.println(pass + "/" + (pass + fail) + " 통과");
        if (fail > 0) System.exit(1);
    }
}
