package com.hsh.mybrowser;

/**
 * 상·하단 막대의 스크롤/터치·모드 판단(FullscreenBar.Pure) 확인 — 안드로이드 없이 돎.
 * 실행: bash tools/check_compile.sh
 *
 * <p>2.0.25 (사용자 녹화 45726 "기본화면에서도 확대에서와 같이 덮는 것이 보기 좋겠어"):
 * 일반 화면도 `⛶`처럼 **웹 화면 크기는 고정한 채 막대가 위에서 덮고** 미끄러진다. 그래서 판단이
 * ① 모드 하나(`Pure.mode` — NONE·NORMAL·IMMERSIVE) ② 숨김 거리 둘(`topHiddenY`·`bottomHiddenY`)
 * ③ 진행도 하나(`slideY`)로 줄었다. 2.0.22가 붙인 일반 화면 숨김의 규칙(2.0.24의 데드존 26dp·한 번에 하나·가로 제외)은
 * 그대로이고, 숨기는 구조만 2.0.25에서 덮기로 바뀌었다.
 */
public class FullscreenBarCheck {
    static int pass, fail;

    static void eq(String name, Object want, Object got) {
        boolean ok = want == null ? got == null : want.equals(got);
        if (ok) pass++;
        else fail++;
        System.out.println((ok ? "  PASS " : "  FAIL ") + name + (ok ? "" : "  → 기대 " + want + ", 실제 " + got));
    }

