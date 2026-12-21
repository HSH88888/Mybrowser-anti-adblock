package com.hsh.mybrowser;

/**
 * AI 질문 모드(AiAsk.Pure)의 보낼 글 만들기·질문 주소·'뒤에 붙일 말' 저장값 확인 — 안드로이드 없이 돎.
 * 실행: bash tools/check_compile.sh
 */
public class AiAskCheck {
    static int pass, fail;

    static void eq(String name, Object want, Object got) {
        boolean ok = want == null ? got == null : want.equals(got);
        if (ok) pass++;
        else fail++;
        System.out.println((ok ? "  PASS " : "  FAIL ") + name + (ok ? "" : "  → 기대 " + want + ", 실제 " + got));
    }

    public static void main(String[] args) {
        System.out.println("AI 질문 모드 (AiAsk.Pure)");
        eq("공백 정리 (앞뒤·줄바꿈·연속 공백)", "Hello world.", AiAsk.Pure.clean("  Hello\n  world. \t"));
        eq("붙일 말 없음 → 문장만", "오늘은 날씨가 좋다.", AiAsk.Pure.query(" 오늘은\n날씨가 좋다. ", ""));
        eq("붙일 말 저장 안 함(null) → 문장만", "Hi there.", AiAsk.Pure.query("Hi there.", null));
        eq("붙일 말 있음 → 한 칸 띄고", "Hello world. 뜻을 쉽게 설명해줘", AiAsk.Pure.query("Hello world.", "뜻을 쉽게 설명해줘"));
        eq("붙일 말도 공백 정리", "A B. 요약해줘", AiAsk.Pure.query("A B.", "  요약해줘 \n"));
        eq("문장이 비면 보낼 글 없음", "", AiAsk.Pure.query("  ", "요약해줘"));
        eq("저장값: 공백뿐이면 없음", "", AiAsk.Pure.tail("   "));
        StringBuilder t = new StringBuilder();
        for (int i = 0; i < 300; i++) t.append('가');
        eq("저장값: 너무 길면 200자", 200, AiAsk.Pure.tail(t.toString()).length());
        eq("고르기 목록 첫 칸은 '없음'", "", AiAsk.Pure.PRESETS[0]);
        eq("안내 이름: 없음", "없음", AiAsk.Pure.tailName(""));
        eq("안내 이름: 붙일 말", "'요약해줘'", AiAsk.Pure.tailName("요약해줘"));
        String u = AiAsk.Pure.askUrl(AiAsk.Pure.query("Hello world.", "이게 무슨 뜻이야?"));
        eq("질문 주소: 구글 AI 모드 + 글 그대로 (번역 지시문 없음)",
                "https://www.google.com/search?udm=50&hl=ko&q=Hello+world.+%EC%9D%B4%EA%B2%8C+%EB%AC%B4%EC%8A%A8+%EB%9C%BB%EC%9D%B4%EC%95%BC%3F", u);
        eq("&·#·+ 같은 글자도 인코딩", "https://www.google.com/search?udm=50&hl=ko&q=a%26b%23c%2Bd", AiAsk.Pure.askUrl("a&b#c+d"));
        eq("빈 글이면 주소 없음", null, AiAsk.Pure.askUrl("   "));
        StringBuilder big = new StringBuilder();
        for (int i = 0; i < 3000; i++) big.append('a');
        eq("너무 길면 2000자까지", true, AiAsk.Pure.askUrl(big.toString()).endsWith("q=" + big.substring(0, 2000)));

        // ---- 밑줄·강조 색 (1.0.108)
        eq("색 저장값: #rrggbb만 받음", "#3caaff", AiAsk.Pure.color("#3CAAFF"));
        eq("색 저장값: 빈 값 = 언어별 기본", "", AiAsk.Pure.color(""));
        eq("색 저장값: 저장 안 함(null) = 언어별 기본", "", AiAsk.Pure.color(null));
        eq("색 저장값: 잘못된 값은 무시", "", AiAsk.Pure.color("red"));
        eq("색 저장값: #12 같은 짧은 값도 무시", "", AiAsk.Pure.color("#12"));
        // ---- 언어별 표시·색 (1.0.109 — 文의 trLangs·trColors와 같은 규약)
        eq("처음 언어 표시 = 여덟 언어 전부", "en,ko,zh,ja,fr,es,de,ru", AiAsk.Pure.defaultLangs());
        eq("언어 표시: 고른 언어는 그대로", "en,ko", AiAsk.Pure.langs("en,ko"));
        eq("언어 표시: 빈 값 = 색 모두 끔", "", AiAsk.Pure.langs(""));
        eq("언어 표시: 저장 안 함(null) = 색 없음", "", AiAsk.Pure.langs(null));
        eq("언어 표시: 모르는 코드·중복은 빼고 LANG_CODES 순서로", "en,ko", AiAsk.Pure.langs("xx, ko ,en,ko"));
        eq("언어 표시: 공백·대문자도 다듬음", "ja,ru", AiAsk.Pure.langs(" JA, ru "));
        eq("언어별 색 저장값: 형식이 틀린 값은 무시", "en:#3caaff",
                AiAsk.Pure.colorsArg("en:#3CAAFF,ko:bad,zh:#12"));
        eq("색을 안 골랐으면 JS 색 인자 빈 값 (언어별 AI 기본 색)", "", AiAsk.Pure.colorsArg(""));
        eq("색 인자에 잘못된 값이 섮이지 않음", "", AiAsk.Pure.colorsArg("purple;alert(1)"));
        eq("언어별 색 배열: 고른 언어만 바뀌고 나머지는 AI 기본 색", true,
                AiAsk.Pure.langColors("ko:#3d6bff")[1].equals("#3d6bff")
                        && AiAsk.Pure.langColors("ko:#3d6bff")[0].equals(AiAsk.Pure.DEFAULT_COLORS[0]));
        eq("언어별 색 배열 → 저장값 (여덟 언어 전부)",
                "en:#1a73e8,ko:#d93025,zh:#a86a00,ja:#7b2ff2,fr:#00838f,es:#00838f,de:#00838f,ru:#0b8043",
                AiAsk.Pure.colorsString(AiAsk.Pure.DEFAULT_COLORS));
        eq("1.0.108의 한 색은 여덟 언어 색으로 옮김",
                "en:#3caaff,ko:#3caaff,zh:#3caaff,ja:#3caaff,fr:#3caaff,es:#3caaff,de:#3caaff,ru:#3caaff",
                AiAsk.Pure.migrate("#3CAAFF"));
        eq("옮길 한 색이 없으면 null (기본 색 그대로)", null, AiAsk.Pure.migrate(""));
        eq("잘못된 한 색은 안 옮김", null, AiAsk.Pure.migrate("blue"));
        System.out.println(pass + "/" + (pass + fail) + " 통과");
        System.exit(fail == 0 ? 0 : 1);
    }
}
