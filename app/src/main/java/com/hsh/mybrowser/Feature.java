package com.hsh.mybrowser;

/**
 * 기능 도우미가 받는 알림 (MainActivity가 `features` 목록을 **등록 순서대로** 돌며 보냄).
 * 필요한 것만 구현하면 됨 (기본은 아무 일도 안 함). 새 기능 = 이 인터페이스를 구현한 파일 하나 + MainActivity.features에 한 줄.
 *
 * ※ 목록 순서가 곧 알림 순서 — 특히 pageScript(스크립트 이어 붙이는 순서)와 onBack(뒤로 가기 우선순위)은
 *   순서가 동작에 영향을 줌. MainActivity.features 주석 참고.
 */
interface Feature {
    /** 새 페이지를 읽기 시작함 (onPageStarted). 주소 알림은 onUrlChanged가 먼저 옴 */
    default void onPageStarted(String url) {
    }

    /** 주소가 바뀜: 새 페이지(onPageStarted)와 페이지 안 이동(doUpdateVisitedHistory — 유튜브·인스타그램 SPA) 둘 다 */
    default void onUrlChanged(String url) {
    }

    /** 새 페이지를 다 읽음 (onPageFinished) — pageScript를 넣은 바로 뒤 */
    default void onPageFinished(String url) {
    }

    /**
     * 새 페이지마다 넣을 스크립트 (onPageFinished에서 목록 순서대로 이어 붙여 한 번에 넣음). 없으면 "".
     * 앞 스크립트가 오류를 내면 뒤 것이 안 돌 수 있으니 순서를 바꾸지 말 것.
     */
    default String pageScript(String url) {
        return "";
    }

    /** 앱이 다시 보임 (onResume, web.onResume 뒤) */
    default void onResume() {
    }

    /** 앱이 가려짐 (onPause, 맨 처음) */
    default void onPause() {
    }

    /** 앱 끝 (onDestroy, web.destroy 전) */
    default void onDestroy() {
    }

    /** 테마(화이트·다크)가 바뀜 (applyTheme — 앱 시작 때도) */
    default void onThemeChanged() {
    }

    /** 폴드 펴기·접기, 화면 회전 (onConfigurationChanged) */
    default void onScreenChanged() {
    }

    /** 페이지 영상이 재생/멈춤 (page_hook.js → MainActivity.onMediaState, mediaPlaying을 바꾼 뒤) */
    default void onMediaState(boolean playing) {
    }

    /** ⛶ 전체 페이지·진짜 전체화면·영상 확대 상태가 바뀜 (VideoControls·onShowCustomView → MainActivity.onVideoUiChanged) */
    default void onVideoUiChanged() {
    }

    /** 뒤로 가기: true면 이 기능이 처리함 (뒤 기능·웹 뒤로 가기로 안 넘어감) */
    default boolean onBack() {
        return false;
    }

    /**
     * 뒤로 가기 단계 ({@link BackOrder}) — {@link #onBack()}을 언제 물을지. 기본은 {@link BackOrder#PANEL}
     * (열린 창·목록). 화면 모드(전체화면·⛶)만 {@link BackOrder#SCREEN}으로 낮춘다 — 창이 열려 있으면
     * 창부터 닫히고, 다 닫혔을 때 모드가 빠져나가게 (1.0.130).
     */
    default int backStage() {
        return BackOrder.PANEL;
    }
}
