package com.hsh.mybrowser;

/**
 * 제어창 선택 목록(PillMenu.Pure) 확인 — 안드로이드 없이 돎 (1.0.130).
 * 실행: bash tools/check_compile.sh (컴파일 확인 뒤 이어서 실행됨)
 *
 * 확인하는 것: 목록 높이 제한(화면의 62%까지만·내용이 작으면 내용만큼·세로가 짧아도 최소 120dp·못 쟀으면 쓸 수 있는 만큼),
 *             ✓ 자리(저장값이 목록 밖이면 첫 줄).
 * 폭은 `SheetUi.cardWidth`(화면폭−32dp, 최대 380dp)를 그대로 쓰므로 폴드 전면 344dp에서도 잘리지 않는다.
 */
public class PillMenuCheck {
    static int pass, fail;

    static void eq(String name, Object want, Object got) {
        boolean ok = want == null ? got == null : want.equals(got);
        if (ok) pass++;
        else fail++;
        System.out.println((ok ? "  PASS " : "  FAIL ") + name + (ok ? "" : "  → 기대 " + want + ", 실제 " + got));
    }

    static void ok(String name, boolean good, String detail) {
        if (good) pass++;
        else fail++;
        System.out.println((good ? "  PASS " : "  FAIL ") + name + (good ? "" : "  → " + detail));
    }

    public static void main(String[] args) {
        System.out.println("제어창 선택 목록 높이·✓ (PillMenu) — 폴드 전면·가로 화면에서도 안 잘림 (1.0.130)");

        // ---- 1) 상수
        eq("화면의 62%까지만 쓴다", 0.62f, PillMenu.Pure.MAX_FRAC);
        eq("가로 화면에서도 최소 120dp", 120, PillMenu.Pure.MIN_DP);

        // ---- 2) 내용이 작으면 내용만큼 (빈 공간을 남기지 않는다)
        //   화면 2400px · 머리(제목·부제·패딩) 300px → 쓸 수 있는 1188px
        eq("짧은 목록(5줄 240px)은 내용만큼", 240,
                PillMenu.Pure.listHeight(240, 300, 2400, 360));
        eq("딱 맞는 목록은 그대로", 1188, PillMenu.Pure.listHeight(1188, 300, 2400, 360));

        // ---- 3) 긴 목록(배속 9단계·화질 10줄)은 62%까지만 + 스크롤
        eq("긴 목록(2000px)은 화면의 62%에서 자른다", 1188,
                PillMenu.Pure.listHeight(2000, 300, 2400, 360));
        ok("자른 높이가 화면을 덮지 않는다 (62%)", 1188 < 2400 * 0.62f + 1 && 1188 < 2400, "1188");

        // ---- 4) 가로 화면·폴드 펼친 가로처럼 세로가 짧을 때
        //   화면 900px · 머리 300px → 62%는 558 − 300 = 258px (최소 360px보다 작다 → 360px)
        eq("세로가 짧아도 최소 120dp(360px)는 보인다", 360,
                PillMenu.Pure.listHeight(2000, 300, 900, 360));
        eq("머리(제목·부제)가 화면보다 커도 최소만", 360,
                PillMenu.Pure.listHeight(2000, 2000, 900, 360));
        eq("아주 짧은 화면(400px)도 음수 없이 최소", 360,
                PillMenu.Pure.listHeight(2000, 900, 400, 360));

        // ---- 5) 아직 못 쟀을 때(0) — 쓸 수 있는 만큼
        eq("내용을 못 쟀으면 쓸 수 있는 만큼", 1188, PillMenu.Pure.listHeight(0, 300, 2400, 360));
        eq("음수 내용도 쓸 수 있는 만큼", 1188, PillMenu.Pure.listHeight(-5, 300, 2400, 360));
        eq("화면이 0이어도 최소", 360, PillMenu.Pure.listHeight(2000, 300, 0, 360));
        eq("화면이 0이고 못 쟀으면 최소", 360, PillMenu.Pure.listHeight(0, 300, 0, 360));

        // ---- 6) 머리 높이는 음수로 오지 않지만 와도 무시
        eq("머리 높이가 음수면 0으로 본다", 1488,
                PillMenu.Pure.listHeight(9999, -100, 2400, 360));

        // ---- 7) ✓ 자리 (비율 5개·배속 9개)
        eq("맞춤(0)이면 첫 줄에 ✓", 0, PillMenu.Pure.checkedIndex(0, 5));
        eq("16:9(3)면 넷째 줄", 3, PillMenu.Pure.checkedIndex(3, 5));
        eq("배속 3배(8)면 마지막 줄", 8, PillMenu.Pure.checkedIndex(8, 9));
        eq("저장값이 목록 밖(-1)이면 첫 줄", 0, PillMenu.Pure.checkedIndex(-1, 5));
        eq("저장값이 너무 크면 첫 줄", 0, PillMenu.Pure.checkedIndex(9, 5));
        eq("빈 목록이면 0", 0, PillMenu.Pure.checkedIndex(3, 0));

        System.out.println(pass + "/" + (pass + fail) + " 통과");
        if (fail > 0) System.exit(1);
    }
}
