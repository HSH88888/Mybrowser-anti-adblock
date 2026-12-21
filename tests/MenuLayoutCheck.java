package com.hsh.mybrowser;

/**
 * 더보기 카드 자리 확인(MenuLayout) — 1.0.101.
 * 카드가 **하단 7칸(하단 바)과 시스템 내비게이션 바를 절대 덮지 않고**, 위로는 상태바 아래에서 멈추는지
 * 폴드8 전면 커버·펼친 세로·펼친 가로 크기로 숫자를 확인한다.
 * 안드로이드 없이 돎. 실행: bash tools/check_compile.sh
 */
public class MenuLayoutCheck {
    static int pass, fail;

    /** 이 환경은 dp→px를 모르므로 1dp = 3px 로 두고 계산한다 (비율만 보면 된다) */
    static final int S = 3;
    static final int GAP = MenuLayout.GAP_DP * S;
    static final int STATUS = 28 * S, NAV = 24 * S, BAR = 56 * S;

    static void eq(String name, Object want, Object got) {
        boolean ok = want == null ? got == null : want.equals(got);
        if (ok) pass++;
        else fail++;
        System.out.println((ok ? "  PASS " : "  FAIL ") + name + (ok ? "" : "  → 기대 " + want + ", 실제 " + got));
    }

    static void yes(String name, boolean ok) {
        eq(name, true, ok);
    }

    /** 하단 바가 보이는 보통 경우: 카드 아래 끝 = 하단 바 윗변 − 8dp */
    static int visible(int screenH) {
        int barTop = screenH - NAV - BAR;
        return MenuLayout.cardBottomY(screenH, NAV, barTop, BAR, GAP);
    }

    public static void main(String[] args) {
        System.out.println("더보기 카드 자리 (1.0.101 · MenuLayout — 하단 바·내비 바를 덮지 않는지)");

        // 폴드8 세 화면 (dp = 폴드8 실제 크기 근처)
        int cover = 882 * S;        // 전면 커버 세로 (좁고 길다)
        int folded = 829 * S;       // 펼친 세로
        int landscape = 690 * S;    // 펼친 가로

        for (int[] s : new int[][]{{cover, 882}, {folded, 829}, {landscape, 690}}) {
            int screenH = s[0];
            String tag = s[1] + "dp";
            int bottom = visible(screenH);
            int maxH = MenuLayout.maxHeight(STATUS, bottom, GAP);
            yes(tag + ": 카드 아래 끝이 하단 바 위 8dp (하단 바를 덮지 않음)", bottom == screenH - NAV - BAR - GAP);
            yes(tag + ": 카드+하단 바+내비 바가 화면 안에 들어감", bottom + BAR + NAV <= screenH);
            yes(tag + ": 카드 위 끝이 상태바 아래 8dp", bottom - maxH == STATUS + GAP);
            yes(tag + ": 창 y 오프셋 = 하단 바 + 내비 인셋 + 8dp",
                    MenuLayout.bottomOffset(screenH, bottom) == BAR + NAV + GAP);
            yes(tag + ": 목록 높이는 남는 만큼", MenuLayout.bodyHeight(maxH, 0) == maxH);
            yes(tag + ": 머리·버전 줄을 빼고 남는 만큼만", MenuLayout.bodyHeight(maxH, 200) == maxH - 200);
        }

        // ⛶ 전체 페이지에서 하단 바가 화면 밖으로 내려가 있을 때 (자리를 비움) → 내비게이션 바 위 8dp
        eq("하단 바가 안 보이면 그 높이를 빼지 않고 내비 바 위 8dp", cover - NAV - GAP,
                MenuLayout.cardBottomY(cover, NAV, -1, 0, GAP));
        // 아직 배치 전이라 하단 바 높이를 못 쟀다(0 대신 56dp로 넘김) → 하단 바 자리를 미리 빼 둔다
        eq("하단 바 높이를 못 쟀으면 56dp로 어림", cover - NAV - BAR - GAP,
                MenuLayout.cardBottomY(cover, NAV, -1, BAR, GAP));
        // 하단 바가 화면 아래로 밀려 있어도(번역된 위치) 내비게이션 바 위에서 멈춘다
        eq("하단 바가 아래로 밀려 있어도 내비 바 위", cover - NAV - GAP,
                MenuLayout.cardBottomY(cover, NAV, cover + 40, BAR, GAP));
        // 가로 화면·키보드처럼 내비 인셋이 큰 경우
        int bigNav = 90 * S;
        eq("내비 인셋이 크면 그 위 8dp", cover - bigNav - GAP,
                MenuLayout.cardBottomY(cover, bigNav, -1, 0, GAP));

        // 자리가 모자랄 때는 카드가 작아질지언정 하단 바를 덮지 않는다 (최소 높이로 넘기지 않음)
        int tiny = 120 * S;
        int tinyBottom = visible(tiny);
        int tinyMax = MenuLayout.maxHeight(STATUS, tinyBottom, GAP);
        yes("아주 낮은 화면에서도 카드가 하단 바를 덮지 않음", 0 <= tinyMax && tinyBottom + BAR + NAV <= tiny);
        eq("머리 줄이 더 크면 목록 높이는 0 (음수 아님)", 0, MenuLayout.bodyHeight(tinyMax, tinyMax + 10));

        // 이상한 값이 와도 음수·화면 밖으로 나가지 않는다
        eq("화면 높이 0 이면 카드 아래 끝 0", 0, MenuLayout.cardBottomY(0, NAV, -1, BAR, GAP));
        eq("화면 밖을 가리키는 하단 바 y 는 무시", cover - NAV - GAP,
                MenuLayout.cardBottomY(cover, NAV, cover * 2, BAR, GAP));

        // 여유·어림값 상수는 한 곳 (BrowserMenu가 이 값을 쓴다)
        eq("여유 8dp", 8, MenuLayout.GAP_DP);
        eq("하단 바 최소 높이 56dp", 56, MenuLayout.BAR_MIN_DP);

        // 2.0.55 바둑판 모양 — 폴드 세 화면의 칸 수·카드 폭
        System.out.println("더보기 바둑판 (2.0.55 · 칸 수·카드 폭)");
        eq("전면 화면 344dp → 4칸", 4, MenuLayout.gridColumns(344));
        eq("전면 화면 카드 폭 = 344−16", 328, MenuLayout.gridCardWidthDp(344));
        eq("펼침 세로 690dp → 6칸", 6, MenuLayout.gridColumns(690));
        eq("펼침 세로 카드 폭 560dp 상한", 560, MenuLayout.gridCardWidthDp(690));
        eq("펼침 가로 880dp → 8칸", 8, MenuLayout.gridColumns(880));
        eq("펼침 가로 카드 폭 760dp 상한", 760, MenuLayout.gridCardWidthDp(880));
        yes("카드가 화면 밖으로 안 나감 (480dp)", MenuLayout.gridCardWidthDp(480) <= 480 - 16);
        yes("아주 좁아도 220dp 아래로 안 줄어듦", MenuLayout.gridCardWidthDp(200) == 220);

        System.out.println(pass + "/" + (pass + fail) + " 통과");
        if (fail > 0) System.exit(1);
    }
}
