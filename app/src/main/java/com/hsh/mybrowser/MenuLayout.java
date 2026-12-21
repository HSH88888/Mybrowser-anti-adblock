package com.hsh.mybrowser;

/**
 * 더보기(⋮) 카드가 화면 어디에·얼마나 크게 뜰지 계산하는 곳 — 1.0.101.
 *
 * <p>1.0.100까지는 카드 높이를 `화면높이 − (상태바 + 12dp) − (하단 바 + 내비 인셋 + 6dp) − 4dp`로 어림했는데,
 * 하단 바 높이를 아직 못 잰 순간(0)이나 ⛶ 전체 페이지에서 하단 바가 화면 밖으로 내려가 있는 순간에는
 * 카드가 **하단 7칸·시스템 내비게이션 바를 덮었다**. 이제는
 * <ul>
 *   <li>카드 아래 끝 = (하단 바의 실제 화면 y, 없으면 화면 − 내비 인셋) − <b>여유 8dp</b></li>
 *   <li>카드 위 끝 = 상태바 아래 <b>여유 8dp</b></li>
 * </ul>
 * 두 선 사이만 쓴다. 화면 크기는 `rootView` 높이(모르면 displayMetrics), 하단 바 높이는 잰 값(모르면 56dp)을 넘긴다.
 *
 * <p>안드로이드 클래스를 쓰지 말 것 (CLAUDE.md 함정: ClassFormatError) — `tests/MenuLayoutCheck.java`가
 * 폴드8 전면 커버·펼친 세로·펼친 가로 크기로 이 계산을 확인한다.
 */
final class MenuLayout {
    private MenuLayout() {
    }

    /** 카드와 하단 바·시스템 바 사이에 남기는 여유 (dp) */
    static final int GAP_DP = 8;

    /** 하단 바 높이를 아직 못 쟀을 때(0) 어림값 (dp) — 하단 칸 최소 높이 56dp */
    static final int BAR_MIN_DP = 56;

    /**
     * 카드 아래 끝이 놓일 화면 y.
     *
     * @param screenH  화면(창) 높이 px
     * @param navInset 시스템 하단 인셋 px (내비게이션 바·키보드)
     * @param barTopY  하단 바 윗변의 화면 y (모르면 0 이하) — 폴드 펴기·접기·⛶ 이동까지 반영된 실제 위치
     * @param barH     하단 바 높이 px (모르면 0 이하)
     * @param gap      여유 px
     */
    static int cardBottomY(int screenH, int navInset, int barTopY, int barH, int gap) {
        int nav = Math.max(0, navInset);
        int barLine = barTopY > 0 ? barTopY : screenH - nav - Math.max(0, barH);
        int limit = Math.min(Math.min(barLine, screenH - nav), Math.max(0, screenH));
        return Math.max(0, limit - Math.max(0, gap));
    }

    /** 카드가 쓸 수 있는 최대 높이 — 위는 상태바 아래 gap, 아래는 카드 아래 끝 */
    static int maxHeight(int statusInset, int cardBottomY, int gap) {
        int top = Math.max(0, statusInset) + Math.max(0, gap);
        return Math.max(0, cardBottomY - top);
    }

    /** PopupWindow.showAtLocation(BOTTOM)의 y 오프셋 — 창 아래 끝을 카드 아래 끝에 두는 값 */
    static int bottomOffset(int screenH, int cardBottomY) {
        return Math.max(0, screenH - cardBottomY);
    }

    /**
     * 목록(ScrollView)에 줄 높이 — 카드 전체가 maxHeight를 넘지 않게.
     * 머리·구분선·버전 줄을 다 더한 `fixed`를 빼고 남은 만큼만 준다(모자라면 0).
     */
    static int bodyHeight(int maxH, int fixed) {
        return Math.max(0, Math.max(0, maxH) - Math.max(0, fixed));
    }

    /**
     * 더보기 바둑판 칸 수 (2.0.55) — 폴드 전면(약 344dp) 4칸 · 펼침 세로 6칸 · 펼침 가로 8칸.
     *
     * @param screenDp 창 폭 dp
     */
    static int gridColumns(int screenDp) {
        if (screenDp < 480) return 4;
        if (screenDp < 780) return 6;
        return 8;
    }

    /** 바둑판 카드 폭 (dp) — 칸 수마다 상한, 화면에서는 양옆 8dp씩 남긴다 (최소 220dp) */
    static int gridCardWidthDp(int screenDp) {
        int cols = gridColumns(screenDp);
        int max = cols == 4 ? 380 : cols == 6 ? 560 : 760;
        return Math.max(220, Math.min(max, screenDp - 16));
    }
}
