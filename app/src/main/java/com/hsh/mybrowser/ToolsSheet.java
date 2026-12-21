package com.hsh.mybrowser;

/**
 * 도구 묶음 — 읽어주기 · 번역 · AI 질문 · 자동 스크롤 (기능은 그대로, 자리는 옮김).
 *
 * <p>1.0.88: 하단 '도구' 칸(팝오버)을 없애고 더보기 팝업 안으로 옮겼다.
 * 1.0.101: 그 네 줄과 함께 데스크톱 사이트·글자 크기·도구별 설정까지 **더보기 › 도구 한 목록**으로 모았다
 * (첫 화면은 `주소창 숨김 · 도구 · 영상 · 페이지 설정 · 광고 차단 · 백그라운드 재생 · 앱 설정`으로 압축).
 * 목록 줄을 만드는 일은 `MenuDialogs.toolsBody`가 맡고, 이 파일은 도구의 상태(`isOn`)·실행(`run`)·
 * 설정 창(`settings`)·요약(`summary`)만 안다.
 */
final class ToolsSheet implements Feature {

    static final int READ = 0, TRANSLATE = 1, ASK = 2, SCROLL = 3;
    static final String[] NAMES = {"읽어주기", "번역", "AI 질문", "자동 스크롤"};
    static final int[] ICONS = {R.drawable.ic_speaker, R.drawable.ic_translate, R.drawable.ic_ai, R.drawable.ic_auto_scroll};

    final MainActivity a;

    ToolsSheet(MainActivity a) {
        this.a = a;
    }

    /** 그 도구가 켜져 있는지 */
    boolean isOn(int tool) {
        switch (tool) {
            case TRANSLATE:
                return a.translator.on;
            case ASK:
                return a.aiAsk.on;
            case SCROLL:
                return a.autoScroll.on;
            default:
                return a.reader.ttsActive();
        }
    }

    /** 도구 실행 (읽어주기는 예전처럼 메뉴를 연다 — 그만 읽기·다시 읽기·설정) */
    void run(int tool) {
        switch (tool) {
            case TRANSLATE:
                a.translator.toggle();
                break;
            case ASK:
                a.aiAsk.setOn(!a.aiAsk.on);
                break;
            case SCROLL:
                a.autoScroll.toggle();
                break;
            default:
                a.reader.showReadMenu();
                break;
        }
    }

    /** 도구별 설정 창 (더보기 › 도구 › 도구 설정에서 부름) */
    void settings(int tool) {
        switch (tool) {
            case TRANSLATE:
                a.translator.showLangDialog();
                break;
            case ASK:
                a.aiAsk.showTailDialog();
                break;
            case SCROLL:
                a.autoScroll.showSpeedDialog();
                break;
            default:
                a.reader.showTtsSettings();
                break;
        }
    }

    /** 도구 줄의 요약 — 켜진 도구 이름 (없으면 "속도 · 언어 · 목소리") */
    String summary() {
        StringBuilder sb = new StringBuilder();
        for (int i = READ; i <= SCROLL; i++) {
            if (!isOn(i)) continue;
            if (sb.length() > 0) sb.append(" · ");
            sb.append(NAMES[i]);
        }
        return sb.length() == 0 ? "읽어주기 · 번역 · AI · 글자 크기" : sb.toString() + " 켬";
    }
}
