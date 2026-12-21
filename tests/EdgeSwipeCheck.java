package com.hsh.mybrowser;

/**
 * 가장자리 스와이프 판단(EdgeSwipe.Pure) 확인 — 안드로이드 없이 돎.
 * 실행: bash tools/check_compile.sh
 */
public class EdgeSwipeCheck {
    static int pass, fail;

    static void eq(String name, Object want, Object got) {
        boolean ok = want == null ? got == null : want.equals(got);
        if (ok) pass++;
        else fail++;
        System.out.println((ok ? "  PASS " : "  FAIL ") + name + (ok ? "" : "  → 기대 " + want + ", 실제 " + got));
    }

    public static void main(String[] args) {
        System.out.println("가장자리 스와이프 뒤로/앞으로 (1.0.98 · EdgeSwipe — 감지 폭 72dp)");

        // 감지 폭 72dp (1.0.98 — 시스템 제스처 영역 약 24dp를 넘어 그 안쪽까지)
        eq("감지 폭은 72dp", 72, EdgeSwipe.Pure.EDGE_DP);
        int edge = EdgeSwipe.Pure.EDGE_DP;
        eq("왼쪽 끝(0) = 뒤로", EdgeSwipe.Pure.BACK, EdgeSwipe.Pure.edgeAt(0, 400, edge));
        eq("왼쪽 경계(x = 72)도 뒤로", EdgeSwipe.Pure.BACK, EdgeSwipe.Pure.edgeAt(72, 400, edge));
        eq("왼쪽 경계 바로 밖(73) = 가운데", EdgeSwipe.Pure.NONE, EdgeSwipe.Pure.edgeAt(73, 400, edge));
        // 1.0.96에는 가운데였던 24~72dp — 시스템 제스처가 가져가던 자리 안쪽도 이제 잡힌다
        eq("왼쪽 24dp(옛 경계)도 이제 뒤로", EdgeSwipe.Pure.BACK, EdgeSwipe.Pure.edgeAt(24, 400, edge));
        eq("왼쪽 48dp(시스템 영역 바로 안쪽)도 뒤로", EdgeSwipe.Pure.BACK, EdgeSwipe.Pure.edgeAt(48, 400, edge));
        eq("오른쪽 경계(x = 328) = 앞으로", EdgeSwipe.Pure.FORWARD, EdgeSwipe.Pure.edgeAt(328, 400, edge));
        eq("오른쪽 경계 바로 안(327) = 가운데", EdgeSwipe.Pure.NONE, EdgeSwipe.Pure.edgeAt(327, 400, edge));
        eq("오른쪽 376dp(옛 24dp 경계)도 이제 앞으로", EdgeSwipe.Pure.FORWARD, EdgeSwipe.Pure.edgeAt(376, 400, edge));
        eq("화면 가운데(200) = 가운데", EdgeSwipe.Pure.NONE, EdgeSwipe.Pure.edgeAt(200, 400, edge));
        eq("폭을 아직 모르면(null과 같은 0) 시작 안 함", EdgeSwipe.Pure.NONE, EdgeSwipe.Pure.edgeAt(2, 0, edge));
        eq("가장자리 폭이 0이면 시작 안 함", EdgeSwipe.Pure.NONE, EdgeSwipe.Pure.edgeAt(0, 400, 0));

        // 스와이프 판정: 가로가 세로의 1.5배보다 커야
        int slop = 12;
        eq("왼쪽에서 오른쪽으로 50·세로 10 = 뒤로", true, EdgeSwipe.Pure.isSwipe(EdgeSwipe.Pure.BACK, 50, 10, slop));
        eq("가로 50·세로 40(1.5배 이하) = 아님", false, EdgeSwipe.Pure.isSwipe(EdgeSwipe.Pure.BACK, 50, 40, slop));
        eq("12dp보다 적게(10) 움직임 = 아님", false, EdgeSwipe.Pure.isSwipe(EdgeSwipe.Pure.BACK, 10, 1, slop));
        eq("왼쪽인데 왼쪽으로 밀면 = 아님", false, EdgeSwipe.Pure.isSwipe(EdgeSwipe.Pure.BACK, -50, 5, slop));
        eq("오른쪽에서 왼쪽으로 50 = 앞으로", true, EdgeSwipe.Pure.isSwipe(EdgeSwipe.Pure.FORWARD, -50, 5, slop));
        eq("오른쪽인데 오른쪽으로 밀면 = 아님", false, EdgeSwipe.Pure.isSwipe(EdgeSwipe.Pure.FORWARD, 50, 5, slop));
        eq("방향을 모르면 = 아님", false, EdgeSwipe.Pure.isSwipe(EdgeSwipe.Pure.NONE, 50, 1, slop));
        eq("가로 60·세로 40(60 > 60 거짓) = 아님", false, EdgeSwipe.Pure.isSwipe(EdgeSwipe.Pure.BACK, 60, 40, slop));

        // 후보 버리기 (세로 스크롤·사진 넘기기)
        eq("세로로 크게 움직이면 버림", true, EdgeSwipe.Pure.abandons(EdgeSwipe.Pure.BACK, 0, 50, slop));
        eq("가로로 가고 있으면 안 버림", false, EdgeSwipe.Pure.abandons(EdgeSwipe.Pure.BACK, 50, 5, slop));
        eq("반대 방향으로 가면 버림", true, EdgeSwipe.Pure.abandons(EdgeSwipe.Pure.BACK, -30, 0, slop));
        eq("오른쪽 가장자리에서 오른쪽으로 가면 버림", true, EdgeSwipe.Pure.abandons(EdgeSwipe.Pure.FORWARD, 30, 0, slop));

        // 놓을 때: 임계 72dp
        int trigger = 72;
        eq("72dp를 넘겨 놓으면 뒤로", true, EdgeSwipe.Pure.commits(EdgeSwipe.Pure.BACK, 72, trigger));
        eq("71dp면 취소", false, EdgeSwipe.Pure.commits(EdgeSwipe.Pure.BACK, 71, trigger));
        eq("오른쪽 80dp = 앞으로", true, EdgeSwipe.Pure.commits(EdgeSwipe.Pure.FORWARD, -80, trigger));
        eq("오른쪽인데 오른쪽으로 80 = 취소", false, EdgeSwipe.Pure.commits(EdgeSwipe.Pure.FORWARD, 80, trigger));
        eq("방향 없음 = 취소", false, EdgeSwipe.Pure.commits(EdgeSwipe.Pure.NONE, 100, trigger));

        // 뱃지·진행도
        eq("왼쪽 뱃지 = ←", "←", EdgeSwipe.Pure.badge(EdgeSwipe.Pure.BACK));
        eq("오른쪽 뱃지 = →", "→", EdgeSwipe.Pure.badge(EdgeSwipe.Pure.FORWARD));
        eq("가운데는 뱃지 없음", "", EdgeSwipe.Pure.badge(EdgeSwipe.Pure.NONE));
        eq("절반 = 0.5", 0.5f, EdgeSwipe.Pure.progress(36, trigger));
        eq("넘으면 1.0까지만", 1.0f, EdgeSwipe.Pure.progress(200, trigger));

        System.out.println(pass + "/" + (pass + fail) + " 통과");
        if (fail > 0) System.exit(1);
    }
}
