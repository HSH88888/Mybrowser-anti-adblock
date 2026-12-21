package com.hsh.mybrowser;

/**
 * 상단 줄 폭 확인(TopBarFit) — 폴드 전면 커버(약 344dp)에서도 오른쪽 `→`·`🌙`가 잘리지 않는지.
 * 2.0.25: 방패(광고 차단)를 상단 바에서 빼고 `⇊`·`⛶`를 알약 안 `↻ · →` 사이로 옮긴 배치
 * (`[탭 · 주소 … · ☆ · ↻ · ⇊ · ⛶ · →] · 🌙`) — 그 34dp가 주소창 몫이 된다.
 * 안드로이드 없이 돎. 실행: bash tools/check_compile.sh
 */
public class TopBarFitCheck {
    static int pass, fail;

    static void eq(String name, Object want, Object got) {
        boolean ok = want == null ? got == null : want.equals(got);
        if (ok) pass++;
        else fail++;
        System.out.println((ok ? "  PASS " : "  FAIL ") + name + (ok ? "" : "  → 기대 " + want + ", 실제 " + got));
    }

    public static void main(String[] args) {
        System.out.println("상단 줄 폭 (2.0.25 · TopBarFit — 방패 제거·⇊·⛶ 알약 안으로, 좁은 폭에서도 들어가는지)");

        // 고정 폭: 여백 6+4, 알약 안 오른쪽 여백 2, [N] 탭 34, 알약 안 ☆·⟳·⇊·⛶·→ 34×5, 밖 🌙 34
        //   = 6 + 4 + 2 + 34 + 34×5 + 34 = 250dp (2.0.24까지는 방패 34dp가 더 있었다 = 284dp)
        int fixed = 6 + 4 + 2 + 34 + 34 + 34 + 34 + 34 + 34 + 34;
        eq("보통 모양 고정 폭 (방패 없이 250dp)", 250, fixed);
        eq("TopBarFit.fixedDp == 250dp", 250, TopBarFit.fixedDp(false));
        eq("쇼츠 칩이 있으면 +48+6", fixed + 48 + 6, TopBarFit.fixedDp(true));
        eq("방패 칸은 사라졌다 (SHIELD_DP 상수도 없음)", true, TopBarFit.fixedDp(true) - TopBarFit.fixedDp(false) == 54);

        // 폴드8 전면 커버(약 344dp) — 가장 좁은 화면
        int narrow = TopBarFit.NARROW_SCREEN_DP;
        eq("344dp: 아이콘이 모두 들어감 (→·🌙 안 잘림)", true, TopBarFit.fits(narrow, false));
        eq("344dp·쇼츠 칩까지 있어도 아이콘은 다 들어감", true, TopBarFit.fits(narrow, true));
        eq("344dp: 주소창이 받는 폭 (2.0.24보다 34dp 넓다)", 344 - 250, TopBarFit.urlRoomDp(narrow, false));
        eq("344dp: 주소창이 40dp 넘게 남아 편함", true, TopBarFit.comfortable(narrow, false));
        eq("쇼츠 칩까지 있으면 주소창은 40dp (경계)", 40, TopBarFit.urlRoomDp(narrow, true));
        eq("경계값 40dp도 편한 쪽으로 본다", true, TopBarFit.comfortable(narrow, true));
        eq("주소창 최소 폭 기준은 40dp", 40, TopBarFit.URL_MIN_DP);
        // [N] 탭 아이콘·알약 안 아이콘 모두 34dp 이상의 손가락 자리를 지킨다
        eq("탭·알약 안·🌙 버튼이 모두 34dp 이상", true,
                TopBarFit.TABS_DP >= 34 && TopBarFit.WEB_DARK_DP >= 34
                        && TopBarFit.AUTO_DP >= 34 && TopBarFit.FS_DP >= 34);

        // 펼친 화면(넓을수록 주소창이 넓다)
        eq("360dp에서 주소창이 더 넓다", true,
                TopBarFit.urlRoomDp(360, false) > TopBarFit.urlRoomDp(narrow, false));
        eq("넓은 화면(600dp)에서 넉넉함", true, TopBarFit.comfortable(600, true));
        eq("600dp 주소창 폭", 600 - 250, TopBarFit.urlRoomDp(600, false));

        // 폭을 모를 때(0)·말도 안 되게 좁을 때는 '들어간다'고 하지 않는다
        eq("폭 0 = 확인 못 함", false, TopBarFit.fits(0, false));
        eq("폭 0이면 주소창 0", 0, TopBarFit.urlRoomDp(0, false));
        eq("말도 안 되게 좁으면(200dp) 안 들어감", false, TopBarFit.fits(200, false));

        // 상단 아이콘 칸은 모두 34dp로 통일 (방패는 2.0.25에서 없앴다)
        eq("탭·☆·⟳·⇊·⛶·→ 칸 = 34dp", true,
                TopBarFit.TABS_DP == 34 && TopBarFit.STAR_DP == 34
                        && TopBarFit.RELOAD_DP == 34 && TopBarFit.AUTO_DP == 34
                        && TopBarFit.FS_DP == 34 && TopBarFit.GO_DP == 34);
        eq("🌙 = 34dp", true, TopBarFit.WEB_DARK_DP == 34);

        // ------------------------------------------------------------------ 2.0.30 하단 8칸 — 한 줄, 좁으면 칸마다 글자 접기
        int foldCover = 344;    // 폴드8 전면 커버
        int foldOpen = 840;     // 폴드8 펼친 화면(세로)
        System.out.println("하단 8칸 모양 (2.0.30) — TopBarFit");

        eq("한 줄 두께 = 상단 주소 알약과 같은 44dp", 44, TopBarFit.NAV_ROW_DP);
        eq("하단은 8칸 (뒤로·앞으로·이중 자막·홈·마이크·AI·번역·더보기)", 8, TopBarFit.NAV_COUNT);
        eq("넓은 화면(520dp 경계)은 글자까지", true, TopBarFit.navWithLabel(520));
        eq("펼친 화면(840dp)은 글자까지", true, TopBarFit.navWithLabel(foldOpen));
        eq("전면 커버(344dp)는 글자를 접는다", false, TopBarFit.navWithLabel(foldCover));
        eq("519dp는 아직 글자를 접는다", false, TopBarFit.navWithLabel(519));
        eq("폭 0은 글자를 접는다 (방어)", false, TopBarFit.navWithLabel(0));

        eq("글자와 나란히면 아이콘 20dp", 20, TopBarFit.navIconDp(true));
        eq("글자를 접으면 아이콘 24dp (누르기 쉽게)", 24, TopBarFit.navIconDp(false));

        // 전면 커버 344dp: 8칸이면 한 칸 43dp — 아이콘(2×2 글자 블록 포함) 24dp + 좌우 여백 2dp는 들어간다
        eq("전면 커버 한 칸 = 43dp", 43, TopBarFit.navCellDp(foldCover));
        eq("전면 커버에서 아이콘만으로는 안 잘린다 (24 + 여백 2 ≤ 43)", true,
                TopBarFit.navIconDp(false) + TopBarFit.NAV_PAD_DP <= TopBarFit.navCellDp(foldCover));
        for (String lab : new String[]{"이중\n자막", "AI", "번역", "더보기"}) {
            eq("전면 커버에서는 '" + lab.replace("\n", " ") + "' 글자를 접는다 (아이콘만)", false,
                    TopBarFit.navWithLabel(foldCover) && TopBarFit.navLabelFits(foldCover, lab));
        }

        // 라벨 폭은 글자 수로 — 두 줄 라벨('이중\n자막')은 가장 긴 줄로 잰다
        eq("글자 하나 = 10dp", 10, TopBarFit.NAV_LABEL_CHAR_DP);
        eq("'더보기'(3자) = 34dp", 34, TopBarFit.labelDp("더보기"));
        eq("'이중\n자막'(두 줄, 긴 줄 2자) = 24dp", 24, TopBarFit.labelDp("이중\n자막"));
        eq("한 줄로 쓴 '이중 자막'(5자)은 54dp — 두 줄이 30dp 아낀다", 54, TopBarFit.labelDp("이중 자막"));
        eq("'AI' = 24dp", 24, TopBarFit.labelDp("AI"));
        eq("빈 라벨은 0dp", 0, TopBarFit.labelDp(null));

        // 520dp: 한 칸 65dp — 두 줄이라 [아이콘 20 + 틈 5 + 24 + 여백 2 = 51dp]가 들어간다 (2.0.30)
        eq("520dp 한 칸 = 65dp", 65, TopBarFit.navCellDp(520));
        eq("520dp에서 '더보기'는 잘리지 않는다", true,
                TopBarFit.navWithLabel(520) && TopBarFit.navLabelFits(520, "더보기"));
        eq("520dp에서 '번역'도 잘리지 않는다", true, TopBarFit.navLabelFits(520, "번역"));
        eq("520dp에서 두 줄 '이중/자막'도 잘리지 않는다 (51 ≤ 65)", true, TopBarFit.navLabelFits(520, "이중\n자막"));
        eq("같은 자리에 한 줄 '이중 자막'은 안 들어간다 (81 > 65) — 두 줄로 바꾼 이유", false,
                TopBarFit.navLabelFits(520, "이중 자막"));

        // 펼친 화면 840dp: 한 칸 105dp — 모두 넉넉하다
        eq("펼친 화면(840dp) 한 칸 = 105dp — 넉넉하다", 105, TopBarFit.navCellDp(foldOpen));
        eq("펼친 화면에서 '이중/자막' 글자까지 잘리지 않는다", true, TopBarFit.navLabelFits(foldOpen, "이중\n자막"));
        eq("펼친 화면에서 '더보기'도 잘리지 않는다", true, TopBarFit.navLabelFits(foldOpen, "더보기"));
        eq("600dp(중간 폭)에서도 '이중/자막'이 들어간다", true, TopBarFit.navLabelFits(600, "이중\n자막"));
        eq("400dp에서는 '이중/자막'도 접힌다 (아이콘만)", true,
                !TopBarFit.navLabelFits(400, "이중\n자막") && !TopBarFit.navLabelFits(400, "더보기"));

        System.out.println("인스타그램 설정 버튼 (2.0.67)");
        int ig = TopBarFit.fixedDpInstagram();
        eq("인스타 화면 아이콘 폭 = 기본 + 34dp", TopBarFit.fixedDp(false) + 34, ig);
        eq("폴드 전면(344dp)에서도 주소창이 40dp 이상 남음", true, TopBarFit.NARROW_SCREEN_DP - ig >= TopBarFit.URL_MIN_DP);
        System.out.println(pass + "/" + (pass + fail) + " 통과");
        if (fail > 0) System.exit(1);
    }
}