    public static void main(String[] args) {
        System.out.println("막대 모드·숨김 거리 (2.0.25 덮기) — FullscreenBar");

        // ------------------------------------------------------------------ ① 모드 하나 (Pure.mode)
        // mode(⛶, 진짜 전체화면, 영상 확대, 홈·assets, 설정 켜짐)
        eq("일반 웹페이지 + 설정 켜짐 = 덮기(일반 화면)", FullscreenBar.Pure.MODE_NORMAL,
                FullscreenBar.Pure.mode(false, false, false, false, true, true));
        eq("⛶ 전체 페이지 = 전체 페이지 모드", FullscreenBar.Pure.MODE_IMMERSIVE,
                FullscreenBar.Pure.mode(true, false, false, false, true, true));
        eq("진짜 전체화면 영상 = 막대 고정", FullscreenBar.Pure.MODE_NONE,
                FullscreenBar.Pure.mode(true, true, false, false, true, true));
        eq("영상 확대(인스타) = 막대 고정", FullscreenBar.Pure.MODE_NONE,
                FullscreenBar.Pure.mode(true, false, true, false, true, true));
        eq("일반 화면의 영상 확대 = 막대 고정", FullscreenBar.Pure.MODE_NONE,
                FullscreenBar.Pure.mode(false, false, true, false, true, true));
        eq("홈·assets 화면 = 막대 고정", FullscreenBar.Pure.MODE_NONE,
                FullscreenBar.Pure.mode(false, false, false, true, true, true));
        eq("설정을 끄면 = 막대 고정 (자리를 차지한 예전 모습)", FullscreenBar.Pure.MODE_NONE,
                FullscreenBar.Pure.mode(false, false, false, false, false, true));
        eq("홈 + 설정 끔 = 막대 고정", FullscreenBar.Pure.MODE_NONE,
                FullscreenBar.Pure.mode(false, false, false, true, false, true));
        // 2.0.26 — ⛶ 자동 숨김 설정(Prefs.IMMERSIVE_BAR_HIDE)을 끄면 ⛶라도 자리를 차지한 고정 막대
        eq("⛶인데 전체화면 숨김 설정을 끄면 = 막대 고정", FullscreenBar.Pure.MODE_NONE,
                FullscreenBar.Pure.mode(true, false, false, false, true, false));
        eq("⛶ + 설정 끔 + 일반 화면 설정 꺼짐 = 막대 고정", FullscreenBar.Pure.MODE_NONE,
                FullscreenBar.Pure.mode(true, false, false, false, false, false));
        eq("일반 화면은 전체화면 설정과 상관없다 (일반 설정만 봄)", FullscreenBar.Pure.MODE_NORMAL,
                FullscreenBar.Pure.mode(false, false, false, false, true, false));
        eq("⛶ 자동 숨김 = ⛶이고 설정 켜짐", true, FullscreenBar.Pure.immersiveActive(true, false, false, true));
        eq("⛶여도 설정을 끄면 움직이지 않는다", false, FullscreenBar.Pure.immersiveActive(true, false, false, false));
        eq("진짜 전체화면 영상은 설정과 상관없이 ⛶ 규칙 아님", false,
                FullscreenBar.Pure.immersiveActive(true, true, false, true));
        eq("세 모드는 서로 다른 값", true,
                FullscreenBar.Pure.MODE_NONE != FullscreenBar.Pure.MODE_NORMAL
                        && FullscreenBar.Pure.MODE_NORMAL != FullscreenBar.Pure.MODE_IMMERSIVE);

        // ⛶ 규칙은 그대로 (1.0.98 ~)
        eq("⛶ 전체 페이지 = 움직임", true, FullscreenBar.Pure.active(true, false, false));
        eq("일반 화면 = ⛶ 규칙 아님", false, FullscreenBar.Pure.active(false, false, false));
        eq("진짜 전체화면 영상 = ⛶ 규칙 아님", false, FullscreenBar.Pure.active(true, true, false));
        eq("영상 확대 = ⛶ 규칙 아님", false, FullscreenBar.Pure.active(true, false, true));
        eq("일반 화면 · 웹페이지 · 설정 켜짐 = 덮기", true,
                FullscreenBar.Pure.normalActive(false, false, false, false, true));
        eq("⛶는 덮기 모드가 아님 (그쪽 규칙을 쓴다)", false,
                FullscreenBar.Pure.normalActive(true, false, false, false, true));
        eq("홈이면 덮지 않음", false, FullscreenBar.Pure.normalActive(false, false, false, true, true));
        eq("설정을 끄면 덮지 않음", false, FullscreenBar.Pure.normalActive(false, false, false, false, false));

        // ------------------------------------------------------------------ ② 숨김 거리 — 상태바를 지킨다
        // 상단: 화면 맨 위(0)에서 시작하고 위쪽 여백이 상태바(sysTop)라 −(막대높이 − 상태바)만큼만 올라간다
        eq("일반 화면 상단은 상태바 높이만큼 덜 올라간다 (−(104−32))", -72, FullscreenBar.Pure.topHiddenY(104, 32));
        eq("⛶(상태바 숨김, sysTop 0)는 예전처럼 −막대높이", -104, FullscreenBar.Pure.topHiddenY(104, 0));
        eq("상태바가 막대보다 커도(방어) 최소 1px은 올라간다", -1, FullscreenBar.Pure.topHiddenY(20, 40));
        eq("높이를 못 쟀어도 1px은 올라간다 (음수 아님)", -1, FullscreenBar.Pure.topHiddenY(0, 0));
        eq("하단은 막대 높이(내비게이션 여백 포함)만큼 내려간다", 104, FullscreenBar.Pure.bottomHiddenY(104));
        eq("하단 높이 0이어도 1px은 내려간다", 1, FullscreenBar.Pure.bottomHiddenY(0));
        // 진행도
        eq("보임(0) = 제자리", 0, FullscreenBar.Pure.slideY(0, -72));
        eq("숨김(1000) = 숨김 거리 그대로", -72, FullscreenBar.Pure.slideY(1000, -72));
        eq("중간(500) = 절반", -36, FullscreenBar.Pure.slideY(500, -72));
        eq("범위 밖 진행도는 자름", 104, FullscreenBar.Pure.slideY(9000, 104));
        eq("음수 진행도는 0으로", 0, FullscreenBar.Pure.slideY(-50, 104));
        eq("하단도 같은 함수로 (보임 0 · 숨김 그대로)", 52, FullscreenBar.Pure.slideY(500, 104));

        // 2.0.26 — 하단 툴바가 지금 보이는 높이 (그 위에 붙는 확장 카드가 비켜 앉는다)
        eq("하단 바가 다 보이면 그 높이 그대로", 104, FullscreenBar.Pure.bottomVisiblePx(104, 0));
        eq("절반 내려갔으면 절반만 보인다", 52, FullscreenBar.Pure.bottomVisiblePx(104, 500));
        eq("다 내려갔으면 0 (확장 카드는 화면 맨 아래로)", 0, FullscreenBar.Pure.bottomVisiblePx(104, 1000));
        eq("진행도 범위 밖은 자름", 0, FullscreenBar.Pure.bottomVisiblePx(104, 9000));
        eq("높이를 못 쟀으면 0", 0, FullscreenBar.Pure.bottomVisiblePx(0, 0));

        // 2.0.25 (사용자 녹화 45726): 숨은 내비게이션 바 높이까지 여백으로 잡지 않는다 — 지금 보이는 높이만
        eq("내비게이션 바가 보이면 그 높이만큼", 96, FullscreenBar.Pure.navReserve(96));
        eq("숨었으면 0 (하단 바가 바닥에 가깝게 — 검은 여백 없음)", 0, FullscreenBar.Pure.navReserve(0));
        eq("음수는 0으로 (방어)", 0, FullscreenBar.Pure.navReserve(-3));
        eq("여백이 있으면 숨김 거리도 그만큼 커짐", true,
                FullscreenBar.Pure.bottomHiddenY(200 + FullscreenBar.Pure.navReserve(96))
                        > FullscreenBar.Pure.bottomHiddenY(200));

        // ------------------------------------------------------------------ ③ 일반 화면 규칙 (2.0.24 그대로)
        int dead = 26;
        eq("데드존은 24~28dp (26dp)", true,
                FullscreenBar.Pure.DEADZONE_DP >= 24 && FullscreenBar.Pure.DEADZONE_DP <= 28);
        eq("아래로 26(경계) = 보임 방향", 1, FullscreenBar.Pure.dragDir(26f, dead));
        eq("아래로 25 = 아직 아무것도", 0, FullscreenBar.Pure.dragDir(25f, dead));
        eq("위로 26(경계) = 숨김 방향", -1, FullscreenBar.Pure.dragDir(-26f, dead));
        eq("위로 25 = 아직 아무것도 (약한 스크롤)", 0, FullscreenBar.Pure.dragDir(-25f, dead));
        eq("가만히(0) = 아무것도 (탭)", 0, FullscreenBar.Pure.dragDir(0f, dead));
        eq("아래로인데 이미 보임 = 그대로", false, FullscreenBar.Pure.shouldToggle(1, true));
        eq("아래로인데 숨김 = 보인다", true, FullscreenBar.Pure.shouldToggle(1, false));
        eq("위로인데 이미 숨김 = 그대로", false, FullscreenBar.Pure.shouldToggle(-1, false));
        eq("위로인데 보임 = 숨는다", true, FullscreenBar.Pure.shouldToggle(-1, true));
        eq("방향 없음 = 아무것도 안 함", false, FullscreenBar.Pure.shouldToggle(0, true));
        eq("가로 40 · 세로 5 = 가로 스와이프", true, FullscreenBar.Pure.horizontal(40f, 5f, 12));
        eq("가로 40 · 세로 90 = 세로 스크롤", false, FullscreenBar.Pure.horizontal(40f, 90f, 12));
        eq("살짝 비스듬한 시작(가로 3 · 세로 1) = 아직 가로 아님", false, FullscreenBar.Pure.horizontal(3f, 1f, 12));
        eq("가로 확정 최소 이동 = 12dp", 12, FullscreenBar.Pure.HORIZONTAL_DP);
        eq("스크롤: 페이지를 아래로 30 = 손가락 위(−30) = 숨김 방향", -1, FullscreenBar.Pure.dragDir(-30f, dead));
        eq("페이지를 위로 30 = 손가락 아래(+30) = 보임 방향", 1, FullscreenBar.Pure.dragDir(30f, dead));
        eq("페이지 맨 위(scrollY 0) = 보임", true, FullscreenBar.Pure.atPageTop(0));
        eq("위로 넘겨 scrollY가 음수로 와도 보임", true, FullscreenBar.Pure.atPageTop(-8));
        eq("스크롤한 페이지 = 그대로", false, FullscreenBar.Pure.atPageTop(1));

        // 3초 자동 숨김은 ⛶에서만 — 일반 화면에서 떠 있는 막대는 스스로 사라지지 않는다
        eq("3초 자동 숨김 = ⛶ 전체 페이지에서만", true, FullscreenBar.Pure.autoHideApplies(true));
        eq("일반 화면에서는 3초 타이머 없음", false, FullscreenBar.Pure.autoHideApplies(false));
        eq("자동 숨김 = 2초 (2.0.26에서 3초 → 2초)", 2000, FullscreenBar.Pure.AUTO_HIDE_MS);
        eq("조작 중에는 0.5초마다 다시 봄", 500, FullscreenBar.Pure.BUSY_POLL_MS);
        eq("보임 · 조작 없음 = 내린다", true, FullscreenBar.Pure.autoHideDue(true, false, false, false));
        eq("안 보임 = 아무것도 안 함", false, FullscreenBar.Pure.autoHideDue(false, false, false, false));
        eq("보임 · 주소창 입력 중 = 미룸", false, FullscreenBar.Pure.autoHideDue(true, true, false, false));
        eq("보임 · 더보기 메뉴 열림 = 미룸", false, FullscreenBar.Pure.autoHideDue(true, false, true, false));
        eq("보임 · AI/번역 창 열림 = 미룸", false, FullscreenBar.Pure.autoHideDue(true, false, false, true));
        eq("미룰 조건 = 셋 중 하나라도 (주소창)", true, FullscreenBar.Pure.holdOpen(true, false, false));
        eq("미룰 조건 = 셋 중 하나라도 (더보기)", true, FullscreenBar.Pure.holdOpen(false, true, false));
        eq("미룰 조건 = 셋 중 하나라도 (AI·번역)", true, FullscreenBar.Pure.holdOpen(false, false, true));
        eq("다 닫혀 있으면 안 미룸", false, FullscreenBar.Pure.holdOpen(false, false, false));
        eq("조작 없음 = 숨겨도 됨", true, FullscreenBar.Pure.canHide(false, false, false));
        eq("주소창 입력 중 = 숨기지 않음", false, FullscreenBar.Pure.canHide(true, false, false));
        eq("더보기 열림 = 숨기지 않음", false, FullscreenBar.Pure.canHide(false, true, false));
        eq("AI/번역 창 = 숨기지 않음", false, FullscreenBar.Pure.canHide(false, false, true));

        // ⛶ 손가락 규칙 (1.0.100 · 1.0.122)
        eq("손가락으로 아래로 24(경계) = 나타남", true, FullscreenBar.Pure.showOnGesture(true, 24f, 24));
        eq("손가락으로 아래로 23 = 그대로", false, FullscreenBar.Pure.showOnGesture(true, 23f, 24));
        eq("손가락 없이 아래로 300 = 안 나타남 (탭·포커스 이동·레이아웃 점프)", false,
                FullscreenBar.Pure.showOnGesture(false, 300f, 24));
        eq("반대로 위로 끈 것(−40, 페이지를 아래로 내림) = 안 나타남", false,
                FullscreenBar.Pure.showOnGesture(true, -40f, 24));
        eq("아래로 40 = 내림", true, FullscreenBar.Pure.hideOnScroll(40, 12));
        eq("아래로 12(경계) = 내림", true, FullscreenBar.Pure.hideOnScroll(12, 12));
        eq("아래로 11 = 그대로", false, FullscreenBar.Pure.hideOnScroll(11, 12));
        eq("위로 40 = 내리지 않음", false, FullscreenBar.Pure.hideOnScroll(-40, 12));
        float a1 = FullscreenBar.Pure.anchorY(800f, 500f);
        eq("위로 끌면 기준점이 더 작은 y(500)로 갱신됨", 500f, a1);
        eq("갱신된 기준점에서 아래로 24dp 끌면 막대가 뜸", true,
                FullscreenBar.Pure.showOnGesture(true, 524f - a1, 24));
        eq("아래로 끌 때는 기존 기준점을 유지함", 500f, FullscreenBar.Pure.anchorY(500f, 620f));
        eq("두 손가락(2) = 막대 제스처 아님", true, FullscreenBar.Pure.twoFingers(2));
        eq("한 손가락(1) = 막대 제스처", false, FullscreenBar.Pure.twoFingers(1));

        // ------------------------------------------------------------------ ④ 시간 상수 — 한 번에 하나, 짧게
        eq("일반 화면 전환은 190ms (180~200ms 요청)", true,
                FullscreenBar.NORMAL_MS >= 180 && FullscreenBar.NORMAL_MS <= 200);
        eq("⛶ 막대 애니메이션(180ms)은 그대로", 180, FullscreenBar.ANIM_MS);
        eq("한 걸음(16ms)은 전환 시간보다 짧다", true, FullscreenBar.STEP_MS < FullscreenBar.NORMAL_MS);
        eq("전환 시간 상수가 둘뿐 (180 ⛶ · 190 일반)", true,
                FullscreenBar.ANIM_MS == 180 && FullscreenBar.NORMAL_MS == 190);

        System.out.println(pass + "/" + (pass + fail) + " 통과");
        if (fail > 0) System.exit(1);
    }
}
