package com.hsh.mybrowser;

/**
 * 상단 줄(주소 알약 + ☆·↻·⇊·⛶·→)·하단 8칸(2.0.30)의 폭 계산 — 폴드8 전면 커버(약 344dp)에서도 맨 오른쪽 `→`와
 * 알약 밖 `🌙`가 화면 밖으로 밀려 잘리지 않는지 **숫자로** 확인하기 위한 곳 (1.0.99).
 *
 * <p>주소 알약(`urlPill`)은 `layout_weight=1, width=0`이라 남는 폭을 모두 받고, 그 안의 주소창(`urlBar`)도
 * `layout_weight=1, width=0` + `minWidth=0`이라 모자라면 0까지 줄어든다 — 그래서 고정 칸(아이콘)의 합이
 * 화면 폭을 넘지만 않으면 아이콘은 절대 밀려나지 않는다. 이 파일의 상수는 `BrowserBars.build`가 실제로 쓰고,
 * `tests/TopBarFitCheck.java`가 일반 자바로 폭 계산을 확인한다.
 *
 * <p><b>2.0.25 — 방패를 빼고 ⇊·⛶를 알약 안으로</b> (사용자 시안 2026-11-24): `[탭 · 주소 … · ☆ · ↻ · ⇊ · ⛶ · →] · 🌙`.
 * 방패(광고 차단)는 `더보기 › 광고 차단`에 그대로 있어 기능은 잃지 않고, 그 34dp가 주소창 몫으로 돌아갔다.
 * 세는 것은 **주소창을 누르지 않은 보통 모양**(☆·↻·⇊·⛶·→ + 🌙)이다 — 주소창을 누르면 ☆·↻·⇊·⛶·🌙가
 * 접히고 그 자리에 돋보기(36dp)·✦AI(64dp)가 들어와 오히려 폭이 넉넉해진다. 그래서 보통 모양이 가장 좁다.
 *
 * <p>※ 안드로이드 클래스를 쓰지 말 것 (CLAUDE.md 함정: ClassFormatError).
 */
final class TopBarFit {
    private TopBarFit() {
    }

    // 상단 줄 고정 폭 (dp) — BrowserBars.build와 한 곳에서 맞춘다
    /** 상단 줄 좌·우 여백 */
    static final int PAD_LEFT_DP = 6, PAD_RIGHT_DP = 4;
    /** 주소 알약 오른쪽 안쪽 여백 */
    static final int PILL_PAD_RIGHT_DP = 2;
    /** 주소창 맨 앞 [N] 창 목록 아이콘 폭 */
    static final int TABS_DP = 34;
    /** 알약 안 ☆ · ⟳ · ⇊ · ⛶ · → 칸 폭 (모두 같은 34dp). 2.0.25에서 방패 칸은 없앴다 */
    static final int STAR_DP = 34, RELOAD_DP = 34, AUTO_DP = 34, FS_DP = 34, GO_DP = 34;
    /** 🌙 웹페이지 다크 모드 (알약 밖 오른쪽) — WebDarkMode가 이 폭으로 넣는다 */
    static final int WEB_DARK_DP = 34;
    /** 인스타그램에서만 나오는 설정 버튼(☆ 왼쪽, 2.0.67) — 쇼츠 칩과 함께 나오는 일은 없다(유튜브 ≠ 인스타) */
    static final int IG_DP = 34;
    /** 유튜브 쇼츠에서만 나오는 '자동/반복' 칩 — WRAP_CONTENT(글자 2개 + 좌우 10dp)라 넉넉히 48dp로 본다 */
    static final int SHORTS_DP = 48, SHORTS_MARGIN_DP = 6;

    /** 주소창이 적어도 이만큼(≈ 글자 5~6개)은 보여야 편하다 — 이보다 좁아지면 폭을 줄일 곳을 다시 본다 */
    static final int URL_MIN_DP = 40;
    /** 가장 좁은 화면 기준 (폴드8 전면 커버 약 344dp) — 이 폭에서 다 들어가는지 확인한다 */
    static final int NARROW_SCREEN_DP = 344;

    /** 아이콘 칸들이 차지하는 폭 (dp) — 2.0.25: 방패 칸이 빠지면서 그 34dp가 주소창 몫이 된다 */
    static int fixedDp(boolean shortsChip) {
        int fixed = PAD_LEFT_DP + PAD_RIGHT_DP + PILL_PAD_RIGHT_DP + TABS_DP
                + STAR_DP + RELOAD_DP + AUTO_DP + FS_DP + GO_DP
                + WEB_DARK_DP;
        if (shortsChip) fixed += SHORTS_DP + SHORTS_MARGIN_DP;
        return fixed;
    }

    /** 인스타그램 화면: 쇼츠 칩 대신 인스타 설정 버튼 (2.0.67) */
    static int fixedDpInstagram() {
        return fixedDp(false) + IG_DP;
    }

