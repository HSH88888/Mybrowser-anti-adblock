package com.hsh.mybrowser;

/**
 * 웹 화면 엔진이 죽었을 때 다시 열 곳 판단(RenderRecovery.Pure) 확인 — 안드로이드 없이 돎 (2.0.44).
 * 실행: bash tools/check_compile.sh
 */
public class RenderRecoveryCheck {
    static int pass, fail;

    static void eq(String name, Object want, Object got) {
        boolean ok = want == null ? got == null : want.equals(got);
        if (ok) pass++;
        else fail++;
        System.out.println((ok ? "  PASS " : "  FAIL ") + name + (ok ? "" : "  → 기대 " + want + ", 실제 " + got));
    }

    public static void main(String[] args) {
        System.out.println("연달아 죽었는지 (20초)");
        long now = 5_000_000L;
        eq("처음 → 아님", false, RenderRecovery.Pure.repeated(0, now));
        eq("5초 전에 죽음 → 연달아", true, RenderRecovery.Pure.repeated(now - 5_000, now));
        eq("20초 딱 → 연달아", true, RenderRecovery.Pure.repeated(now - 20_000, now));
        eq("20초 넘음 → 아님", false, RenderRecovery.Pure.repeated(now - 20_001, now));
        eq("시계가 거꾸로(미래 시각) → 아님", false, RenderRecovery.Pure.repeated(now + 10, now));

        System.out.println("다시 열 주소");
        String yt = "https://m.youtube.com/watch?v=abc";
        eq("보던 https 페이지를 다시 연다", yt, RenderRecovery.Pure.target(yt, false));
        eq("http도 다시 연다", "http://example.com/", RenderRecovery.Pure.target("http://example.com/", false));
        eq("앞뒤 공백은 뗀다", yt, RenderRecovery.Pure.target("  " + yt + " ", false));
        eq("연달아 죽으면 홈", HomeUrl.HOME, RenderRecovery.Pure.target(yt, true));
        eq("홈에서 죽으면 홈", HomeUrl.HOME, RenderRecovery.Pure.target(HomeUrl.HOME, false));
        eq("빈 주소 → 홈", HomeUrl.HOME, RenderRecovery.Pure.target("", false));
        eq("null → 홈", HomeUrl.HOME, RenderRecovery.Pure.target(null, false));
        eq("data: 주소는 다시 열지 않음 → 홈", HomeUrl.HOME, RenderRecovery.Pure.target("data:text/html,x", false));
        eq("javascript: → 홈", HomeUrl.HOME, RenderRecovery.Pure.target("javascript:alert(1)", false));
        eq("다시 연 홈은 홈 판별을 통과", true, HomeUrl.isHome(RenderRecovery.Pure.target(null, false)));

        System.out.println("안내 한 줄");
        eq("메모리 부족 · 다시 열기", "메모리가 부족해 웹 화면이 닫혔어요 · 페이지를 다시 열게요",
                RenderRecovery.Pure.message(false, false));
        eq("충돌 · 연달아 → 홈", "웹 화면이 멈췄어요 · 같은 페이지가 계속 멈춰서 홈을 열게요",
                RenderRecovery.Pure.message(true, true));

        System.out.println(pass + "/" + (pass + fail) + " 통과");
        if (fail > 0) System.exit(1);
    }
}
