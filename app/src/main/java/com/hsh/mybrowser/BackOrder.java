package com.hsh.mybrowser;

/**
 * 뒤로 가기 **단계** (1.0.130 — 코드 감사 정리).
 *
 * <p>예전 `MainActivity.handleBack()`은 `features` 목록을 한 번 훑어 `onBack()`을 물었다. 그 목록은
 * **페이지 스크립트를 넣는 순서**이기도 해서 `video`(전체화면·⛶)가 번역 창·폴더·더보기·말 확인창보다
 * 앞에 있었다. 그래서 ⛶ 전체 페이지에서 더보기 카드나 AI·번역 창·말 확인창이 열려 있는데 뒤로 가기를 누르면
 * **열린 창은 그대로 두고 화면 모드부터 빠져나왔다**(창이 남은 채 모드만 꺼져 두 상태가 꼬였다).
 *
 * <p>이제 뒤로 가기는 **단계 순서**대로 묻는다 — 목록 순서(pageScript)는 그대로 두고, 기능마다
 * `Feature.backStage()`로 자기 단계를 말한다.
 * <ol>
 *   <li>{@link #PANEL} — 열린 창·목록: 번역 창, 바로가기/폴더 창, 더보기 카드, 말 확인창,
 *       제어창의 비율·배속·화질 목록. **기본값**(아직 `onBack`이 없는 기능도 이 단계라 순서에 영향 없음).</li>
 *   <li>{@link #SCREEN} — 화면 모드: 진짜 전체화면(유튜브 ⛶ 전체화면) → ⛶ 전체 페이지.
 *       {@link VideoControls}만 이 단계다(그 안에서 열린 목록을 먼저 닫는다).</li>
 * </ol>
 * 그 뒤(`MainActivity.handleBack`)는 지금 그대로 — 주소창(키보드) 접기 → 웹뷰 뒤로 가기 → 두 번 누르면 종료.
 *
 * <p>안드로이드 클래스를 쓰지 않는 순수 규칙이라 `tests/BackOrderCheck.java`가 안드로이드 없이 확인한다.
 * 기능 도우미가 아니다 — `features` 목록에 넣지 않는다.
 */
final class BackOrder {

    private BackOrder() {
    }

    /** 1단계 — 열린 창·목록 (먼저 닫는다) */
    static final int PANEL = 0;

    /** 2단계 — 화면 모드 (진짜 전체화면 → ⛶ 전체 페이지) */
    static final int SCREEN = 1;

    /** 뒤로 가기가 묻는 단계 순서 (이 배열 순서가 곧 우선순위) */
    static final int[] STAGES = {PANEL, SCREEN};

    /** 단계가 목록에 있는 값인지 (망가진 값을 기본 단계로 되돌릴 때) */
    static int normalize(int stage) {
        for (int s : STAGES) if (s == stage) return stage;
        return PANEL;
    }

    /** 기능이 말한 단계가 이번 순서에서 몇 번째인지 (없으면 -1) */
    static int indexOf(int stage) {
        for (int i = 0; i < STAGES.length; i++) if (STAGES[i] == stage) return i;
        return -1;
    }

    /**
     * 뒤로 가기로 물어볼 기능들의 **순서** (features 목록의 자리 번호).
     * 단계(PANEL → SCREEN)끼리 먼저 나누고, 같은 단계 안에서는 `features` 목록 순서를 그대로 지킨다
     * (번역 창 → 폴더 → 더보기처럼 창끼리의 순서는 예전 그대로). 망가진 단계 값은 PANEL로 본다.
     */
    static int[] order(java.util.List<Feature> features) {
        int n = features == null ? 0 : features.size();
        int[] out = new int[n];
        int k = 0;
        for (int stage : STAGES) {
            for (int i = 0; i < n; i++) {
                if (normalize(features.get(i).backStage()) == stage) out[k++] = i;
            }
        }
        return out;
    }
}