    /** 이 화면 폭에서 주소창이 받는 폭 (dp) — 모자라면 0 */
    static int urlRoomDp(int screenDp, boolean shortsChip) {
        return Math.max(0, screenDp - fixedDp(shortsChip));
    }

    /** 이 화면 폭에서 아이콘 전부가 다 들어가는지 (⛶가 잘리지 않는 조건 — 주소창은 0까지 줄 수 있다) */
    static boolean fits(int screenDp, boolean shortsChip) {
        return screenDp > 0 && screenDp >= fixedDp(shortsChip);
    }

    /** 아이콘 전부 + 주소창 최소 폭(URL_MIN_DP)이 함께 들어가는지 (읽기 편한 조건) */
    static boolean comfortable(int screenDp, boolean shortsChip) {
        return screenDp > 0 && urlRoomDp(screenDp, shortsChip) >= URL_MIN_DP;
    }

    // ------------------------------------------------------------------ 하단 7칸 모양 (2.0.24)

    /**
     * 하단 칸을 어떻게 그릴지 — 사용자 요청(스크린샷 2026-11-24): "하단바 글자도 옆으로 이동해서
     * 두께 상부툴바랑 동일하게". 아이콘 위·글자 아래(2줄, 56dp)를 **한 줄**로 바꿔 상단 주소 알약(44dp)과
     * 두께를 맞춘다. 넓은 화면은 [아이콘 글자], 좁은 전면 화면(344dp)은 칸이 좁아 글자를 접는다.
     * 2.0.30 — 8칸: 뒤로·앞으로·홈·마이크는 글자를 아예 만들지 않고(아이콘만) 폭을 남긴다.
     */
    static final int NAV_COUNT = 8;
    /** 하단 칸 한 줄의 두께 (dp) — 상단 주소 알약·아이콘 칸과 같은 44dp */
    static final int NAV_ROW_DP = 44;
    /** 글자와 나란히일 때 아이콘 (dp) — 줄이 얇아졌으니 조금 줄인다 */
    static final int NAV_ICON_WIDE_DP = 20;
    /** 글자를 접었을 때 아이콘 (dp) — 아이콘만 남으므로 조금 키워 누르기 쉽게 */
    static final int NAV_ICON_NARROW_DP = 24;
    /** 아이콘과 글자 사이 (dp) */
    static final int NAV_GAP_DP = 5;
    /** [아이콘 글자]가 잘리지 않고 들어가는 화면 폭 (dp) — 이보다 좁으면 글자를 접는다 (폴드 전면 344dp ↔ 펼친 840dp) */
    static final int NAV_WIDE_DP = 520;
    /** 라벨 글자 하나가 차지하는 폭을 넉넉히 본 값 (dp — 한글 10sp는 약 10dp) */
    static final int NAV_LABEL_CHAR_DP = 10;
    /** 라벨 앞뒤 여백 (dp) — 띄어쓰기·자간까지 넉넉히 */
    static final int NAV_LABEL_PAD_DP = 4;
    /** 한 칸에 좌우로 넣는 여백 합 (dp) */
    static final int NAV_PAD_DP = 2;

    /** 이 화면 폭에서 하단 칸에 글자까지 함께 보이는가 */
    static boolean navWithLabel(int screenDp) {
        return screenDp >= NAV_WIDE_DP;
    }

    /** 하단 칸 아이콘 크기 (dp) — 글자와 나란히면 20, 접으면 24 */
    static int navIconDp(boolean withLabel) {
        return withLabel ? NAV_ICON_WIDE_DP : NAV_ICON_NARROW_DP;
    }

    /** 하단 8칸이 균등하게 나눠 가질 한 칸 폭 (dp) */
    static int navCellDp(int screenDp) {
        return Math.max(0, screenDp) / NAV_COUNT;
    }

    /**
     * 라벨 하나가 차지하는 폭 (dp) — 글자 수로 어림한다.
     * 두 줄 라벨(`"이중\n자막"`)은 **가장 긴 줄**로 잰다 (한 줄에 '이중'만 = 24dp — 2.0.30).
     */
    static int labelDp(String label) {
        if (label == null) return 0;
        int longest = 0;
        for (String line : label.split("\n")) longest = Math.max(longest, line.length());
        return longest * NAV_LABEL_CHAR_DP + NAV_LABEL_PAD_DP;
    }

    /**
     * 그 폭에서 [아이콘 + 이 라벨]이 잘리지 않고 들어가는가 — 들어가는 칸만 글자를 보인다.
     * 2.0.30: 8칸이 되면서 칸마다 라벨 폭이 다르다('이중 자막' 4글자가 가장 넓다) — 한 칸만 접힐 수 있다.
     */
    static boolean navLabelFits(int screenDp, String label) {
        int need = NAV_ICON_WIDE_DP + NAV_GAP_DP + labelDp(label) + NAV_PAD_DP;
        return navCellDp(screenDp) >= need;
    }
}
